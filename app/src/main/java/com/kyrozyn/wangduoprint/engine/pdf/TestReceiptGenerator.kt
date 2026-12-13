package com.kyrozyn.wangduoprint.engine.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.kyrozyn.wangduoprint.domain.model.PaperWidth
import com.kyrozyn.wangduoprint.domain.model.PrinterSettings
import com.kyrozyn.wangduoprint.domain.model.RenderMode
import com.kyrozyn.wangduoprint.engine.image.MonochromeImage
import com.kyrozyn.wangduoprint.engine.image.ReceiptImageProcessor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TestReceiptGenerator {

    fun generate(
        settings: PrinterSettings,
        connectionLabel: String? = null
    ): Pair<MonochromeImage, String> {
        val paper = settings.paperWidth
        val width = paper.dotsWidth
        val isWide = paper == PaperWidth.MM_80
        val scale = if (isWide) 1.32f else 1.0f

        val qrSize = if (isWide) 200 else 160
        val lineHeight = (26f * scale)
        val estimatedHeight = (1020f * scale).toInt() + qrSize

        val bitmap = Bitmap.createBitmap(width, estimatedHeight, Bitmap.Config.ARGB_8888)
        val finalHeight: Int

        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)

            val blackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                style = Paint.Style.FILL
            }

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 30f * scale
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 19f * scale
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }

            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 17f * scale
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            }

            val smallCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 15f * scale
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
            }

            val whiteCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 16f * scale
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            var y = 0f
            val barH = 28f * scale

            // Full-width top alignment bar touching pixel 0 and width-1 to verify zero clipping
            canvas.drawRect(0f, y, width.toFloat(), y + barH, blackPaint)
            canvas.drawText("|< ${width}px / ${paper.label} >|", width / 2f, y + barH * 0.72f, whiteCenterPaint)
            y += barH + 22f * scale

            // Title
            canvas.drawText("WangDuoPrint", width / 2f, y + 18f * scale, titlePaint)
            y += 34f * scale
            canvas.drawText("Thermal ESC/POS Alignment Test", width / 2f, y + 12f * scale, smallCenterPaint)
            y += 28f * scale

            // Edge-to-edge alignment ruler
            drawEdgeRuler(canvas, width, y, blackPaint, bodyPaint, scale)
            y += lineHeight + 10f * scale

            drawDashedSeparator(canvas, width, y, blackPaint)
            y += 20f * scale

            // Config block
            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val printerLabel = settings.selectedPrinterName ?: "Unassigned"
            y = drawKeyValueRow(canvas, width, y, "Printer", printerLabel, bodyPaint, lineHeight)
            if (!connectionLabel.isNullOrBlank()) {
                y = drawKeyValueRow(canvas, width, y, "Link", connectionLabel, bodyPaint, lineHeight)
            }
            y = drawKeyValueRow(canvas, width, y, "Width", "${paper.label} (${width} dots)", bodyPaint, lineHeight)
            y = drawKeyValueRow(
                canvas,
                width,
                y,
                "Mode",
                if (settings.renderMode == RenderMode.HIGH_CONTRAST_TEXT) "High-Contrast" else "Dither",
                bodyPaint,
                lineHeight
            )
            y = drawKeyValueRow(canvas, width, y, "Density", "${settings.printDensity}%", bodyPaint, lineHeight)
            y = drawKeyValueRow(
                canvas,
                width,
                y,
                "AutoCrop",
                if (settings.smartAutoCrop) "Enabled" else "Disabled",
                bodyPaint,
                lineHeight
            )
            y = drawKeyValueRow(
                canvas,
                width,
                y,
                "ChromeMode",
                if (settings.useWidePaperForChrome) "Wide A4/A5" else "Native Roll",
                bodyPaint,
                lineHeight
            )
            y = drawKeyValueRow(
                canvas,
                width,
                y,
                "Scale",
                "${settings.printScalePercent}%${if (settings.compactVerticalSpacing) " + Compact" else ""}",
                bodyPaint,
                lineHeight
            )
            y = drawKeyValueRow(canvas, width, y, "Date", timestamp, bodyPaint, lineHeight)

            y += 6f * scale
            drawDashedSeparator(canvas, width, y, blackPaint)
            y += 22f * scale

            // Sample Odoo POS receipt block
            boldPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("SAMPLE POS RECEIPT", 6f, y, boldPaint)
            y += lineHeight

            y = drawKeyValueRow(canvas, width, y, "1x Espresso Double", "$4.50", bodyPaint, lineHeight)
            y = drawKeyValueRow(canvas, width, y, "2x Croissant Butter", "$7.00", bodyPaint, lineHeight)
            y = drawKeyValueRow(canvas, width, y, "1x Oat Milk Latte", "$5.25", bodyPaint, lineHeight)
            y = drawKeyValueRow(canvas, width, y, "1x Thermal Roll 58mm", "$2.00", bodyPaint, lineHeight)

            y += 4f * scale
            drawDashedSeparator(canvas, width, y, blackPaint)
            y += 22f * scale

            y = drawKeyValueRow(canvas, width, y, "Subtotal", "$18.75", bodyPaint, lineHeight)
            y = drawKeyValueRow(canvas, width, y, "Tax (10%)", "$1.88", bodyPaint, lineHeight)
            y = drawKeyValueRow(canvas, width, y, "TOTAL", "$20.63", boldPaint, lineHeight * 1.15f)

            y += 8f * scale
            drawDashedSeparator(canvas, width, y, blackPaint)
            y += 18f * scale

            // QR code verification
            val qrContent = "WangDuoPrint|${paper.label}|${width}dots|${settings.renderMode.name}"
            val qrBitmap = createQrBitmap(qrContent, qrSize)
            val qrLeft = (width - qrSize) / 2f
            canvas.drawBitmap(qrBitmap, qrLeft, y, null)
            qrBitmap.recycle()
            y += qrSize + 18f * scale

            canvas.drawText("Scan QR to verify edge sharpness", width / 2f, y, smallCenterPaint)
            y += 20f * scale

            // Full-width bottom alignment bar
            canvas.drawRect(0f, y, width.toFloat(), y + barH, blackPaint)
            canvas.drawText("ZERO CLIPPING VERIFIED", width / 2f, y + barH * 0.72f, whiteCenterPaint)
            y += barH + 4f

            finalHeight = y.toInt().coerceIn(1, estimatedHeight)
            val croppedBitmap = Bitmap.createBitmap(bitmap, 0, 0, width, finalHeight)
            val grayscale = try {
                BitmapConverter.toGrayscaleImage(croppedBitmap)
            } finally {
                croppedBitmap.recycle()
            }

            val processedResult = ReceiptImageProcessor.processPage(
                image = grayscale,
                targetWidth = width,
                smartAutoCrop = false,
                renderMode = settings.renderMode,
                density = settings.printDensity,
                printScalePercent = settings.printScalePercent,
                compactVerticalSpacing = settings.compactVerticalSpacing
            )

            val mono = processedResult?.first ?: when (settings.renderMode) {
                RenderMode.HIGH_CONTRAST_TEXT ->
                    ReceiptImageProcessor.binarizeThreshold(grayscale, settings.printDensity)
                RenderMode.FLOYD_STEINBERG_DITHER ->
                    ReceiptImageProcessor.binarizeFloydSteinberg(grayscale, settings.printDensity)
            }

            val debug = "TestReceipt ${mono.width}x${mono.height} (${paper.label}, Scale=${settings.printScalePercent}%${if (settings.compactVerticalSpacing) ", Compact" else ""}, ${settings.renderMode.name}, Density=${settings.printDensity}%)"
            return mono to debug
        } finally {
            bitmap.recycle()
        }
    }

    private fun drawEdgeRuler(
        canvas: Canvas,
        width: Int,
        y: Float,
        linePaint: Paint,
        textPaint: Paint,
        scale: Float
    ) {
        val tickH = 12f * scale
        canvas.drawRect(0f, y, 3f, y + tickH, linePaint)
        canvas.drawRect(width - 3f, y, width.toFloat(), y + tickH, linePaint)

        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("LEFT", 6f, y + tickH + 14f * scale, textPaint)

        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("CENTER", width / 2f, y + tickH + 14f * scale, textPaint)

        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("RIGHT", width - 6f, y + tickH + 14f * scale, textPaint)
    }

    private fun drawDashedSeparator(canvas: Canvas, width: Int, y: Float, paint: Paint) {
        var x = 4f
        while (x < width - 4f) {
            val end = minOf(x + 8f, width - 4f)
            canvas.drawRect(x, y, end, y + 2f, paint)
            x += 14f
        }
    }

    private fun drawKeyValueRow(
        canvas: Canvas,
        width: Int,
        y: Float,
        leftText: String,
        rightText: String,
        paint: Paint,
        lineHeight: Float
    ): Float {
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(leftText, 6f, y, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText(rightText, width - 6f, y, paint)
        return y + lineHeight
    }

    private fun createQrBitmap(content: String, sizePx: Int): Bitmap {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val rowOffset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }
}
