package dev.tonholo.ssrcompose.producer.internal.text

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.PlatformFont
import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.producer.internal.font.RobotoFace
import dev.tonholo.ssrcompose.producer.internal.font.fontIdentity
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont

/**
 * Engine fonts loaded once per process, keyed by each producer font's `sha256:` identity.
 */
internal class EngineFonts private constructor(
    private val fontsByIdentity: Map<String, TextFont>,
) {
    /** Returns the loaded [TextFont] for [family] at [weight] and [style], or null if not loaded. */
    fun fontFor(family: FontFamily?, weight: FontWeight, style: FontStyle): TextFont? {
        val listFamily = family as? FontListFontFamily ?: return null
        val identity = listFamily.fonts
            .firstOrNull { font -> font.weight == weight && font.style == style }
            ?.let { it as? PlatformFont }
            ?.identity
        return identity?.let(fontsByIdentity::get)
    }

    /** Returns the loaded [TextFont] of the file with this [identity], or null if not loaded. */
    fun fontOf(identity: String): TextFont? = fontsByIdentity[identity]

    /** These fonts and [fonts], keyed by the same identities. */
    operator fun plus(fonts: Map<String, TextFont>): EngineFonts =
        EngineFonts(fontsByIdentity = fontsByIdentity + fonts)

    companion object {
        /** Returns an empty [EngineFonts] for tests that do not measure text. */
        fun empty(): EngineFonts = EngineFonts(fontsByIdentity = emptyMap())

        /** Loads the four bundled Roboto faces into [engine] in [RobotoFace] order. */
        fun bundledRoboto(engine: TextEngine): EngineFonts {
            val loaded = RobotoFace.entries.associate { face ->
                val bytes = face.readBytes()
                val identity = fontIdentity(fingerprint = Fingerprint.of(bytes = bytes))
                identity to engine.loadFont(bytes = bytes)
            }
            return EngineFonts(fontsByIdentity = loaded)
        }
    }
}
