package com.kyrozyn.wangduoprint.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class PaperWidth(
    val widthMm: Int,
    val dotsWidth: Int,
    val mediaWidthMils: Int,
    val label: String
) {
    MM_58(
        widthMm = 58,
        dotsWidth = 384,
        mediaWidthMils = 2283,
        label = "58mm"
    ),
    MM_80(
        widthMm = 80,
        dotsWidth = 576,
        mediaWidthMils = 3150,
        label = "80mm"
    );

    companion object {
        fun fromWidthMm(widthMm: Int): PaperWidth = when (widthMm) {
            80 -> MM_80
            else -> MM_58
        }
    }
}
