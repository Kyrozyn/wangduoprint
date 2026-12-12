package com.kyrozyn.wangduoprint.domain.model

data class PrinterSettings(
    val selectedPrinterAddress: String? = null,
    val selectedPrinterName: String? = null,
    val paperWidth: PaperWidth = PaperWidth.MM_58,
    val printDensity: Int = 55,
    val renderMode: RenderMode = RenderMode.HIGH_CONTRAST_TEXT,
    val smartAutoCrop: Boolean = true,
    val useWidePaperForChrome: Boolean = true,
    val feedLinesAfterPrint: Int = 3,
    val autoCutEnabled: Boolean = false,
    val cashDrawerEnabled: Boolean = false
)
