package dev.tonholo.ssrcompose.producer.testing

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.producer.ConsumerFonts
import dev.tonholo.ssrcompose.producer.internal.font.HeldFonts
import dev.tonholo.ssrcompose.producer.internal.font.fingerprintedFont
import dev.tonholo.ssrcompose.producer.internal.font.fontIdentity
import dev.tonholo.ssrcompose.producer.internal.runtime.TextEngineRuntime

internal const val ROBOTO_REGULAR_FILE = "fonts/ttf/Roboto/Roboto-Regular.ttf"
internal const val OPEN_SANS_FILE = "fonts/ttf/OpenSans/OpenSans-Regular.ttf"

/** One face of a test family: a font [file] of the test class path, declared with [weight]. */
internal data class TestFace(val file: String, val weight: FontWeight = FontWeight.Normal)

internal fun testFamily(vararg faces: TestFace): FontFamily = FontFamily(
    faces.map { face ->
        val data = fontBytes(file = face.file)
        fingerprintedFont(
            data = data,
            fingerprint = Fingerprint.of(bytes = data),
            weight = face.weight,
            style = FontStyle.Normal,
        )
    },
)

internal fun testConsumerFonts(version: String, vararg families: Pair<String, FontFamily>): ConsumerFonts =
    ConsumerFonts(version = FontBundleVersion(value = version), families = mapOf(*families))

/** Held fonts of [versions], with every file of [files] loaded into a real text engine. */
internal fun testHeldFonts(versions: Map<String, Map<String, FontFamily>>, files: List<String>): HeldFonts {
    val engine = TextEngineRuntime().engine()
    return HeldFonts(
        familiesByVersion = versions.mapKeys { [version, _] -> FontBundleVersion(value = version) },
        engineFonts = files.map(::fontBytes).associate { data ->
            fontIdentity(fingerprint = Fingerprint.of(bytes = data)) to engine.loadFont(bytes = data)
        },
    )
}

private fun fontBytes(file: String): ByteArray {
    val stream = checkNotNull(TestFace::class.java.classLoader.getResourceAsStream(file)) { "Missing test font $file" }
    return stream.use { it.readBytes() }
}
