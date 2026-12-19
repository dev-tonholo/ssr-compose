package dev.tonholo.ssrcompose.producer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.producer.internal.reader.ScreenRead
import dev.tonholo.ssrcompose.producer.internal.runtime.TextEngineRuntime
import dev.tonholo.ssrcompose.producer.internal.scene.ScreenScene
import dev.tonholo.ssrcompose.producer.internal.text.EngineFonts
import dev.tonholo.ssrcompose.producer.internal.text.ServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.EMULATOR_CURVE
import dev.tonholo.ssrcompose.producer.testing.EMULATOR_FONT_SCALE
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.documentOf
import dev.tonholo.ssrcompose.producer.testing.firstText
import dev.tonholo.ssrcompose.producer.testing.linearCurve
import dev.tonholo.ssrcompose.producer.testing.openTestScene
import dev.tonholo.ssrcompose.producer.testing.readWithNoReports
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.withRenderedScene
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextIntrinsics
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextLayoutDirection
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextMeasurement
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextOverflow as EngineTextOverflow
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextRequest
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val FAKE_WIDTH_PX = 123
private const val FAKE_HEIGHT_PX = 45
private const val MIN_INTRINSIC_WIDTH_PX = 77
private const val MAX_INTRINSIC_WIDTH_PX = 222
private const val ONE_LINE_HEIGHT_PX = 20
private const val TWO_LINES_HEIGHT_PX = 50
private const val THREE_LINES_HEIGHT_PX = 80
private const val MAX_HEIGHT_CAP_PX = 60
private const val PARENT_MIN_HEIGHT_DP = 200
private const val ELLIPSIS_INITIAL_HEIGHT_PX = 80
private const val ELLIPSIS_REDUCED_HEIGHT_PX = 40
private const val ELLIPSIS_REDUCED_WIDTH_PX = 113
private const val ELLIPSIS_MAX_HEIGHT_DP = 50
private const val ELLIPSIS_ZERO_FIT_MAX_HEIGHT_DP = 10
private const val ELLIPSIS_SINGLE_LINE_HEIGHT_PX = 20
private const val ELLIPSIS_MAX_LINES = 4
private const val EXPECTED_ELLIPSIS_MAX_LINES = 2
private const val MIN_LINES_TWO = 2
private const val MIN_LINES_THREE = 3
private const val REFERENCE_LINE = "HHHHHHHHHH"
private const val OPEN_SANS_FONT_FILE = "fonts/ttf/OpenSans/OpenSans-Regular.ttf"
private const val UNSUPPORTED_GLYPH_TEXT = "Hello \u01EA\u01EB\u01EC\u01ED"
private const val DECLARED_MAX_LINES = 2
private const val FITTING_LINES = 2
private const val NATURAL_NO_LINES = 0
private const val NATURAL_ONE_LINE = 1
private const val PUBLISHED_MIN_LINES = 1

class ServerTextMeasurePolicyTest {
    @Test
    fun `given a screen of texts with FakeTextEngine, when read, then every text node has the fake size`() {
        // Arrange
        val fakeEngine = FixedSizeFakeEngine(widthPx = FAKE_WIDTH_PX, heightPx = FAKE_HEIGHT_PX)
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))

        // Act
        val document = documentOf(spec = spec) {
            Column {
                ScaledBasicText(text = "First", style = robotoStyle(sizeSp = 14))
                ScaledBasicText(text = "Second", style = robotoStyle(sizeSp = 20))
            }
        }

        // Assert
        val texts = document.root.children.filterIsInstance<DocumentNode.Text>()
        assertEquals(expected = 2, actual = texts.size)
        texts.forEach { node ->
            assertEquals(expected = FAKE_WIDTH_PX.toFloat(), actual = node.width)
            assertEquals(expected = FAKE_HEIGHT_PX.toFloat(), actual = node.height)
        }
    }

    @Test
    fun `given Roboto text with missing glyph, when Open Sans with that glyph is loaded for another session, then measurement is equal`() {
        // Arrange
        val style = robotoStyle(sizeSp = 16)
        val otherFontBytes = checkNotNull(
            value = ServerTextMeasurePolicyTest::class.java.classLoader.getResourceAsStream(OPEN_SANS_FONT_FILE),
        ) { "Missing $OPEN_SANS_FONT_FILE" }.use { it.readBytes() }
        val runtime = TextEngineRuntime()
        val spec = SceneSpec(textLayout = runtime.textLayout())

        // Act
        val before = documentOf(spec = spec) {
            ScaledBasicText(text = UNSUPPORTED_GLYPH_TEXT, style = style)
        }.root.firstText()
        runtime.engine().loadFont(bytes = otherFontBytes)
        val after = documentOf(spec = spec) {
            ScaledBasicText(text = UNSUPPORTED_GLYPH_TEXT, style = style)
        }.root.firstText()

        // Assert
        assertEquals(expected = before.width, actual = after.width)
        assertEquals(expected = before.height, actual = after.height)
    }

    @Test
    fun `given a text in IntrinsicSize Min, when read, then its width is the engine min intrinsic width`() {
        // Arrange
        val fakeEngine = FixedSizeFakeEngine(
            widthPx = MAX_INTRINSIC_WIDTH_PX,
            heightPx = ONE_LINE_HEIGHT_PX,
            minIntrinsicWidthPx = MIN_INTRINSIC_WIDTH_PX,
            maxIntrinsicWidthPx = MAX_INTRINSIC_WIDTH_PX,
        )
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))

        // Act
        val node = documentOf(spec = spec) {
            Box(modifier = Modifier.width(intrinsicSize = IntrinsicSize.Min)) {
                ScaledBasicText(text = "Sample home", style = robotoStyle(sizeSp = 16))
            }
        }.root.firstText()

        // Assert
        assertEquals(expected = MIN_INTRINSIC_WIDTH_PX.toFloat(), actual = node.width)
    }

    @Test
    fun `given a font scale curve change, when rendered again, then the engine measures with the new size`() {
        // Arrange
        var curve: FontScaleCurve by mutableStateOf(value = EMULATOR_CURVE)
        val spec = SceneSpec(
            density = Density(density = 2.5f, fontScale = EMULATOR_FONT_SCALE),
            fontScaleCurve = { curve },
        )

        // Act
        [val first, val second] = openTestScene(spec = spec) {
            ScaledBasicText(text = "Sample home", style = robotoStyle(sizeSp = 24))
        }.use { scene ->
            scene.render()
            val firstHeight = scene.read { roots -> roots.single().children.single().boundsInRoot.height }
            curve = linearCurve(scale = EMULATOR_FONT_SCALE)
            scene.render()
            val secondHeight = scene.read { roots -> roots.single().children.single().boundsInRoot.height }
            firstHeight to secondHeight
        }

        // Assert
        assertTrue(actual = second > first, message = "Expected $second > $first after switching to linear curve")
    }

    @Test
    fun `given an RTL screen, when text is measured, then the engine receives Rtl layoutDirection`() {
        // Arrange
        val fakeEngine = FixedSizeFakeEngine(widthPx = FAKE_WIDTH_PX, heightPx = FAKE_HEIGHT_PX)
        val spec = SceneSpec(
            layoutDirection = LayoutDirection.Rtl,
            textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)),
        )

        // Act
        documentOf(spec = spec) {
            ScaledBasicText(text = "Hello", style = robotoStyle(sizeSp = 14))
        }

        // Assert
        assertTrue(actual = fakeEngine.requests.isNotEmpty())
        assertTrue(actual = fakeEngine.requests.all { it.layoutDirection == TextLayoutDirection.Rtl })
    }

    @Test
    fun `given Ellipsis overflowing maxHeight with two lines fitting, when measured, then re-measures with maxLines 2`() {
        // Arrange
        val fakeEngine = EllipsisFakeEngine(
            fourLinesHeightPx = ELLIPSIS_INITIAL_HEIGHT_PX,
            lineBottomsPx = listOf(20, 40, 60, 80),
            reducedHeightPx = ELLIPSIS_REDUCED_HEIGHT_PX,
        )
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))

        // Act
        val node = documentOf(spec = spec) {
            ScaledBasicText(
                text = """
                    One
                    Two
                    Three
                    Four
                """.trimIndent(),
                modifier = Modifier.heightIn(max = ELLIPSIS_MAX_HEIGHT_DP.dp),
                style = robotoStyle(sizeSp = 14),
                overflow = TextOverflow.Ellipsis,
                maxLines = ELLIPSIS_MAX_LINES,
            )
        }.root.firstText()

        // Assert
        assertEquals(expected = ELLIPSIS_REDUCED_WIDTH_PX.toFloat(), actual = node.width)
        assertEquals(expected = ELLIPSIS_REDUCED_HEIGHT_PX.toFloat(), actual = node.height)
        assertEquals(expected = EXPECTED_ELLIPSIS_MAX_LINES, actual = node.maxLines)
    }

    @Test
    fun `given Ellipsis overflowing maxHeight with zero lines fitting, when measured, then re-measures with maxLines 1`() {
        // Arrange
        val fakeEngine = EllipsisFakeEngine(
            fourLinesHeightPx = ELLIPSIS_INITIAL_HEIGHT_PX,
            lineBottomsPx = listOf(20, 40, 60, 80),
            reducedHeightPx = ELLIPSIS_SINGLE_LINE_HEIGHT_PX,
        )
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))

        // Act
        val node = documentOf(spec = spec) {
            ScaledBasicText(
                text = """
                    One
                    Two
                    Three
                    Four
                """.trimIndent(),
                modifier = Modifier.heightIn(max = ELLIPSIS_ZERO_FIT_MAX_HEIGHT_DP.dp),
                style = robotoStyle(sizeSp = 14),
                overflow = TextOverflow.Ellipsis,
                maxLines = ELLIPSIS_MAX_LINES,
            )
        }.root.firstText()

        // Assert
        assertEquals(expected = 1, actual = node.maxLines)
        assertEquals(expected = ELLIPSIS_REDUCED_WIDTH_PX.toFloat(), actual = node.width)
        assertEquals(expected = ELLIPSIS_ZERO_FIT_MAX_HEIGHT_DP.toFloat(), actual = node.height)
    }

    @Test
    fun `given Ellipsis fitting one line with maxLines 2, when measured, then publishes maxLines 1`() {
        // Arrange
        val fakeEngine = FixedSizeFakeEngine(widthPx = FAKE_WIDTH_PX, heightPx = FAKE_HEIGHT_PX)
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))

        // Act
        val node = documentOf(spec = spec) {
            ScaledBasicText(
                text = "Hi",
                style = robotoStyle(sizeSp = 14),
                overflow = TextOverflow.Ellipsis,
                maxLines = DECLARED_MAX_LINES,
            )
        }.root.firstText()

        // Assert
        assertEquals(expected = PUBLISHED_MIN_LINES, actual = node.maxLines)
    }

    @Test
    fun `given an ellipsis text measured under a tight height cap, when minIntrinsicHeight is queried before and after, then both return the uncapped height`() {
        // Arrange
        val fakeEngine = EllipsisFakeEngine(
            fourLinesHeightPx = ELLIPSIS_INITIAL_HEIGHT_PX,
            lineBottomsPx = listOf(20, 40, 60, 80),
            reducedHeightPx = ELLIPSIS_REDUCED_HEIGHT_PX,
        )
        val spec = SceneSpec(
            textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)),
        )
        var beforeHeight = -1
        var afterHeight = -1

        // Act
        documentOf(spec = spec) {
            Layout(
                content = {
                    ScaledBasicText(
                        text = """
                            One
                            Two
                            Three
                            Four
                        """.trimIndent(),
                        style = robotoStyle(sizeSp = 14),
                        overflow = TextOverflow.Ellipsis,
                        maxLines = ELLIPSIS_MAX_LINES,
                    )
                },
            ) { measurables, constraints ->
                val measurable = measurables.single()
                beforeHeight = measurable.minIntrinsicHeight(width = constraints.maxWidth)
                val placeable = measurable.measure(
                    constraints = constraints.copy(maxHeight = ELLIPSIS_MAX_HEIGHT_DP),
                )
                afterHeight = measurable.minIntrinsicHeight(width = constraints.maxWidth)
                layout(width = placeable.width, height = placeable.height) {
                    placeable.place(x = 0, y = 0)
                }
            }
        }

        // Assert
        assertEquals(expected = ELLIPSIS_INITIAL_HEIGHT_PX, actual = beforeHeight)
        assertEquals(expected = beforeHeight, actual = afterHeight)
    }

    @Test
    fun `given minLines 3 and a one-line text, when measured, then the node is 80 px high`() {
        // Arrange
        val fakeEngine = MinLinesFakeEngine()
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))

        // Act
        val node = documentOf(spec = spec) {
            ScaledBasicText(text = "Hi", style = robotoStyle(sizeSp = 14), minLines = MIN_LINES_THREE)
        }.root.firstText()

        // Assert
        assertEquals(expected = THREE_LINES_HEIGHT_PX.toFloat(), actual = node.height)
    }

    @Test
    fun `given minLines 3 under maxHeight 60, when measured, then the node is 60 px high`() {
        // Arrange
        val fakeEngine = MinLinesFakeEngine()
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))

        // Act
        val node = documentOf(spec = spec) {
            ScaledBasicText(
                text = "Hi",
                modifier = Modifier.heightIn(max = MAX_HEIGHT_CAP_PX.dp),
                style = robotoStyle(sizeSp = 14),
                minLines = MIN_LINES_THREE,
            )
        }.root.firstText()

        // Assert
        assertEquals(expected = MAX_HEIGHT_CAP_PX.toFloat(), actual = node.height)
    }

    @Test
    fun `given parent minHeight 200 and minLines 2, when measured, then the text node is 50 px high`() {
        // Arrange
        val fakeEngine = MinLinesFakeEngine()
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))

        // Act
        val node = documentOf(spec = spec) {
            Box(modifier = Modifier.heightIn(min = PARENT_MIN_HEIGHT_DP.dp), propagateMinConstraints = true) {
                ScaledBasicText(text = "Hi", style = robotoStyle(sizeSp = 14), minLines = MIN_LINES_TWO)
            }
        }.root.firstText()

        // Assert
        assertEquals(expected = TWO_LINES_HEIGHT_PX.toFloat(), actual = node.height)
    }

    @Test
    fun `given minLines 2 in IntrinsicSize Min height, when measured, then intrinsic height is 50 px`() {
        // Arrange
        val fakeEngine = MinLinesFakeEngine()
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))

        // Act
        val document = documentOf(spec = spec) {
            Box(modifier = Modifier.height(intrinsicSize = IntrinsicSize.Min)) {
                ScaledBasicText(text = "Hi", style = robotoStyle(sizeSp = 14), minLines = MIN_LINES_TWO)
            }
        }

        // Assert
        assertEquals(expected = TWO_LINES_HEIGHT_PX.toFloat(), actual = document.root.firstText().height)
    }

    @Test
    fun `given a new text in the same style with minLines 2, when rendered again, then reference lines are not re-measured`() {
        // Arrange
        val fakeEngine = MinLinesFakeEngine()
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))
        var text by mutableStateOf(value = "First")

        // Act
        openTestScene(spec = spec) {
            ScaledBasicText(text = text, style = robotoStyle(sizeSp = 14), minLines = MIN_LINES_TWO)
        }.use { scene ->
            scene.render()
            val referenceCallsAfterFirst = fakeEngine.referenceMeasureCount
            text = "Second"
            scene.render()

            // Assert
            assertEquals(expected = 2, actual = referenceCallsAfterFirst)
            assertEquals(expected = 2, actual = fakeEngine.referenceMeasureCount)
        }
    }

    @Test
    fun `given minLines 3 and maxLines 2, when composed, then throws IllegalArgumentException with BasicText message`() {
        // Arrange
        val spec = SceneSpec()

        // Act
        val error = assertFailsWith<IllegalArgumentException> {
            withRenderedScene(
                spec = spec,
                content = {
                    ScaledBasicText(
                        text = "Hi",
                        style = robotoStyle(sizeSp = 14),
                        minLines = MIN_LINES_THREE,
                        maxLines = MIN_LINES_TWO,
                    )
                },
                read = {},
            )
        }

        // Assert
        assertEquals(
            expected = "minLines $MIN_LINES_THREE must be less than or equal to maxLines $MIN_LINES_TWO",
            actual = error.message,
        )
    }

    @Test
    fun `given Clip text that fits one line with maxLines 2, when published, then maxLines stays 2`() {
        // Arrange
        val fakeEngine = NaturalLinesFakeEngine(naturalLines = NATURAL_ONE_LINE)
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))

        // Act
        val node = documentOf(spec = spec) {
            ScaledBasicText(
                text = "Hi",
                style = robotoStyle(sizeSp = 14),
                overflow = TextOverflow.Clip,
                maxLines = DECLARED_MAX_LINES,
            )
        }.root.firstText()

        // Assert
        assertEquals(expected = DECLARED_MAX_LINES, actual = node.maxLines)
    }

    @Test
    fun `given Ellipsis text of two lines that fit under maxLines 4, when published, then maxLines is 2`() {
        // Arrange
        val fakeEngine = NaturalLinesFakeEngine(naturalLines = FITTING_LINES)
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))

        // Act
        val node = documentOf(spec = spec) {
            ScaledBasicText(
                text = "One Two",
                style = robotoStyle(sizeSp = 14),
                overflow = TextOverflow.Ellipsis,
                maxLines = ELLIPSIS_MAX_LINES,
            )
        }.root.firstText()

        // Assert
        assertEquals(expected = FITTING_LINES, actual = node.maxLines)
    }

    @Test
    fun `given Ellipsis empty text with no laid out lines, when published, then maxLines is 1`() {
        // Arrange
        val fakeEngine = NaturalLinesFakeEngine(naturalLines = NATURAL_NO_LINES)
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))

        // Act
        val node = documentOf(spec = spec) {
            ScaledBasicText(
                text = "",
                style = robotoStyle(sizeSp = 14),
                overflow = TextOverflow.Ellipsis,
                maxLines = DECLARED_MAX_LINES,
            )
        }.root.firstText()

        // Assert
        assertEquals(expected = PUBLISHED_MIN_LINES, actual = node.maxLines)
    }

    @Test
    fun `given Ellipsis text of two lines under maxLines 4, when only the parent minHeight changes, then both measurements publish maxLines 2`() {
        // Arrange
        val fakeEngine = NaturalLinesFakeEngine(naturalLines = FITTING_LINES)
        val spec = SceneSpec(textLayout = ServerTextLayout(engine = fakeEngine, fonts = EngineFonts.bundledRoboto(engine = fakeEngine)))
        var parentMinHeight by mutableStateOf(value = 0.dp)

        // Act
        [val first, val second] = openTestScene(spec = spec) {
            Box(modifier = Modifier.heightIn(min = parentMinHeight), propagateMinConstraints = true) {
                ScaledBasicText(
                    text = "One Two",
                    style = robotoStyle(sizeSp = 14),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = ELLIPSIS_MAX_LINES,
                )
            }
        }.use { scene ->
            scene.render()
            val firstLimit = scene.publishedText().maxLines
            parentMinHeight = PARENT_MIN_HEIGHT_DP.dp
            scene.render()
            firstLimit to scene.publishedText().maxLines
        }

        // Assert
        assertEquals(expected = FITTING_LINES, actual = first)
        assertEquals(expected = FITTING_LINES, actual = second)
    }

    private fun ScreenScene.publishedText(): DocumentNode.Text =
        assertIs<ScreenRead.Document>(value = readWithNoReports()).document.root.firstText()

    /** Returns the lines the text would lay out to, capped by `maxLines` as the real engine caps them. */
    private class NaturalLinesFakeEngine(private val naturalLines: Int) : TextEngine {
        override fun loadFont(bytes: ByteArray): TextFont = object : TextFont {}

        override fun measure(request: TextRequest): TextMeasurement {
            val lines = min(naturalLines, request.maxLines)
            val bottoms = (1..lines).map { line -> line * ONE_LINE_HEIGHT_PX }
            return TextMeasurement(
                heightPx = bottoms.lastOrNull() ?: 0,
                widthPx = FAKE_WIDTH_PX,
                lineEnds = (1..lines).toList(),
                lineRightsPx = bottoms.map { FAKE_WIDTH_PX.toFloat() },
                lineBottomsPx = bottoms,
                isLastLineEllipsized = false,
                firstBaselinePx = bottoms.firstOrNull() ?: 0,
                lastBaselinePx = bottoms.lastOrNull() ?: 0,
            )
        }

        override fun intrinsics(request: TextRequest): TextIntrinsics =
            TextIntrinsics(minWidthPx = FAKE_WIDTH_PX, maxWidthPx = FAKE_WIDTH_PX)
    }

    private class FixedSizeFakeEngine(
        private val widthPx: Int,
        private val heightPx: Int,
        private val minIntrinsicWidthPx: Int = widthPx,
        private val maxIntrinsicWidthPx: Int = widthPx,
    ) : TextEngine {
        val requests = mutableListOf<TextRequest>()

        override fun loadFont(bytes: ByteArray): TextFont = object : TextFont {}

        override fun measure(request: TextRequest): TextMeasurement {
            requests += request
            return TextMeasurement(
                heightPx = heightPx,
                widthPx = widthPx,
                lineEnds = listOf(request.text.length),
                lineRightsPx = listOf(widthPx.toFloat()),
                lineBottomsPx = listOf(heightPx),
                isLastLineEllipsized = false,
                firstBaselinePx = heightPx,
                lastBaselinePx = heightPx,
            )
        }

        override fun intrinsics(request: TextRequest): TextIntrinsics =
            TextIntrinsics(minWidthPx = minIntrinsicWidthPx, maxWidthPx = maxIntrinsicWidthPx)
    }

    private class EllipsisFakeEngine(
        private val fourLinesHeightPx: Int,
        private val lineBottomsPx: List<Int>,
        private val reducedHeightPx: Int,
    ) : TextEngine {
        val requests = mutableListOf<TextRequest>()

        override fun loadFont(bytes: ByteArray): TextFont = object : TextFont {}

        override fun measure(request: TextRequest): TextMeasurement {
            requests += request
            val isInitial = request.maxLines == ELLIPSIS_MAX_LINES
            val height = if (isInitial) fourLinesHeightPx else reducedHeightPx
            val width = if (isInitial) FAKE_WIDTH_PX else ELLIPSIS_REDUCED_WIDTH_PX
            val bottoms = if (isInitial) lineBottomsPx else lineBottomsPx.take(request.maxLines)
            return TextMeasurement(
                heightPx = height,
                widthPx = width,
                lineEnds = bottoms.indices.map { it + 1 },
                lineRightsPx = bottoms.map { width.toFloat() },
                lineBottomsPx = bottoms,
                isLastLineEllipsized = request.overflow == EngineTextOverflow.Ellipsis && !isInitial,
                firstBaselinePx = height,
                lastBaselinePx = height,
            )
        }

        override fun intrinsics(request: TextRequest): TextIntrinsics =
            TextIntrinsics(minWidthPx = FAKE_WIDTH_PX, maxWidthPx = FAKE_WIDTH_PX)
    }

    private class MinLinesFakeEngine : TextEngine {
        var referenceMeasureCount = 0
            private set

        override fun loadFont(bytes: ByteArray): TextFont = object : TextFont {}

        override fun measure(request: TextRequest): TextMeasurement {
            val height = when {
                request.text == REFERENCE_LINE -> {
                    referenceMeasureCount++
                    ONE_LINE_HEIGHT_PX
                }
                request.text == "$REFERENCE_LINE\n$REFERENCE_LINE" -> {
                    referenceMeasureCount++
                    TWO_LINES_HEIGHT_PX
                }
                else -> ONE_LINE_HEIGHT_PX
            }
            return TextMeasurement(
                heightPx = height,
                widthPx = FAKE_WIDTH_PX,
                lineEnds = listOf(request.text.length),
                lineRightsPx = listOf(FAKE_WIDTH_PX.toFloat()),
                lineBottomsPx = listOf(height),
                isLastLineEllipsized = false,
                firstBaselinePx = height,
                lastBaselinePx = height,
            )
        }

        override fun intrinsics(request: TextRequest): TextIntrinsics =
            TextIntrinsics(minWidthPx = FAKE_WIDTH_PX, maxWidthPx = FAKE_WIDTH_PX)
    }
}
