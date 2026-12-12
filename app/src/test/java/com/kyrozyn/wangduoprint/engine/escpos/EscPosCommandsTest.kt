package com.kyrozyn.wangduoprint.engine.escpos

import com.kyrozyn.wangduoprint.engine.image.MonochromeImage
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EscPosCommandsTest {

    @Test
    fun standardEscPosCommands_matchSpecification() {
        assertArrayEquals(byteArrayOf(0x1B, 0x40), EscPosCommands.INIT)
        assertArrayEquals(byteArrayOf(0x1B, 0x61, 0x00), EscPosCommands.ALIGN_LEFT)
        assertArrayEquals(byteArrayOf(0x1D, 0x4C, 0x00, 0x00), EscPosCommands.LEFT_MARGIN_ZERO)
        assertArrayEquals(byteArrayOf(0x0D), EscPosCommands.CR)
        assertArrayEquals(byteArrayOf(0x1D, 0x56, 0x42, 0x00), EscPosCommands.AUTO_CUT)
        assertArrayEquals(byteArrayOf(0x1B, 0x70, 0x00, 0x19, 0xFA.toByte()), EscPosCommands.CASH_DRAWER_KICK)
        assertArrayEquals(ByteArray(0), EscPosCommands.feedLines(0))
        assertArrayEquals(byteArrayOf(0x1B, 0x64, 0x04), EscPosCommands.feedLines(4))
        assertEquals(24, EscPosCommands.DEFAULT_BAND_HEIGHT)
    }

    @Test
    fun encodeRasterImage_packsMsbFirstBitsAndGsV0Header() {
        val pixels = BooleanArray(16 * 2) { false }
        // Row 0: bit 0 (MSB of byte 0) and bit 15 (LSB of byte 1) -> 0x80, 0x01
        pixels[0] = true
        pixels[15] = true
        // Row 1: first 8 pixels black -> 0xFF, 0x00
        for (x in 0 until 8) {
            pixels[16 + x] = true
        }

        val bands = EscPosCommands.encodeRasterImage(
            MonochromeImage(width = 16, height = 2, pixels = pixels),
            bandHeight = 24
        )

        assertEquals(1, bands.size)
        val expected = byteArrayOf(
            0x1D, 0x76, 0x30, 0x00, // GS v 0 m=0
            0x02, 0x00,             // xL=2, xH=0 (16 px = 2 bytes)
            0x02, 0x00,             // yL=2, yH=0 (2 rows)
            0x80.toByte(), 0x01,    // Row 0
            0xFF.toByte(), 0x00     // Row 1
        )
        assertArrayEquals(expected, bands.first())
    }

    @Test
    fun encodeRasterImage_usesExactByteCountsFor58mmAnd80mm() {
        val img58 = MonochromeImage(width = 384, height = 10, pixels = BooleanArray(384 * 10))
        val bands58 = EscPosCommands.encodeRasterImage(img58, bandHeight = 24)
        assertEquals(1, bands58.size)
        assertEquals(8 + 48 * 10, bands58[0].size)
        assertEquals(48.toByte(), bands58[0][4]) // xL = 384 / 8 = 48

        val img80 = MonochromeImage(width = 576, height = 10, pixels = BooleanArray(576 * 10))
        val bands80 = EscPosCommands.encodeRasterImage(img80, bandHeight = 24)
        assertEquals(1, bands80.size)
        assertEquals(8 + 72 * 10, bands80[0].size)
        assertEquals(72.toByte(), bands80[0][4]) // xL = 576 / 8 = 72
    }

    @Test
    fun encodeRasterImage_slicesLongReceiptInto24RowBands() {
        val longImg = MonochromeImage(width = 384, height = 60, pixels = BooleanArray(384 * 60))
        val bands = EscPosCommands.encodeRasterImage(longImg, bandHeight = 24)

        assertEquals(3, bands.size)
        assertEquals(24.toByte(), bands[0][6]) // yL = 24
        assertEquals(24.toByte(), bands[1][6]) // yL = 24
        assertEquals(12.toByte(), bands[2][6]) // yL = 12
    }

    @Test
    fun encodeBlankFeedRaster_generatesAllZeroBandsAtExpectedHeight() {
        val bands = EscPosCommands.encodeBlankFeedRaster(
            widthPixels = 384,
            lines = 3,
            bandHeight = 24
        )
        // 3 lines * 32 dots = 96 rows -> 4 bands of 24 rows
        assertEquals(4, bands.size)
        assertTrue(bands.all { it.size == 8 + 48 * 24 && it[6] == 24.toByte() })
        assertTrue(bands.all { band -> band.drop(8).all { it == 0.toByte() } })
        assertTrue(EscPosCommands.encodeBlankFeedRaster(widthPixels = 384, lines = 0).isEmpty())
    }

    @Test
    fun buildPrintJob_separatesInitBandsAndTrailerCleanly() {
        val page = MonochromeImage(width = 8, height = 1, pixels = BooleanArray(8) { true })
        val job = EscPosCommands.buildPrintJob(
            pages = listOf(page),
            feedLines = 2,
            autoCut = true,
            cashDrawer = true
        )

        assertArrayEquals(
            byteArrayOf(0x1B, 0x40, 0x1B, 0x61, 0x00, 0x1D, 0x4C, 0x00, 0x00, 0x0D),
            job.initCommands
        )
        // 1 page band + 3 blank feed bands (2 * 32 = 64 rows -> 24 + 24 + 16)
        assertEquals(4, job.rasterBands.size)
        assertArrayEquals(
            byteArrayOf(
                0x0A,
                0x1D, 0x56, 0x42, 0x00,
                0x1B, 0x70, 0x00, 0x19, 0xFA.toByte()
            ),
            job.trailerCommands
        )

        val payload = EscPosCommands.buildPrintJobPayload(
            pages = listOf(page),
            feedLines = 0,
            autoCut = false,
            cashDrawer = false
        )
        // 10-byte init + 9-byte page band + 0-byte trailer
        assertEquals(10 + 9, payload.size)
    }
}
