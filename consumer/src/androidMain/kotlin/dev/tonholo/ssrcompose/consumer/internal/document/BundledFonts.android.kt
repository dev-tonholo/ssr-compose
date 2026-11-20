package dev.tonholo.ssrcompose.consumer.internal.document

import android.content.res.AssetManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily

@Composable
internal actual fun rememberBundledFonts(): DocumentFonts {
    val assets = LocalContext.current.assets
    return remember(assets) { BundledRoboto(assets = assets) }
}

private class BundledRoboto(assets: AssetManager) : DocumentFonts {
    private val roboto = FontFamily(fonts = RobotoFile.entries.map { file -> file.fontFrom(assets = assets) })

    override fun familyOf(name: String?): FontFamily? = roboto.takeIf { name == null }
}
