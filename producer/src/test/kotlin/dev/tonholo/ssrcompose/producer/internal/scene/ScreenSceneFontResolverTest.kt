package dev.tonholo.ssrcompose.producer.internal.scene

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.producer.internal.font.bundledRobotoFamily
import dev.tonholo.ssrcompose.producer.internal.font.fingerprintedFont
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.robotoWithOnly
import dev.tonholo.ssrcompose.producer.testing.withRenderedScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle as SkiaFontStyle
import org.junit.jupiter.api.Assumptions.assumeTrue

private const val CODE_POINT_NO_SYSTEM_FONT_HAS = 0x10FFFD
private const val GLYPH_COUNT = 10
private const val TEXT_SIZE_SP = 40

class ScreenSceneFontResolverTest {
    @Test
    fun `given two scenes, when each composes, then each has its own resolver, and a popup has the one of its scene`() {
        // Arrange
        var first: FontFamily.Resolver? = null
        var inPopup: FontFamily.Resolver? = null
        var second: FontFamily.Resolver? = null

        // Act
        compose {
            first = LocalFontFamilyResolver.current
            Popup { inPopup = LocalFontFamilyResolver.current }
        }
        compose { second = LocalFontFamilyResolver.current }

        // Assert
        assertNotSame(illegal = assertNotNull(actual = first), actual = assertNotNull(actual = second))
        assertSame(expected = first, actual = inPopup)
    }

    @Test
    fun `given a screen measured a foreign glyph, when another measures it, then its width is as if it ran alone`() {
        // Arrange
        assumeTrue(
            noSystemFontHas(codePoint = CODE_POINT_NO_SYSTEM_FONT_HAS),
            "A system font answers first, so no other font leaks",
        )
        val bytes = robotoWithOnly(codePoint = CODE_POINT_NO_SYSTEM_FONT_HAS)
        val foreign = FontFamily(
            fingerprintedFont(
                data = bytes,
                fingerprint = Fingerprint.of(bytes = bytes),
                weight = FontWeight.Normal,
                style = FontStyle.Normal,
            ),
        )
        val alone = measuredWidth(family = bundledRobotoFamily(), resolver = { createFontFamilyResolver() })
        val inForeignFont = measuredWidth(family = foreign)

        // Act
        val after = measuredWidth(family = bundledRobotoFamily())

        // Assert
        assertNotEquals(illegal = alone, actual = inForeignFont)
        assertEquals(expected = alone, actual = after)
    }

    private fun noSystemFontHas(codePoint: Int): Boolean = FontMgr.default.matchFamilyStyleCharacter(
        familyName = null,
        style = SkiaFontStyle.NORMAL,
        bcp47 = null,
        character = codePoint,
    )?.use { false } ?: true

    private fun measuredWidth(family: FontFamily, resolver: (() -> FontFamily.Resolver)? = null): Int {
        var width: Int? = null
        compose {
            val screenResolver = LocalFontFamilyResolver.current
            val used = remember { resolver?.invoke() ?: screenResolver }
            CompositionLocalProvider(LocalFontFamilyResolver provides used) {
                val measurer = rememberTextMeasurer()
                width = measurer.measure(
                    text = Character.toString(CODE_POINT_NO_SYSTEM_FONT_HAS).repeat(n = GLYPH_COUNT),
                    style = TextStyle(fontFamily = family, fontSize = TEXT_SIZE_SP.sp),
                ).size.width
            }
        }
        return checkNotNull(width) { "The text was not measured" }
    }

    private fun compose(content: @Composable () -> Unit) {
        withRenderedScene(spec = SceneSpec(), content = content, read = {})
    }
}
