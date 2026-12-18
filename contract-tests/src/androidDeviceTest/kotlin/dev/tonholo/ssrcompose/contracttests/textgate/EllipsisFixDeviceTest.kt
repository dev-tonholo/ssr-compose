package dev.tonholo.ssrcompose.contracttests.textgate

import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class EllipsisFixDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val deviceDensity = context.resources.displayMetrics.density

    @Test
    fun given_every_case__when_drawn_with_measured_limit__then_no_line_differs() {
        // Arrange
        val loader = FontFileLoader(copyDirectory = context.cacheDir, classLoader = checkNotNull(javaClass.classLoader))
        val fonts = TextGateFont.entries.associateWith(loader::load)
        var outcome: RedrawOutcome? = null

        // Act
        instrumentation.runOnMainSync { outcome = redrawAll(fonts) }

        // Assert
        val result = checkNotNull(outcome)
        MeasureCheckOutput.device(density = deviceDensity)
        MeasureCheckOutput.line(
            "ellipsis fix: ${result.comparisons} comparisons, " +
                "${result.oldLimitMismatches.size} with the old line limit, " +
                "${result.measuredLimitMismatches.size} with the measured line limit",
        )
        val expectedComparisons = TextMeasureCases.all.size * TextMeasureConstraint.entries.size
        assertEquals(expected = expectedComparisons, actual = result.comparisons)
        assertTrue(
            result.oldLimitMismatches.isNotEmpty(),
            "the old line limit should reproduce the failure, found none",
        )
        assertTrue(
            result.measuredLimitMismatches.isEmpty(),
            "measured line limit: ${result.measuredLimitMismatches.size}\n" +
                result.measuredLimitMismatches.joinToString("\n"),
        )
    }

    private fun redrawAll(fonts: Map<TextGateFont, LoadedFont>): RedrawOutcome {
        val measurer = TextMeasurer(
            defaultFontFamilyResolver = createFontFamilyResolver(context),
            defaultDensity = TextMeasureCases.all.first().densityAt(deviceDensity),
            defaultLayoutDirection = LayoutDirection.Ltr,
        )
        val oldLimit = mutableListOf<String>()
        val measuredLimit = mutableListOf<String>()
        var comparisons = 0
        TextMeasureCases.all.forEach { case ->
            val ownWidth = measure(measurer, fonts, case, Constraints(), case.limit.maxLines).size.width
            TextMeasureConstraint.entries.forEach { constraint ->
                val query = constraint.queryFor(deviceDensity, ownWidth, case.limit.maxHeightInDp)
                val measured = measure(measurer, fonts, case, query.toConstraints(), case.limit.maxLines)
                val box = Constraints.fixed(measured.size.width, measured.size.height)
                val subject = "${case.id} [$constraint]"
                comparisons++
                linesOf(measure(measurer, fonts, case, box, case.limit.maxLines), measured)
                    ?.let { oldLimit += "$subject $it" }
                linesOf(measure(measurer, fonts, case, box, measuredLineLimit(case, measured)), measured)
                    ?.let { measuredLimit += "$subject $it" }
            }
        }
        return RedrawOutcome(
            comparisons = comparisons,
            oldLimitMismatches = oldLimit,
            measuredLimitMismatches = measuredLimit,
        )
    }

    private fun measure(
        measurer: TextMeasurer,
        fonts: Map<TextGateFont, LoadedFont>,
        case: TextMeasureCase,
        constraints: Constraints,
        maxLines: Int,
    ): TextLayoutResult = measurer.measure(
        text = case.sample.text,
        style = case.styleWith(fonts.getValue(case.font)),
        overflow = case.overflow,
        softWrap = true,
        maxLines = maxLines,
        constraints = constraints,
        density = case.densityAt(deviceDensity),
        skipCache = true,
    )

    private fun measuredLineLimit(case: TextMeasureCase, measured: TextLayoutResult): Int =
        if (case.overflow == TextOverflow.Ellipsis) {
            minOf(case.limit.maxLines, measured.lineCount)
        } else {
            case.limit.maxLines
        }

    private fun linesOf(drawn: TextLayoutResult, measured: TextLayoutResult): String? {
        val drawnLines = (0 until drawn.lineCount).map { drawn.getLineEnd(it, visibleEnd = true) }
        val measuredLines = (0 until measured.lineCount).map { measured.getLineEnd(it, visibleEnd = true) }
        val sameEllipsis = (0 until drawn.lineCount).all { drawn.isLineEllipsized(it) == measured.isLineEllipsized(it) }
        val same = drawnLines == measuredLines &&
            sameEllipsis &&
            drawn.size == measured.size &&
            drawn.firstBaseline == measured.firstBaseline &&
            drawn.lastBaseline == measured.lastBaseline
        return if (same) null else "drawn $drawnLines ${drawn.size} measured $measuredLines ${measured.size}"
    }

    private class RedrawOutcome(
        val comparisons: Int,
        val oldLimitMismatches: List<String>,
        val measuredLimitMismatches: List<String>,
    )
}
