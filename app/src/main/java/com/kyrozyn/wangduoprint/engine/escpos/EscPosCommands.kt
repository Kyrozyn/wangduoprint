package com.kyrozyn.wangduoprint.engine.escpos

import com.kyrozyn.wangduoprint.engine.image.MonochromeImage
import java.io.ByteArrayOutputStream
import kotlin.math.min

object EscPosCommands {

    /** ESC @ — Initialize printer */
    val INIT = byteArrayOf(0x1B, 0x40)

    /** ESC a 0 — Left alignment */
    val ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)

    /** GS V 66 0 — Feed and partial/full cut (standard ESC/POS) */
    val AUTO_CUT = byteArrayOf(0x1D, 0x56, 0x42, 0x00)

    /** ESC p 0 25 250 — Cash drawer kick pulse on pin 2 */
    val CASH_DRAWER_KICK = byteArrayOf(0x1B, 0x70, 0x00, 0x19, 0xFA.toByte())

    const val DEFAULT_BAND_HEIGHT = 64

    /**
     * ESC d n — Print and feed n paper lines.
     */
    fun feedLines(lines: Int): ByteArray {
        val count = lines.coerceIn(0, 255)
        if (count == 0) return ByteArray(0)
        return byteArrayOf(0x1B, 0x64, count.toByte())
    }

    /**
     * Encodes a monochrome image into chunked ESC/POS GS v 0 raster bit-image commands.
     * Each band is at most [bandHeight] rows tall so Bluetooth SPP thermal printer buffers
     * (such as RPP02N) never overflow on long POS receipts.
     */
    fun encodeRasterImage(
        image: MonochromeImage,
        bandHeight: Int = DEFAULT_BAND_HEIGHT
    ): List<ByteArray> {
        require(bandHeight > 0) { "bandHeight must be positive: $bandHeight" }

        val widthBytes = (image.width + 7) / 8
        val xL = (widthBytes and 0xFF).toByte()
        val xH = ((widthBytes shr 8) and 0xFF).toByte()
        val bands = ArrayList<ByteArray>((image.height + bandHeight - 1) / bandHeight)

        var startY = 0
        while (startY < image.height) {
            val rowsInBand = min(bandHeight, image.height - startY)
            val yL = (rowsInBand and 0xFF).toByte()
            val yH = ((rowsInBand shr 8) and 0xFF).toByte()

            val bandData = ByteArray(8 + widthBytes * rowsInBand)
            // GS v 0 m xL xH yL yH
            bandData[0] = 0x1D
            bandData[1] = 0x76
            bandData[2] = 0x30
            bandData[3] = 0x00 // normal mode
            bandData[4] = xL
            bandData[5] = xH
            bandData[6] = yL
            bandData[7] = yH

            var outIdx = 8
            for (localY in 0 until rowsInBand) {
                val y = startY + localY
                val rowOffset = y * image.width
                for (byteX in 0 until widthBytes) {
                    var b = 0
                    val baseX = byteX * 8
                    for (bit in 0 until 8) {
                        val x = baseX + bit
                        if (x < image.width && image.pixels[rowOffset + x]) {
                            b = b or (1 shl (7 - bit))
                        }
                    }
                    bandData[outIdx++] = b.toByte()
                }
            }

            bands.add(bandData)
            startY += rowsInBand
        }

        return bands
    }

    /**
     * Builds the complete ESC/POS payload for one or more monochrome rasterized pages
     * with zero appended watermarks or signatures.
     */
    fun buildPrintJobPayload(
        pages: List<MonochromeImage>,
        feedLines: Int,
        autoCut: Boolean,
        cashDrawer: Boolean,
        bandHeight: Int = DEFAULT_BAND_HEIGHT
    ): ByteArray {
        val stream = ByteArrayOutputStream(8192)
        stream.write(INIT)
        stream.write(ALIGN_LEFT)

        for (page in pages) {
            val bands = encodeRasterImage(page, bandHeight = bandHeight)
            for (band in bands) {
                stream.write(band)
            }
        }

        val feedCmd = feedLines(feedLines)
        if (feedCmd.isNotEmpty()) {
            stream.write(feedCmd)
        }

        if (autoCut) {
            stream.write(AUTO_CUT)
        }

        if (cashDrawer) {
            stream.write(CASH_DRAWER_KICK)
        }

        return stream.toByteArray()
    }
}
