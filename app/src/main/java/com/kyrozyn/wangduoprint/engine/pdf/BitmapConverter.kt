package com.kyrozyn.wangduoprint.engine.pdf

import android.graphics.Bitmap
import com.kyrozyn.wangduoprint.engine.image.GrayscaleImage

object BitmapConverter {

    /**
     * Converts an Android ARGB Bitmap into a pure-Kotlin [GrayscaleImage].
     * Alpha-blends pixels over pure white (255) so transparent PDF backgrounds never print black.
     */
    fun toGrayscaleImage(bitmap: Bitmap): GrayscaleImage {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val luminance = IntArray(pixels.size)
        for (i in pixels.indices) {
            val px = pixels[i]
            val a = (px ushr 24) and 0xFF
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF

            luminance[i] = when (a) {
                255 -> (77 * r + 150 * g + 29 * b) ushr 8
                0 -> 255
                else -> {
                    val invA = 255 - a
                    val compR = (r * a + 255 * invA) / 255
                    val compG = (g * a + 255 * invA) / 255
                    val compB = (b * a + 255 * invA) / 255
                    (77 * compR + 150 * compG + 29 * compB) ushr 8
                }
            }
        }

        return GrayscaleImage(width = width, height = height, luminance = luminance)
    }
}
