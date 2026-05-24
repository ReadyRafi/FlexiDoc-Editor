package com.example.data.model

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class WordDocumentState(
    val title: String = "Neues Dokument",
    val text: String = "",
    val fontSize: Float = 14f,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val alignment: String = "LEFT", // "LEFT", "CENTER", "RIGHT"
    val fontFamily: String = "SANS_SERIF" // "SANS_SERIF", "SERIF", "MONOSPACE"
)

@JsonClass(generateAdapter = true)
data class PresentationSlide(
    val title: String = "Folie",
    val body: String = "Inhalt hier eingeben...",
    val bgColorHex: String = "#FFFFFF",
    val textColorHex: String = "#1A1A1A",
    val alignment: String = "CENTER" // "LEFT", "CENTER", "RIGHT"
)

@JsonClass(generateAdapter = true)
data class PowerPointPresentationState(
    val title: String = "Neue Präsentation",
    val slides: List<PresentationSlide> = listOf(PresentationSlide("Titel-Folie", "Willkommen zu meiner Präsentation", "#4F46E5", "#FFFFFF"))
)
