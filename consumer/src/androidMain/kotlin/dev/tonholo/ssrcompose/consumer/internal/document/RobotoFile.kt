package dev.tonholo.ssrcompose.consumer.internal.document

import android.content.res.AssetManager
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

private const val BUNDLED_FONTS_ASSET_FOLDER = "ssrcompose/fonts"

/** A Roboto file the library ships in its assets: weights 400, 500 and 700, and 400 italic (ADR 0020). */
internal enum class RobotoFile(
    private val fileName: String,
    private val weight: FontWeight,
    private val style: FontStyle,
) {
    Regular(fileName = "Roboto-Regular.ttf", weight = FontWeight.Normal, style = FontStyle.Normal),
    Medium(fileName = "Roboto-Medium.ttf", weight = FontWeight.Medium, style = FontStyle.Normal),
    Bold(fileName = "Roboto-Bold.ttf", weight = FontWeight.Bold, style = FontStyle.Normal),
    Italic(fileName = "Roboto-Italic.ttf", weight = FontWeight.Normal, style = FontStyle.Italic),
    ;

    fun fontFrom(assets: AssetManager) = Font(
        path = "$BUNDLED_FONTS_ASSET_FOLDER/$fileName",
        assetManager = assets,
        weight = weight,
        style = style,
    )
}
