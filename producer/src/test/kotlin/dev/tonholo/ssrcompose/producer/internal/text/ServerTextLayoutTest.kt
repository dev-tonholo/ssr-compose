package dev.tonholo.ssrcompose.producer.internal.text

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.producer.internal.font.bundledRobotoFamily
import dev.tonholo.ssrcompose.producer.internal.font.fingerprintedFont
import dev.tonholo.ssrcompose.producer.testing.EMULATOR_CURVE
import dev.tonholo.ssrcompose.producer.testing.EMULATOR_FONT_SCALE
import dev.tonholo.ssrcompose.producer.testing.linearCurve
import dev.tonholo.ssrcompose.producer.testing.sha256Hex
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextIntrinsics
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextLayoutDirection
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextLineHeight
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextMeasurement
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextOverflow as EngineTextOverflow
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextRequest
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

private const val DENSITY = 2.5f
private const val FONT_SIZE_SP = 16f
private const val LINE_HEIGHT_SP = 24f
private const val BOUNDED_WIDTH_PX = 300
private const val MAX_LINES = 3

class ServerTextLayoutTest {
    @Test
    fun `given style with sp size, lineHeight, locale and RTL direction, when request is built, then all fields map`() {
        // Arrange
        val engine = FakeRecordingEngine()
        val layout = ServerTextLayout(engine = engine, fonts = EngineFonts.bundledRoboto(engine = engine))
        val scene = ScaledTextScene(curve = EMULATOR_CURVE, fontScale = EMULATOR_FONT_SCALE, locale = Locale.FRANCE)
        val style = TextStyle(
            fontFamily = bundledRobotoFamily(),
            fontSize = FONT_SIZE_SP.sp,
            lineHeight = LINE_HEIGHT_SP.sp,
        )

        // Act
        val request = layout.requestFor(
            text = "Hello",
            mark = ScaledTextMark(
                style = style,
                maxLines = MAX_LINES,
                overflow = TextOverflow.Ellipsis,
                softWrap = true,
            ),
            scene = scene,
            density = DENSITY,
            layoutDirection = LayoutDirection.Rtl,
            constraints = Constraints(maxWidth = BOUNDED_WIDTH_PX),
        )

        // Assert
        assertNotNull(actual = request)
        val expectedSizePx = DENSITY * EMULATOR_CURVE.spToDp(sp = FONT_SIZE_SP)
        val expectedLineHeight = TextLineHeight(
            sp = LINE_HEIGHT_SP,
            px = DENSITY * EMULATOR_CURVE.spToDp(sp = LINE_HEIGHT_SP),
            sizePxAsSp = EMULATOR_CURVE.dpToSp(dp = expectedSizePx / DENSITY),
            fontScale = EMULATOR_FONT_SCALE,
        )
        assertEquals(expected = "Hello", actual = request.text)
        assertEquals(expected = expectedSizePx, actual = request.sizePx)
        assertEquals(expected = BOUNDED_WIDTH_PX, actual = request.widthPx)
        assertEquals(expected = Locale.FRANCE, actual = request.locale)
        assertEquals(expected = expectedLineHeight, actual = request.lineHeight)
        assertEquals(expected = MAX_LINES, actual = request.maxLines)
        assertEquals(expected = EngineTextOverflow.Ellipsis, actual = request.overflow)
        assertEquals(expected = TextLayoutDirection.Rtl, actual = request.layoutDirection)
    }

    @Test
    fun `given softWrap false and overflow Ellipsis, when request is built, then widthPx is maxWidth and maxLines is 1`() {
        // Arrange
        val engine = FakeRecordingEngine()
        val layout = ServerTextLayout(engine = engine, fonts = EngineFonts.bundledRoboto(engine = engine))
        val scene = ScaledTextScene(curve = linearCurve(scale = 1f), fontScale = 1f, locale = Locale.US)
        val style = TextStyle(fontFamily = bundledRobotoFamily(), fontSize = FONT_SIZE_SP.sp)

        // Act
        val request = layout.requestFor(
            text = "Hello",
            mark = ScaledTextMark(
                style = style,
                maxLines = MAX_LINES,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
            ),
            scene = scene,
            density = 1f,
            layoutDirection = LayoutDirection.Ltr,
            constraints = Constraints(maxWidth = BOUNDED_WIDTH_PX),
        )

        // Assert
        assertNotNull(actual = request)
        assertEquals(expected = BOUNDED_WIDTH_PX, actual = request.widthPx)
        assertEquals(expected = 1, actual = request.maxLines)
        assertEquals(expected = EngineTextOverflow.Ellipsis, actual = request.overflow)
        assertEquals(expected = TextLayoutDirection.Ltr, actual = request.layoutDirection)
    }

    @Test
    fun `given softWrap false and overflow Clip, when request is built, then widthPx is Infinity and maxLines is kept`() {
        // Arrange
        val engine = FakeRecordingEngine()
        val layout = ServerTextLayout(engine = engine, fonts = EngineFonts.bundledRoboto(engine = engine))
        val scene = ScaledTextScene(curve = linearCurve(scale = 1f), fontScale = 1f, locale = Locale.US)
        val style = TextStyle(fontFamily = bundledRobotoFamily(), fontSize = FONT_SIZE_SP.sp)

        // Act
        val request = layout.requestFor(
            text = "Hello",
            mark = ScaledTextMark(
                style = style,
                maxLines = MAX_LINES,
                overflow = TextOverflow.Clip,
                softWrap = false,
            ),
            scene = scene,
            density = 1f,
            layoutDirection = LayoutDirection.Ltr,
            constraints = Constraints(maxWidth = BOUNDED_WIDTH_PX),
        )

        // Assert
        assertNotNull(actual = request)
        assertEquals(expected = Constraints.Infinity, actual = request.widthPx)
        assertEquals(expected = MAX_LINES, actual = request.maxLines)
    }

    @Test
    fun `given an unknown font family, when request is built, then it returns null`() {
        // Arrange
        val engine = FakeRecordingEngine()
        val layout = ServerTextLayout(engine = engine, fonts = EngineFonts.bundledRoboto(engine = engine))
        val scene = ScaledTextScene(curve = linearCurve(scale = 1f), fontScale = 1f, locale = Locale.US)

        // Act
        val request = layout.requestFor(
            text = "Hello",
            mark = ScaledTextMark(
                style = TextStyle(fontSize = FONT_SIZE_SP.sp),
                maxLines = 1,
                overflow = TextOverflow.Clip,
                softWrap = true,
            ),
            scene = scene,
            density = 1f,
            layoutDirection = LayoutDirection.Ltr,
            constraints = Constraints(),
        )

        // Assert
        assertNull(actual = request)
    }

    @Test
    fun `given added fonts, when requests are built for them and for Roboto, then each uses its own font`() {
        // Arrange
        val engine = FakeRecordingEngine()
        val roboto = ServerTextLayout(engine = engine, fonts = EngineFonts.bundledRoboto(engine = engine))
        val bytes = byteArrayOf(1, 2, 3)
        val added = object : TextFont {}
        val family = FontFamily(
            fingerprintedFont(
                data = bytes,
                fingerprint = sha256Hex(data = bytes),
                weight = FontWeight.Normal,
                style = FontStyle.Normal,
            ),
        )

        // Act
        val layout = roboto.withFonts(fonts = mapOf("sha256:${sha256Hex(data = bytes)}" to added))

        // Assert
        assertSame(expected = added, actual = layout.fontOf(family = family))
        assertSame(
            expected = roboto.fontOf(family = bundledRobotoFamily()),
            actual = layout.fontOf(family = bundledRobotoFamily()),
        )
    }

    private fun ServerTextLayout.fontOf(family: FontFamily): TextFont? = requestFor(
        text = "Hello",
        mark = ScaledTextMark(
            style = TextStyle(fontFamily = family),
            maxLines = 1,
            overflow = TextOverflow.Clip,
            softWrap = true,
        ),
        scene = ScaledTextScene(curve = linearCurve(scale = 1f), fontScale = 1f, locale = Locale.US),
        density = 1f,
        layoutDirection = LayoutDirection.Ltr,
        constraints = Constraints(),
    )?.font

    private class FakeRecordingEngine : TextEngine {
        override fun loadFont(bytes: ByteArray): TextFont = object : TextFont {}

        override fun measure(request: TextRequest): TextMeasurement = error("Unused")

        override fun intrinsics(request: TextRequest): TextIntrinsics = error("Unused")
    }
}
