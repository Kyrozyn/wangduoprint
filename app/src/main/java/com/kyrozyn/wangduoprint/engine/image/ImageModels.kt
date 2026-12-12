package com.kyrozyn.wangduoprint.engine.image

data class GrayscaleImage(
    val width: Int,
    val height: Int,
    val luminance: IntArray
) {
    init {
        require(width > 0 && height > 0) { "Image dimensions must be positive: ${width}x$height" }
        require(luminance.size == width * height) {
            "Luminance array size (${luminance.size}) must equal width*height (${width * height})"
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GrayscaleImage) return false
        return width == other.width && height == other.height && luminance.contentEquals(other.luminance)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + luminance.contentHashCode()
        return result
    }
}

data class MonochromeImage(
    val width: Int,
    val height: Int,
    val pixels: BooleanArray
) {
    init {
        require(width > 0 && height > 0) { "Image dimensions must be positive: ${width}x$height" }
        require(pixels.size == width * height) {
            "Pixels array size (${pixels.size}) must equal width*height (${width * height})"
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MonochromeImage) return false
        return width == other.width && height == other.height && pixels.contentEquals(other.pixels)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + pixels.contentHashCode()
        return result
    }
}

/**
 * Inclusive pixel bounds [left..right, top..bottom] of non-white content.
 */
data class AutoCropBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val isBlank: Boolean
) {
    val width: Int get() = if (isBlank) 0 else (right - left + 1)
    val height: Int get() = if (isBlank) 0 else (bottom - top + 1)
}

data class ProcessedPage(
    val image: GrayscaleImage,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val croppedWidth: Int,
    val croppedHeight: Int,
    val scaledWidth: Int,
    val scaledHeight: Int
)
