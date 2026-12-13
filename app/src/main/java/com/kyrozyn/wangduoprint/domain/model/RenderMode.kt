package com.kyrozyn.wangduoprint.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class RenderMode(val title: String, val subtitle: String) {
    HIGH_CONTRAST_TEXT(
        title = "High-Contrast Text",
        subtitle = "Crisp threshold binarization for receipts & barcodes"
    ),
    FLOYD_STEINBERG_DITHER(
        title = "Dithering (Logos/QR)",
        subtitle = "Floyd-Steinberg halftone for logos & grayscale graphics"
    );

    companion object {
        fun fromName(name: String?): RenderMode =
            entries.firstOrNull { it.name == name } ?: HIGH_CONTRAST_TEXT
    }
}
