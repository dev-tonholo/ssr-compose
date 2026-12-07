package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font as bytesFont
import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint

private const val ROBOTO_RESOURCE_DIRECTORY = "fonts/ttf/Roboto"

private val desktopBundledFonts by lazy {
    bundledRobotoFonts(family = FontFamily(fonts = RobotoFile.entries.map(RobotoFile::fontFromResources)))
}

@Composable
internal actual fun rememberBundledFonts(): DocumentFonts = desktopBundledFonts

private fun RobotoFile.fontFromResources(): Font {
    val bytes = readBytes()
    return bytesFont(
        identity = "sha256:${Fingerprint.of(bytes = bytes)}",
        data = bytes,
        weight = weight,
        style = style,
    )
}

private fun RobotoFile.readBytes(): ByteArray {
    val resource = "$ROBOTO_RESOURCE_DIRECTORY/$fileName"
    val stream = checkNotNull(RobotoFile::class.java.getResourceAsStream("/$resource")) {
        "The consumer is missing its bundled font $resource"
    }
    return stream.use { it.readBytes() }
}
