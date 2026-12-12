package com.seuapp.videoeditor.data.model

enum class TransitionType(val shaderId: Int, val displayName: String) {
    CROSS_DISSOLVE(0, "Dissolução Cruzada"),
    DIP_TO_BLACK(1, "Fade Out / Preto"),
    DIP_TO_WHITE(2, "Dissolução Branco"),
    ADDITIVE_DISSOLVE(3, "Dissolução Aditiva"),
    NON_ADDITIVE_DISSOLVE(4, "Dissolução Não-Aditiva"),
    PUSH(5, "Empurrar"),
    SLIDE(6, "Deslizar"),
    SPLIT(7, "Dividir"),
    WIPE_LINEAR(8, "Limpar"),
    IRIS_ROUND(9, "Íris Circular"),
    CROSS_ZOOM(10, "Zoom Cruzado"),
    DIRECTIONAL_BLUR(11, "Desfoque Direcional"),
    DIGITAL_GLITCH(12, "Glitch Digital"),
    CAMERA_FLASH(13, "Flash de Câmera"),
    SPIN(14, "Girar")
}
