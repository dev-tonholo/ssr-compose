package dev.tonholo.ssrcompose.consumer.internal.document

import android.content.res.AssetManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily

private const val BUNDLED_FONTS_ASSET_FOLDER = "ssrcompose/fonts"

@Composable
internal actual fun rememberBundledFonts(): DocumentFonts {
    val assets = LocalContext.current.assets
    return remember(assets) {
        val faces = RobotoFile.entries.map { file -> file.fontFrom(assets = assets) }
        bundledRobotoFonts(family = FontFamily(fonts = faces))
    }
}

private fun RobotoFile.fontFrom(assets: AssetManager) = Font(
    path = "$BUNDLED_FONTS_ASSET_FOLDER/$fileName",
    assetManager = assets,
    weight = weight,
    style = style,
)
