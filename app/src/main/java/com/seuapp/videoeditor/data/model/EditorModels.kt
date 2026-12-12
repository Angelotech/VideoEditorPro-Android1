package com.seuapp.videoeditor.data.model

enum class AspectRatio(val label: String, val width: Int, val height: Int, val ratio: Float) {
    RATIO_16_9("16:9", 1920, 1080, 16f / 9f),
    RATIO_9_16("9:16", 1080, 1920, 9f / 16f),
    RATIO_1_1("1:1", 1080, 1080, 1f),
    RATIO_4_5("4:5", 1080, 1350, 4f / 5f),
    RATIO_21_9("21:9", 2560, 1080, 21f / 9f)
}

enum class ExportResolution(val label: String, val shortSide: Int) {
    HD_720P("720p", 720),
    FHD_1080P("1080p", 1080),
    UHD_4K("4K", 2160)
}

enum class LayerType {
    BACKGROUND,
    MAIN_VIDEO,
    OVERLAY,
    TEXT,
    AUDIO
}

data class ClipItem(
    val id: String,
    val title: String,
    val uri: String,
    val layerType: LayerType,
    val startTimeMs: Long,
    val durationMs: Long,
    val trimStartMs: Long = 0L,
    val volume: Float = 1.0f,
    val textContent: String? = null,
    val fontFamilyName: String = "Montserrat",
    val entryTransition: TransitionConfig? = null,
    val exitTransition: TransitionConfig? = null,
    val colorGrading: ColorGrading = ColorGrading()
)

data class TransitionConfig(
    val type: TransitionType,
    val durationMs: Long = 500L
)

data class ColorGrading(
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val temperature: Float = 0f
)

object DefaultGoogleFonts {
    val top15Fonts = listOf(
        "Montserrat", "Poppins", "Roboto", "Inter", "Oswald",
        "Bebas Neue", "Anton", "Playfair Display", "Cinzel", "Lato",
        "Open Sans", "Raleway", "Merriweather", "Pacifico", "Permanent Marker"
    )
}
