package dev.tonholo.ssrcompose.producer.internal.text

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import dev.tonholo.ssrcompose.producer.internal.font.RobotoFace
import dev.tonholo.ssrcompose.producer.internal.font.bundledRobotoFamily
import dev.tonholo.ssrcompose.producer.internal.font.fingerprintedFont
import dev.tonholo.ssrcompose.producer.testing.sha256Hex
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextIntrinsics
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextMeasurement
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class EngineFontsTest {
    @Test
    fun `given bundled Roboto faces, when EngineFonts is built, then loadFont is called once per face in order`() {
        // Arrange
        val loadedBytes = mutableListOf<ByteArray>()
        val engine = RecordingFontEngine(loadedBytes = loadedBytes)

        // Act
        EngineFonts.bundledRoboto(engine = engine)

        // Assert
        val expectedHashes = RobotoFace.entries.map { face -> sha256Hex(data = face.readBytes()) }
        val actualHashes = loadedBytes.map { bytes -> sha256Hex(data = bytes) }
        assertEquals(expected = expectedHashes, actual = actualHashes)
    }

    @Test
    fun `given bundledRobotoFamily and each Roboto face, when fontFor is called, then it returns that face's TextFont`() {
        // Arrange
        val engine = RecordingFontEngine()
        val fonts = EngineFonts.bundledRoboto(engine = engine)
        val family = bundledRobotoFamily()

        // Act
        val actual = RobotoFace.entries.map { face ->
            fonts.fontFor(family = family, weight = face.weight, style = face.style)
        }

        // Assert
        actual.forEachIndexed { index, font ->
            assertSame(expected = engine.returnedFonts[index], actual = font)
        }
    }

    @Test
    fun `given null, Default, an unknown family, or a missing face, when fontFor is called, then it returns null`() {
        // Arrange
        val fonts = EngineFonts.bundledRoboto(engine = RecordingFontEngine())
        val otherBytes = byteArrayOf(1, 2, 3)
        val unknownFamily = FontFamily(
            fingerprintedFont(
                data = otherBytes,
                fingerprint = sha256Hex(data = otherBytes),
                weight = FontWeight.Normal,
                style = FontStyle.Normal,
            ),
        )

        // Act & Assert
        assertNull(actual = fonts.fontFor(family = null, weight = FontWeight.Normal, style = FontStyle.Normal))
        assertNull(
            actual = fonts.fontFor(family = FontFamily.Default, weight = FontWeight.Normal, style = FontStyle.Normal),
        )
        assertNull(actual = fonts.fontFor(family = unknownFamily, weight = FontWeight.Normal, style = FontStyle.Normal))
        assertNull(
            actual = fonts.fontFor(family = bundledRobotoFamily(), weight = FontWeight.Thin, style = FontStyle.Normal),
        )
    }

    private class RecordingFontEngine(
        private val loadedBytes: MutableList<ByteArray> = mutableListOf(),
    ) : TextEngine {
        val returnedFonts = mutableListOf<TextFont>()

        override fun loadFont(bytes: ByteArray): TextFont {
            loadedBytes += bytes
            return FakeTextFont().also { returnedFonts += it }
        }

        override fun measure(request: TextRequest): TextMeasurement = error("Unused")

        override fun intrinsics(request: TextRequest): TextIntrinsics = error("Unused")
    }

    private class FakeTextFont : TextFont
}
