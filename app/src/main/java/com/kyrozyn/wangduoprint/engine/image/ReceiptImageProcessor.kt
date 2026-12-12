package com.kyrozyn.wangduoprint.engine.image

import com.kyrozyn.wangduoprint.domain.model.RenderMode
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

object ReceiptImageProcessor {

    private const val DEFAULT_WHITE_THRESHOLD = 245
    private const val TINY_FOOTER_MAX_HEIGHT = 64
    private const val TINY_FOOTER_WIDTH_RATIO = 0.42f
    private const val TINY_FOOTER_MAX_UPSCALE = 1.5f

    /**
     * Scans a grayscale image and returns tight inclusive bounds of non-white content
     * with small padding to preserve edge strokes.
     */
    fun detectContentBounds(
        image: GrayscaleImage,
        whiteThreshold: Int = DEFAULT_WHITE_THRESHOLD,
        horizontalPadding: Int = 4,
        verticalPadding: Int = 2
    ): AutoCropBounds {
        var minX = image.width
        var maxX = -1
        var minY = image.height
        var maxY = -1

        val lum = image.luminance
        val w = image.width
        val h = image.height

        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                if (lum[rowOffset + x] < whiteThreshold) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (maxX < minX || maxY < minY) {
            return AutoCropBounds(left = 0, top = 0, right = 0, bottom = 0, isBlank = true)
        }

        val paddedLeft = (minX - horizontalPadding).coerceAtLeast(0)
        val paddedTop = (minY - verticalPadding).coerceAtLeast(0)
        val paddedRight = (maxX + horizontalPadding).coerceAtMost(w - 1)
        val paddedBottom = (maxY + verticalPadding).coerceAtMost(h - 1)

        return AutoCropBounds(
            left = paddedLeft,
            top = paddedTop,
            right = paddedRight,
            bottom = paddedBottom,
            isBlank = false
        )
    }

    /**
     * Trims excess whitespace and scales the receipt cleanly to the target thermal print head width
     * (384 dots for 58mm, 576 dots for 80mm). Optionally scales content proportionally below 100%
     * centered on the print head and compresses tall blank gaps between sections.
     */
    fun cropAndScale(
        image: GrayscaleImage,
        targetWidth: Int,
        smartAutoCrop: Boolean,
        whiteThreshold: Int = DEFAULT_WHITE_THRESHOLD,
        printScalePercent: Int = 100,
        compactVerticalSpacing: Boolean = false
    ): ProcessedPage? {
        require(targetWidth > 0) { "targetWidth must be positive: $targetWidth" }

        val bounds = detectContentBounds(image, whiteThreshold = whiteThreshold)
        if (bounds.isBlank) {
            return null
        }

        val cropLeft: Int
        val cropTop: Int
        val cropRight: Int
        val cropBottom: Int

        if (smartAutoCrop) {
            cropLeft = bounds.left
            cropTop = bounds.top
            cropRight = bounds.right
            cropBottom = bounds.bottom
        } else {
            // Preserve full page width while still trimming trailing bottom roll feed whitespace
            cropLeft = 0
            cropTop = 0
            cropRight = image.width - 1
            cropBottom = bounds.bottom
        }

        val cropped = crop(image, cropLeft, cropTop, cropRight, cropBottom)
        val clampedScalePercent = printScalePercent.coerceIn(60, 100)
        val contentTargetWidth = (targetWidth * clampedScalePercent / 100f)
            .roundToInt()
            .coerceIn(64.coerceAtMost(targetWidth), targetWidth)

        // Safeguard tiny lone footers (e.g., "Page 2/2") so they don't blow up to full paper width
        val isTinyLoneFooter = smartAutoCrop &&
            cropped.height < TINY_FOOTER_MAX_HEIGHT &&
            cropped.width < (contentTargetWidth * TINY_FOOTER_WIDTH_RATIO)

        var finalImage = if (isTinyLoneFooter) {
            val scale = min(contentTargetWidth.toFloat() / cropped.width.toFloat(), TINY_FOOTER_MAX_UPSCALE)
            val drawW = (cropped.width * scale).roundToInt().coerceIn(1, contentTargetWidth)
            val drawH = (cropped.height * scale).roundToInt().coerceAtLeast(1)
            val resized = resizeGrayscale(cropped, drawW, drawH)
            centerOnWhiteCanvas(resized, targetWidth)
        } else {
            val scale = contentTargetWidth.toFloat() / cropped.width.toFloat()
            val scaledH = (cropped.height * scale).roundToInt().coerceAtLeast(1)
            val resized = resizeGrayscale(cropped, contentTargetWidth, scaledH)
            if (contentTargetWidth < targetWidth) {
                centerOnWhiteCanvas(resized, targetWidth)
            } else {
                resized
            }
        }

        if (compactVerticalSpacing) {
            finalImage = compactBlankRows(finalImage, whiteThreshold = whiteThreshold)
        }

        return ProcessedPage(
            image = finalImage,
            sourceWidth = image.width,
            sourceHeight = image.height,
            croppedWidth = cropped.width,
            croppedHeight = cropped.height,
            scaledWidth = finalImage.width,
            scaledHeight = finalImage.height
        )
    }

    /**
     * Compresses tall contiguous all-white horizontal gaps (e.g., padding between Odoo POS sections)
     * while leaving all ink rows and normal line spacing untouched.
     */
    fun compactBlankRows(
        image: GrayscaleImage,
        whiteThreshold: Int = DEFAULT_WHITE_THRESHOLD,
        minPreservedRows: Int = 6,
        maxBlankRunRows: Int = 12
    ): GrayscaleImage {
        val w = image.width
        val h = image.height
        val src = image.luminance

        val keptRowIndices = ArrayList<Int>(h)
        var y = 0
        while (y < h) {
            if (!isBlankRow(src, y, w, whiteThreshold)) {
                keptRowIndices.add(y)
                y++
            } else {
                var runEnd = y + 1
                while (runEnd < h && isBlankRow(src, runEnd, w, whiteThreshold)) {
                    runEnd++
                }
                val runLength = runEnd - y
                val keepCount = if (runLength <= minPreservedRows) {
                    runLength
                } else {
                    (minPreservedRows + (runLength - minPreservedRows) / 4).coerceAtMost(maxBlankRunRows)
                }
                for (i in 0 until keepCount) {
                    keptRowIndices.add(y + i)
                }
                y = runEnd
            }
        }

        if (keptRowIndices.size == h) {
            return image
        }

        val outH = keptRowIndices.size.coerceAtLeast(1)
        val out = IntArray(w * outH)
        for (dstY in 0 until outH) {
            val srcY = keptRowIndices[dstY]
            System.arraycopy(src, srcY * w, out, dstY * w, w)
        }
        return GrayscaleImage(width = w, height = outH, luminance = out)
    }

    private fun isBlankRow(lum: IntArray, y: Int, width: Int, whiteThreshold: Int): Boolean {
        val rowOffset = y * width
        for (x in 0 until width) {
            if (lum[rowOffset + x] < whiteThreshold) {
                return false
            }
        }
        return true
    }

    /**
     * Converts a grayscale image to crisp 1-bit monochrome using luminance thresholding.
     */
    fun binarizeThreshold(image: GrayscaleImage, density: Int): MonochromeImage {
        val clampedDensity = density.coerceIn(0, 100)
        val threshold = ((clampedDensity - 50) * 1.4f + 135f).roundToInt().coerceIn(50, 220)
        val src = image.luminance
        val out = BooleanArray(src.size)
        for (i in src.indices) {
            out[i] = src[i] < threshold
        }
        return MonochromeImage(width = image.width, height = image.height, pixels = out)
    }

    /**
     * Converts a grayscale image to 1-bit monochrome using 2D Floyd-Steinberg error diffusion
     * with density-preserving gamma correction so pure white backgrounds remain spotless.
     */
    fun binarizeFloydSteinberg(image: GrayscaleImage, density: Int): MonochromeImage {
        val clampedDensity = density.coerceIn(0, 100)
        val gamma = 2f.pow((clampedDensity - 50) / 50f)
        val w = image.width
        val h = image.height
        val buffer = FloatArray(w * h)
        val src = image.luminance

        for (i in src.indices) {
            val lum = src[i].coerceIn(0, 255)
            buffer[i] = if (lum >= 252) {
                255f
            } else {
                (255f * (lum / 255f).pow(gamma)).coerceIn(0f, 255f)
            }
        }

        val out = BooleanArray(w * h)
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val idx = rowOffset + x
                val oldVal = buffer[idx].coerceIn(0f, 255f)
                val isBlack = oldVal < 128f
                out[idx] = isBlack
                val newVal = if (isBlack) 0f else 255f
                val err = oldVal - newVal

                if (x + 1 < w) {
                    buffer[idx + 1] += err * (7f / 16f)
                }
                if (y + 1 < h) {
                    val nextRow = idx + w
                    if (x - 1 >= 0) {
                        buffer[nextRow - 1] += err * (3f / 16f)
                    }
                    buffer[nextRow] += err * (5f / 16f)
                    if (x + 1 < w) {
                        buffer[nextRow + 1] += err * (1f / 16f)
                    }
                }
            }
        }

        return MonochromeImage(width = w, height = h, pixels = out)
    }

    fun processPage(
        image: GrayscaleImage,
        targetWidth: Int,
        smartAutoCrop: Boolean,
        renderMode: RenderMode,
        density: Int,
        printScalePercent: Int = 100,
        compactVerticalSpacing: Boolean = false
    ): Pair<MonochromeImage, ProcessedPage>? {
        val processed = cropAndScale(
            image = image,
            targetWidth = targetWidth,
            smartAutoCrop = smartAutoCrop,
            printScalePercent = printScalePercent,
            compactVerticalSpacing = compactVerticalSpacing
        ) ?: return null

        val mono = when (renderMode) {
            RenderMode.HIGH_CONTRAST_TEXT -> binarizeThreshold(processed.image, density)
            RenderMode.FLOYD_STEINBERG_DITHER -> binarizeFloydSteinberg(processed.image, density)
        }
        return mono to processed
    }

    private fun crop(
        image: GrayscaleImage,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int
    ): GrayscaleImage {
        val outW = right - left + 1
        val outH = bottom - top + 1
        if (left == 0 && top == 0 && outW == image.width && outH == image.height) {
            return image
        }
        val out = IntArray(outW * outH)
        for (y in 0 until outH) {
            val srcOffset = (top + y) * image.width + left
            val dstOffset = y * outW
            System.arraycopy(image.luminance, srcOffset, out, dstOffset, outW)
        }
        return GrayscaleImage(width = outW, height = outH, luminance = out)
    }

    private fun centerOnWhiteCanvas(image: GrayscaleImage, canvasWidth: Int): GrayscaleImage {
        if (image.width == canvasWidth) return image
        val out = IntArray(canvasWidth * image.height) { 255 }
        val offsetX = ((canvasWidth - image.width) / 2).coerceAtLeast(0)
        val copyW = min(image.width, canvasWidth - offsetX)
        for (y in 0 until image.height) {
            System.arraycopy(image.luminance, y * image.width, out, y * canvasWidth + offsetX, copyW)
        }
        return GrayscaleImage(width = canvasWidth, height = image.height, luminance = out)
    }

    internal fun resizeGrayscale(
        src: GrayscaleImage,
        dstWidth: Int,
        dstHeight: Int
    ): GrayscaleImage {
        if (src.width == dstWidth && src.height == dstHeight) {
            return src
        }
        return if (src.width >= dstWidth && src.height >= dstHeight) {
            resizeAreaAverage(src, dstWidth, dstHeight)
        } else {
            resizeBilinear(src, dstWidth, dstHeight)
        }
    }

    private fun resizeAreaAverage(
        src: GrayscaleImage,
        dstWidth: Int,
        dstHeight: Int
    ): GrayscaleImage {
        val out = IntArray(dstWidth * dstHeight)
        val scaleX = src.width.toFloat() / dstWidth.toFloat()
        val scaleY = src.height.toFloat() / dstHeight.toFloat()
        val srcLum = src.luminance
        val srcW = src.width
        val srcH = src.height

        for (dy in 0 until dstHeight) {
            val sy0 = dy * scaleY
            val sy1 = (dy + 1) * scaleY
            val iy0 = floor(sy0).toInt().coerceIn(0, srcH - 1)
            val iy1 = (ceil(sy1).toInt() - 1).coerceIn(iy0, srcH - 1)

            for (dx in 0 until dstWidth) {
                val sx0 = dx * scaleX
                val sx1 = (dx + 1) * scaleX
                val ix0 = floor(sx0).toInt().coerceIn(0, srcW - 1)
                val ix1 = (ceil(sx1).toInt() - 1).coerceIn(ix0, srcW - 1)

                var weightedSum = 0f
                var totalWeight = 0f

                for (sy in iy0..iy1) {
                    val wy = (min(sy1, sy + 1f) - maxOf(sy0, sy.toFloat())).coerceAtLeast(0f)
                    if (wy <= 0f) continue
                    val rowOff = sy * srcW
                    for (sx in ix0..ix1) {
                        val wx = (min(sx1, sx + 1f) - maxOf(sx0, sx.toFloat())).coerceAtLeast(0f)
                        if (wx <= 0f) continue
                        val weight = wx * wy
                        weightedSum += srcLum[rowOff + sx] * weight
                        totalWeight += weight
                    }
                }

                out[dy * dstWidth + dx] = if (totalWeight > 0f) {
                    (weightedSum / totalWeight).roundToInt().coerceIn(0, 255)
                } else {
                    255
                }
            }
        }
        return GrayscaleImage(width = dstWidth, height = dstHeight, luminance = out)
    }

    private fun resizeBilinear(
        src: GrayscaleImage,
        dstWidth: Int,
        dstHeight: Int
    ): GrayscaleImage {
        val out = IntArray(dstWidth * dstHeight)
        val srcLum = src.luminance
        val srcW = src.width
        val srcH = src.height

        val ratioX = if (dstWidth > 1) (srcW - 1).toFloat() / (dstWidth - 1).toFloat() else 0f
        val ratioY = if (dstHeight > 1) (srcH - 1).toFloat() / (dstHeight - 1).toFloat() else 0f

        for (dy in 0 until dstHeight) {
            val fy = dy * ratioY
            val y0 = floor(fy).toInt().coerceIn(0, srcH - 1)
            val y1 = (y0 + 1).coerceAtMost(srcH - 1)
            val wy = fy - y0

            for (dx in 0 until dstWidth) {
                val fx = dx * ratioX
                val x0 = floor(fx).toInt().coerceIn(0, srcW - 1)
                val x1 = (x0 + 1).coerceAtMost(srcW - 1)
                val wx = fx - x0

                val p00 = srcLum[y0 * srcW + x0]
                val p10 = srcLum[y0 * srcW + x1]
                val p01 = srcLum[y1 * srcW + x0]
                val p11 = srcLum[y1 * srcW + x1]

                val top = p00 + (p10 - p00) * wx
                val bottom = p01 + (p11 - p01) * wx
                val value = top + (bottom - top) * wy

                out[dy * dstWidth + dx] = value.roundToInt().coerceIn(0, 255)
            }
        }

        return GrayscaleImage(width = dstWidth, height = dstHeight, luminance = out)
    }
}
