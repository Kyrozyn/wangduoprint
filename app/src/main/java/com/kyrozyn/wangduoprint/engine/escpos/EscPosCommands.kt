package com.kyrozyn.wangduoprint.engine.escpos

import com.kyrozyn.wangduoprint.engine.image.MonochromeImage
import java.io.ByteArrayOutputStream
import kotlin.math.min

data class EscPosPrintJob(
    val initCommands: ByteArray,
    val rasterBands: List<ByteArray>,
    val trailerCommands: ByteArray
) {
    val totalBytes: Int
        get() = initCommands.size + rasterBands.sumOf { it.size } + trailerCommands.size

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EscPosPrintJob) return false
        if (!initCommands.contentEquals(other.initCommands)) return false
        if (rasterBands.size != other.rasterBands.size) return false
        for (i in rasterBands.indices) {
            if (!rasterBands[i].contentEquals(other.rasterBands[i])) return false
        }
        if (!trailerCommands.contentEquals(other.trailerCommands)) return false
        return true
    }

    override fun hashCode(): Int {
        var result = initCommands.contentHashCode()
        for (band in rasterBands) {
            result = 31 * result + band.contentHashCode()
        }
        result = 31 * result + trailerCommands.contentHashCode()
        return result
    }
}

object EscPosCommands {

    /** ESC @ — Initialize printer */
    val INIT = byteArrayOf(0x1B, 0x40)

    /** ESC a 0 — Left alignment */
    val ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)

    /** GS L 0 0 — Set left margin to 0 */
    val LEFT_MARGIN_ZERO = byteArrayOf(0x1D, 0x4C, 0x00, 0x00)

    /** CR — Reset print column position to 0 without advancing paper */
    val CR = byteArrayOf(0x0D)

    /** LF — Line feed / flush printer line buffer */
    val LF = byteArrayOf(0x0A)

    /** GS V 66 0 — Feed and partial/full cut (standard ESC/POS) */
    val AUTO_CUT = byteArrayOf(0x1D, 0x56, 0x42, 0x00)

    /** ESC p 0 25 250 — Cash drawer kick pulse on pin 2 */
    val CASH_DRAWER_KICK = byteArrayOf(0x1B, 0x70, 0x00, 0x19, 0xFA.toByte())

    /** 24 rows (~1.1 KB on 58mm, ~1.7 KB on 80mm) keeps every band well below portable printer SRAM limits */
    const val DEFAULT_BAND_HEIGHT = 24

    /** ~4.0 mm per feed line at 203 DPI thermal resolution */
    const val DOTS_PER_FEED_LINE = 32

    /**
     * ESC d n — Print and feed n paper lines.
     */
    fun feedLines(lines: Int): ByteArray {
        val count = lines.coerceIn(0, 255)
        if (count == 0) return ByteArray(0)
        return byteArrayOf(0x1B, 0x64, count.toByte())
    }

    /**
     * Encodes pure white (all-zero) GS v 0 raster feed bands so portable ESC/POS printers
     * (such as RPP02N) reliably advance paper after raster graphics even if ESC d n is ignored.
     */
    fun encodeBlankFeedRaster(
        widthPixels: Int,
        lines: Int,
        dotsPerLine: Int = DOTS_PER_FEED_LINE,
        bandHeight: Int = DEFAULT_BAND_HEIGHT
    ): List<ByteArray> {
        require(bandHeight > 0) { "bandHeight must be positive: $bandHeight" }
        val clampedLines = lines.coerceIn(0, 20)
        if (clampedLines == 0 || widthPixels <= 0) return emptyList()

        val totalRows = clampedLines * dotsPerLine
        if (totalRows <= 0) return emptyList()

        val widthBytes = (widthPixels + 7) / 8
        val xL = (widthBytes and 0xFF).toByte()
        val xH = ((widthBytes shr 8) and 0xFF).toByte()
        val bands = ArrayList<ByteArray>((totalRows + bandHeight - 1) / bandHeight)

        var remaining = totalRows
        while (remaining > 0) {
            val rowsInBand = min(bandHeight, remaining)
            val yL = (rowsInBand and 0xFF).toByte()
            val yH = ((rowsInBand shr 8) and 0xFF).toByte()

            val bandData = ByteArray(8 + widthBytes * rowsInBand)
            bandData[0] = 0x1D
            bandData[1] = 0x76
            bandData[2] = 0x30
            bandData[3] = 0x00
            bandData[4] = xL
            bandData[5] = xH
            bandData[6] = yL
            bandData[7] = yH
            // Remaining pixel bytes stay 0x00 (blank white thermal dots)

            bands.add(bandData)
            remaining -= rowsInBand
        }

        return bands
    }

    /**
     * Encodes a monochrome image into chunked ESC/POS GS v 0 raster bit-image commands.
     * Each band is at most [bandHeight] rows tall so Bluetooth SPP thermal printer buffers
     * (such as RPP02N) never overflow or desync on dense dithered photos or long receipts.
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
     * Builds a structured ESC/POS job separating initialization commands (to be flushed and
     * settled before Band 0), 24-row GS v 0 raster bands, and trailer commands (feed/cut/drawer).
     */
    fun buildPrintJob(
        pages: List<MonochromeImage>,
        feedLines: Int,
        autoCut: Boolean,
        cashDrawer: Boolean,
        bandHeight: Int = DEFAULT_BAND_HEIGHT
    ): EscPosPrintJob {
        val initStream = ByteArrayOutputStream(16)
        initStream.write(INIT)
        initStream.write(ALIGN_LEFT)
        initStream.write(LEFT_MARGIN_ZERO)
        initStream.write(CR)

        val rasterBands = ArrayList<ByteArray>()
        for (page in pages) {
            rasterBands.addAll(encodeRasterImage(page, bandHeight = bandHeight))
        }

        if (feedLines > 0 && pages.isNotEmpty()) {
            rasterBands.addAll(
                encodeBlankFeedRaster(
                    widthPixels = pages.last().width,
                    lines = feedLines,
                    bandHeight = bandHeight
                )
            )
        }

        val trailerStream = ByteArrayOutputStream(32)
        if (feedLines > 0 && pages.isEmpty()) {
            val feedCmd = feedLines(feedLines)
            if (feedCmd.isNotEmpty()) {
                trailerStream.write(feedCmd)
            }
        }
        if (feedLines > 0 || autoCut) {
            trailerStream.write(LF)
        }
        if (autoCut) {
            trailerStream.write(AUTO_CUT)
        }
        if (cashDrawer) {
            trailerStream.write(CASH_DRAWER_KICK)
        }

        return EscPosPrintJob(
            initCommands = initStream.toByteArray(),
            rasterBands = rasterBands,
            trailerCommands = trailerStream.toByteArray()
        )
    }

    /**
     * Builds the complete flattened ESC/POS payload for one or more monochrome rasterized pages
     * with zero appended watermarks or signatures.
     */
    fun buildPrintJobPayload(
        pages: List<MonochromeImage>,
        feedLines: Int,
        autoCut: Boolean,
        cashDrawer: Boolean,
        bandHeight: Int = DEFAULT_BAND_HEIGHT
    ): ByteArray {
        val job = buildPrintJob(
            pages = pages,
            feedLines = feedLines,
            autoCut = autoCut,
            cashDrawer = cashDrawer,
            bandHeight = bandHeight
        )
        val stream = ByteArrayOutputStream(job.totalBytes)
        stream.write(job.initCommands)
        for (band in job.rasterBands) {
            stream.write(band)
        }
        stream.write(job.trailerCommands)
        return stream.toByteArray()
    }
}
