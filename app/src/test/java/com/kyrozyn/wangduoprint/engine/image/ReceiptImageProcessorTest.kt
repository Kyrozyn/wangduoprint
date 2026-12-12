package com.kyrozyn.wangduoprint.engine.image

import com.kyrozyn.wangduoprint.domain.model.RenderMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptImageProcessorTest {

    @Test
    fun autoCrop_wideChromePageWithOffsetReceipt_cropsAndScalesTo384() {
        val pageW = 1678
        val pageH = 2374
        val lum = IntArray(pageW * pageH) { 255 }

        // Draw a simulated narrow 58mm receipt with left text & right-aligned price border
        fillRect(lum, pageW, left = 120, top = 100, right = 500, bottom = 900, value = 20)

        val result = ReceiptImageProcessor.cropAndScale(
            image = GrayscaleImage(pageW, pageH, lum),
            targetWidth = 384,
            smartAutoCrop = true
        )

        assertNotNull(result)
        val page = result!!
        assertEquals(384, page.scaledWidth)
        // Cropped width = (500 - 120 + 1) + 4 + 4 = 389
        assertEquals(389, page.croppedWidth)
        // Bottom whitespace (y=903..2373) should be completely trimmed
        assertTrue("Expected scaled height < 900, was ${page.scaledHeight}", page.scaledHeight < 900)

        // Verify right edge of scaled receipt preserves ink (zero clipping)
        val rightEdgeHasInk = (0 until page.scaledHeight).any { y ->
            page.image.luminance[y * 384 + 375] < 128
        }
        assertTrue("Right edge must contain dark pixels without clipping", rightEdgeHasInk)
    }

    @Test
    fun autoCrop_scalesTo576For80mm() {
        val pageW = 1200
        val pageH = 1600
        val lum = IntArray(pageW * pageH) { 255 }
        fillRect(lum, pageW, left = 100, top = 80, right = 699, bottom = 879, value = 10)

        val result = ReceiptImageProcessor.cropAndScale(
            image = GrayscaleImage(pageW, pageH, lum),
            targetWidth = 576,
            smartAutoCrop = true
        )

        assertNotNull(result)
        assertEquals(576, result!!.scaledWidth)
        assertEquals(576, result.image.width)
    }

    @Test
    fun fullWidthMode_preservesHorizontalMarginsAndTrimsBottom() {
        val pageW = 1000
        val pageH = 1200
        val lum = IntArray(pageW * pageH) { 255 }
        fillRect(lum, pageW, left = 50, top = 40, right = 350, bottom = 240, value = 0)

        val result = ReceiptImageProcessor.cropAndScale(
            image = GrayscaleImage(pageW, pageH, lum),
            targetWidth = 384,
            smartAutoCrop = false
        )

        assertNotNull(result)
        val page = result!!
        assertEquals(1000, page.croppedWidth)
        assertEquals(243, page.croppedHeight) // 0..242 inclusive
        assertEquals(384, page.scaledWidth)

        // Content occupied x=50..350 of 1000, so scaled right half (x > 250) stays white
        val rightSideAllWhite = (0 until page.scaledHeight).all { y ->
            page.image.luminance[y * 384 + 300] >= 250
        }
        assertTrue("Full-width mode should preserve horizontal position", rightSideAllWhite)
    }

    @Test
    fun blankPage_returnsNull() {
        val blank = GrayscaleImage(200, 300, IntArray(200 * 300) { 255 })
        val result = ReceiptImageProcessor.cropAndScale(blank, targetWidth = 384, smartAutoCrop = true)
        assertNull(result)
    }

    @Test
    fun tinyLoneFooter_doesNotUpscaleAggressively() {
        val pageW = 1000
        val pageH = 1200
        val lum = IntArray(pageW * pageH) { 255 }
        // Tiny footer "Page 2/2" block: 80px wide x 20px tall
        fillRect(lum, pageW, left = 460, top = 1120, right = 539, bottom = 1139, value = 0)

        val result = ReceiptImageProcessor.cropAndScale(
            image = GrayscaleImage(pageW, pageH, lum),
            targetWidth = 384,
            smartAutoCrop = true
        )

        assertNotNull(result)
        val page = result!!
        assertEquals(384, page.scaledWidth)
        // Height with vertical padding (2+2=4 -> 24px) upscaled at most 1.5x = 36px
        assertTrue("Tiny footer should stay compact, scaledHeight=${page.scaledHeight}", page.scaledHeight <= 40)
    }

    @Test
    fun thresholdBinarization_respondsMonotonicallyToDensity() {
        val midGray = GrayscaleImage(20, 20, IntArray(400) { 140 })

        val lightPrint = ReceiptImageProcessor.binarizeThreshold(midGray, density = 20)
        val darkPrint = ReceiptImageProcessor.binarizeThreshold(midGray, density = 80)

        val lightBlackCount = lightPrint.pixels.count { it }
        val darkBlackCount = darkPrint.pixels.count { it }

        assertEquals(0, lightBlackCount)
        assertEquals(400, darkBlackCount)
    }

    @Test
    fun floydSteinbergDithering_preservesPureWhiteAndProducesHalftoneOnMidGray() {
        val pureWhite = GrayscaleImage(32, 32, IntArray(32 * 32) { 255 })
        val whiteMono = ReceiptImageProcessor.binarizeFloydSteinberg(pureWhite, density = 100)
        assertEquals(0, whiteMono.pixels.count { it })

        val midGray = GrayscaleImage(64, 64, IntArray(64 * 64) { 128 })
        val dithered = ReceiptImageProcessor.processPage(
            image = midGray,
            targetWidth = 64,
            smartAutoCrop = false,
            renderMode = RenderMode.FLOYD_STEINBERG_DITHER,
            density = 50
        )!!
        val blackRatio = dithered.first.pixels.count { it }.toFloat() / (64 * 64)
        assertTrue("Expected balanced ~50% halftone, got $blackRatio", blackRatio in 0.42f..0.58f)
    }

    @Test
    fun autoCrop_a4At250Dpi_odooReceiptScalesTo58mmAnd80mmWithoutRightClipping() {
        // A4 at 250 DPI (~2066 x 2924) with centered Odoo POS receipt & right-aligned price column
        val pageW = 2066
        val pageH = 2924
        val lum = IntArray(pageW * pageH) { 255 }

        // Left-side item text and right-aligned prices inside [680..1380, 120..1240]
        fillRect(lum, pageW, left = 680, top = 120, right = 940, bottom = 1240, value = 15)
        fillRect(lum, pageW, left = 1290, top = 120, right = 1380, bottom = 1240, value = 15)

        val image = GrayscaleImage(pageW, pageH, lum)

        val result58 = ReceiptImageProcessor.cropAndScale(
            image = image,
            targetWidth = 384,
            smartAutoCrop = true
        )!!
        assertEquals(384, result58.scaledWidth)
        assertEquals(709, result58.croppedWidth) // (1380 - 680 + 1) + 4 + 4
        assertTrue(result58.scaledHeight < 1000)
        val rightEdgeInk58 = (0 until result58.scaledHeight).any { y ->
            (370 until 384).any { x -> result58.image.luminance[y * 384 + x] < 128 }
        }
        assertTrue("58mm scaled output must preserve right-aligned prices", rightEdgeInk58)

        val result80 = ReceiptImageProcessor.cropAndScale(
            image = image,
            targetWidth = 576,
            smartAutoCrop = true
        )!!
        assertEquals(576, result80.scaledWidth)
        val rightEdgeInk80 = (0 until result80.scaledHeight).any { y ->
            (558 until 576).any { x -> result80.image.luminance[y * 576 + x] < 128 }
        }
        assertTrue("80mm scaled output must preserve right-aligned prices", rightEdgeInk80)
    }

    @Test
    fun printScalePercent_scalesProportionallyAndCentersOnCanvas() {
        val pageW = 384
        val pageH = 600
        val lum = IntArray(pageW * pageH) { 255 }
        fillRect(lum, pageW, left = 0, top = 0, right = 383, bottom = 599, value = 20)

        val full = ReceiptImageProcessor.cropAndScale(
            image = GrayscaleImage(pageW, pageH, lum),
            targetWidth = 384,
            smartAutoCrop = true,
            printScalePercent = 100
        )!!
        val compact = ReceiptImageProcessor.cropAndScale(
            image = GrayscaleImage(pageW, pageH, lum),
            targetWidth = 384,
            smartAutoCrop = true,
            printScalePercent = 80
        )!!

        assertEquals(384, compact.scaledWidth)
        // 80% of 600 = 480 (approximately 20% shorter)
        assertTrue(
            "Expected compact height ~80% of full (${full.scaledHeight}), got ${compact.scaledHeight}",
            compact.scaledHeight in 475..485
        )

        // Centered content inside 384px leaves ~38px white margins on both left and right
        val midY = compact.scaledHeight / 2
        val leftMarginWhite = (0 until 30).all { x -> compact.image.luminance[midY * 384 + x] >= 250 }
        val rightMarginWhite = (354 until 384).all { x -> compact.image.luminance[midY * 384 + x] >= 250 }
        val centerHasInk = compact.image.luminance[midY * 384 + 192] < 100

        assertTrue("Left margin must remain white when scaled < 100%", leftMarginWhite)
        assertTrue("Right margin must remain white when scaled < 100%", rightMarginWhite)
        assertTrue("Center must contain receipt ink", centerHasInk)
    }

    @Test
    fun compactVerticalSpacing_compressesLargeWhiteGapsWhilePreservingContentAndSmallGaps() {
        val w = 100
        val h = 100
        val lum = IntArray(w * h) { 255 }

        // Block 1: rows 0..9 (10 rows)
        fillRect(lum, w, left = 10, top = 0, right = 89, bottom = 9, value = 10)
        // Small gap: rows 10..13 (4 rows, <= minPreservedRows=6 -> preserved completely)
        // Block 2: rows 14..23 (10 rows)
        fillRect(lum, w, left = 10, top = 14, right = 89, bottom = 23, value = 10)
        // Large gap: rows 24..73 (50 rows -> compressed to <= 12 rows)
        // Block 3: rows 74..83 (10 rows)
        fillRect(lum, w, left = 10, top = 74, right = 89, bottom = 83, value = 10)

        val compacted = ReceiptImageProcessor.compactBlankRows(GrayscaleImage(w, h, lum))
        assertEquals(w, compacted.width)
        // 30 ink rows + 4 small gap rows + 12 max large gap rows + 12 trailing gap rows = ~46..58
        assertTrue("Expected compacted height <= 60, got ${compacted.height}", compacted.height <= 60)

        // All 30 original ink rows must still exist intact
        var inkRowCount = 0
        for (y in 0 until compacted.height) {
            if (compacted.luminance[y * w + 50] < 100) {
                inkRowCount++
            }
        }
        assertEquals(30, inkRowCount)
    }

    private fun fillRect(
        lum: IntArray,
        stride: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        value: Int
    ) {
        for (y in top..bottom) {
            val rowOff = y * stride
            for (x in left..right) {
                lum[rowOff + x] = value
            }
        }
    }
}
