package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

/** A Roboto face bundled with the consumer (ADR 0020). */
internal enum class RobotoFile(
    val fileName: String,
    val weight: FontWeight,
    val style: FontStyle,
) {
    Regular(fileName = "Roboto-Regular.ttf", weight = FontWeight.Normal, style = FontStyle.Normal),
    Medium(fileName = "Roboto-Medium.ttf", weight = FontWeight.Medium, style = FontStyle.Normal),
    Bold(fileName = "Roboto-Bold.ttf", weight = FontWeight.Bold, style = FontStyle.Normal),
    Italic(fileName = "Roboto-Italic.ttf", weight = FontWeight.Normal, style = FontStyle.Italic),
}
