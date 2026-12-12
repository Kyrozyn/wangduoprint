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
        assertArrayEquals(byteArrayOf(0x1D, 0x56, 0x42, 0x00), EscPosCommands.AUTO_CUT)
        assertArrayEquals(byteArrayOf(0x1B, 0x70, 0x00, 0x19, 0xFA.toByte()), EscPosCommands.CASH_DRAWER_KICK)
        assertArrayEquals(ByteArray(0), EscPosCommands.feedLines(0))
        assertArrayEquals(byteArrayOf(0x1B, 0x64, 0x04), EscPosCommands.feedLines(4))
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
            bandHeight = 64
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
        val bands58 = EscPosCommands.encodeRasterImage(img58, bandHeight = 64)
        assertEquals(1, bands58.size)
        assertEquals(8 + 48 * 10, bands58[0].size)
        assertEquals(48.toByte(), bands58[0][4]) // xL = 384 / 8 = 48

        val img80 = MonochromeImage(width = 576, height = 10, pixels = BooleanArray(576 * 10))
        val bands80 = EscPosCommands.encodeRasterImage(img80, bandHeight = 64)
        assertEquals(1, bands80.size)
        assertEquals(8 + 72 * 10, bands80[0].size)
        assertEquals(72.toByte(), bands80[0][4]) // xL = 576 / 8 = 72
    }

    @Test
    fun encodeRasterImage_slicesLongReceiptIntoMultipleBands() {
        val longImg = MonochromeImage(width = 384, height = 150, pixels = BooleanArray(384 * 150))
        val bands = EscPosCommands.encodeRasterImage(longImg, bandHeight = 64)

        assertEquals(3, bands.size)
        assertEquals(64.toByte(), bands[0][6]) // yL = 64
        assertEquals(64.toByte(), bands[1][6]) // yL = 64
        assertEquals(22.toByte(), bands[2][6]) // yL = 22
    }

    @Test
    fun buildPrintJobPayload_assemblesHeaderRasterFeedCutAndDrawer() {
        val page = MonochromeImage(width = 8, height = 1, pixels = BooleanArray(8) { true })
        val payload = EscPosCommands.buildPrintJobPayload(
            pages = listOf(page),
            feedLines = 3,
            autoCut = true,
            cashDrawer = true
        )

        val expected = byteArrayOf(
            0x1B, 0x40,                         // INIT
            0x1B, 0x61, 0x00,                   // ALIGN_LEFT
            0x1D, 0x76, 0x30, 0x00,             // GS v 0 0
            0x01, 0x00, 0x01, 0x00, 0xFF.toByte(), // 1x1 byte raster (0xFF)
            0x1B, 0x64, 0x03,                   // ESC d 3
            0x1D, 0x56, 0x42, 0x00,             // GS V 66 0
            0x1B, 0x70, 0x00, 0x19, 0xFA.toByte() // ESC p 0 25 250
        )
        assertArrayEquals(expected, payload)

        val minimalPayload = EscPosCommands.buildPrintJobPayload(
            pages = listOf(page),
            feedLines = 0,
            autoCut = false,
            cashDrawer = false
        )
        assertTrue(minimalPayload.size == 2 + 3 + 9)
    }
}
