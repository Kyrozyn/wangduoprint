package com.kyrozyn.wangduoprint.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.kyrozyn.wangduoprint.domain.model.PaperWidth
import com.kyrozyn.wangduoprint.domain.model.PrinterSettings
import com.kyrozyn.wangduoprint.engine.image.MonochromeImage
import com.kyrozyn.wangduoprint.engine.image.ReceiptImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class RasterizedDocument(
    val pages: List<MonochromeImage>,
    val sourcePageCount: Int,
    val debugSummary: String
)

class PdfReceiptRasterizer(private val context: Context) {

    /**
     * Copies the incoming [ParcelFileDescriptor] (which from PrintService may be a non-seekable pipe)
     * into a temporary file, renders every PDF page at >= 203 DPI onto a white ARGB_8888 bitmap,
     * auto-crops Chrome whitespace, scales to exact printhead dots (384 or 576), and binarizes.
     */
    suspend fun rasterize(
        pfd: ParcelFileDescriptor,
        settings: PrinterSettings,
        overridePaperWidth: PaperWidth? = null
    ): RasterizedDocument = withContext(Dispatchers.IO) {
        val effectivePaper = overridePaperWidth ?: settings.paperWidth
        val targetDots = effectivePaper.dotsWidth
        val tempFile = File.createTempFile("wangduoprint_job_", ".pdf", context.cacheDir)

        try {
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                    output.fd.sync()
                }
            }

            if (tempFile.length() == 0L) {
                throw IllegalStateException("Incoming PDF print document is empty.")
            }

            val pagesOut = mutableListOf<MonochromeImage>()
            val pageLogs = mutableListOf<String>()

            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { seekablePfd ->
                PdfRenderer(seekablePfd).use { renderer ->
                    val pageCount = renderer.pageCount
                    if (pageCount <= 0) {
                        throw IllegalStateException("PDF document contains no printable pages.")
                    }

                    for (index in 0 until pageCount) {
                        coroutineContext.ensureActive()

                        renderer.openPage(index).use { page ->
                            val pdfWidthPts = page.width.coerceAtLeast(1)
                            val pdfHeightPts = page.height.coerceAtLeast(1)

                            // Render at 250 DPI (within 200-300 DPI) or high enough to exceed target dots
                            val dpiScale = max(RENDER_TARGET_DPI / 72f, targetDots.toFloat() / pdfWidthPts.toFloat())
                            var renderW = (pdfWidthPts * dpiScale).roundToInt().coerceAtLeast(1)
                            var renderH = (pdfHeightPts * dpiScale).roundToInt().coerceAtLeast(1)

                            if (renderW > MAX_BITMAP_SIDE || renderH > MAX_BITMAP_SIDE) {
                                val factor = min(
                                    MAX_BITMAP_SIDE.toFloat() / renderW,
                                    MAX_BITMAP_SIDE.toFloat() / renderH
                                )
                                renderW = (renderW * factor).roundToInt().coerceAtLeast(1)
                                renderH = (renderH * factor).roundToInt().coerceAtLeast(1)
                            }

                            val totalPixels = renderW.toDouble() * renderH.toDouble()
                            if (totalPixels > MAX_BITMAP_PIXELS) {
                                val factor = sqrt(MAX_BITMAP_PIXELS / totalPixels)
                                renderW = (renderW * factor).roundToInt().coerceAtLeast(1)
                                renderH = (renderH * factor).roundToInt().coerceAtLeast(1)
                            }

                            val bitmap = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                            val grayscale = try {
                                bitmap.eraseColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                BitmapConverter.toGrayscaleImage(bitmap)
                            } finally {
                                bitmap.recycle()
                            }

                            val result = ReceiptImageProcessor.processPage(
                                image = grayscale,
                                targetWidth = targetDots,
                                smartAutoCrop = settings.smartAutoCrop,
                                renderMode = settings.renderMode,
                                density = settings.printDensity,
                                printScalePercent = settings.printScalePercent,
                                compactVerticalSpacing = settings.compactVerticalSpacing
                            )

                            if (result != null) {
                                val (mono, processed) = result
                                pagesOut.add(mono)
                                pageLogs.add(
                                    "P${index + 1}:${processed.sourceWidth}x${processed.sourceHeight}" +
                                        "->crop(${processed.croppedWidth}x${processed.croppedHeight})" +
                                        "->${processed.scaledWidth}x${processed.scaledHeight}"
                                )
                            } else {
                                pageLogs.add("P${index + 1}:blank(skipped)")
                            }
                        }
                    }

                    if (pagesOut.isEmpty()) {
                        throw IllegalStateException("All pages in the PDF document were blank.")
                    }

                    val summary = buildString {
                        append("${effectivePaper.label}(${targetDots}px)")
                        append(" | ${if (settings.useWidePaperForChrome) "WidePaper" else "NativeRoll"}")
                        append(" | ${if (settings.smartAutoCrop) "AutoCrop" else "FullWidth"}")
                        append(" | Scale=${settings.printScalePercent}%")
                        if (settings.compactVerticalSpacing) {
                            append(" | CompactGaps")
                        }
                        append(" | ${settings.renderMode.name}")
                        append(" | Density=${settings.printDensity}%")
                        append(" | ")
                        append(pageLogs.joinToString(", "))
                    }

                    return@withContext RasterizedDocument(
                        pages = pagesOut,
                        sourcePageCount = pageCount,
                        debugSummary = summary
                    )
                }
            }
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    companion object {
        private const val RENDER_TARGET_DPI = 250f
        private const val MAX_BITMAP_SIDE = 8192
        private const val MAX_BITMAP_PIXELS = 12_000_000.0
    }
}
