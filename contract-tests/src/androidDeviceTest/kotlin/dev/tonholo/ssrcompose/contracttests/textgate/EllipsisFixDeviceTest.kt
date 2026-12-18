package dev.tonholo.ssrcompose.contracttests.textgate

import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.test.assertTrue
import org.junit.Test

class EllipsisFixDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val deviceDensity = context.resources.displayMetrics.density

    @Test
    fun given_every_case__when_drawn_with_measured_limit__then_no_line_differs() {
        // Arrange
        val fonts = loadFonts()

        // Act
        val outcome = redrawOnMainThread(fonts)

        // Assert
        MeasureCheckOutput.device(density = deviceDensity)
        MeasureCheckOutput.line(
            "ellipsis fix: ${outcome.comparisons} comparisons, " +
                "${outcome.oldLimitMismatches.size} with the old line limit, " +
                "${outcome.measuredLimitMismatches.size} with the measured line limit",
        )
        assertTrue(
            actual = outcome.oldLimitMismatches.isNotEmpty(),
            message = "the old line limit should reproduce the failure, found none",
        )
        assertTrue(
            actual = outcome.measuredLimitMismatches.isEmpty(),
            message = "measured line limit: ${outcome.measuredLimitMismatches.size}\n" +
                outcome.measuredLimitMismatches.joinToString(separator = "\n"),
        )
    }

    private fun loadFonts(): Map<TextGateFont, LoadedFont> {
        val loader = FontFileLoader(
            copyDirectory = context.cacheDir,
            classLoader = checkNotNull(javaClass.classLoader),
        )
        return TextGateFont.entries.associateWith(loader::load)
    }

    private fun redrawOnMainThread(fonts: Map<TextGateFont, LoadedFont>): RedrawOutcome {
        var outcome: RedrawOutcome? = null
        instrumentation.runOnMainSync { outcome = redrawAll(fonts) }
        return checkNotNull(outcome)
    }

    private fun redrawAll(fonts: Map<TextGateFont, LoadedFont>): RedrawOutcome {
        val measurer = CaseMeasurer(
            textMeasurer = TextMeasurer(
                defaultFontFamilyResolver = createFontFamilyResolver(context),
                defaultDensity = TextMeasureCases.all.first().densityAt(deviceDensity),
                defaultLayoutDirection = LayoutDirection.Ltr,
            ),
            fonts = fonts,
            deviceDensity = deviceDensity,
        )
        val redraws = TextMeasureCases.all.flatMap { case -> redrawEveryConstraint(measurer = measurer, case = case) }
        return RedrawOutcome(
            comparisons = redraws.size,
            oldLimitMismatches = redraws.mapNotNull { redraw -> redraw.oldLimit?.let { "${redraw.subject} $it" } },
            measuredLimitMismatches = redraws.mapNotNull { redraw ->
                redraw.measuredLimit?.let { "${redraw.subject} $it" }
            },
        )
    }

    private fun redrawEveryConstraint(measurer: CaseMeasurer, case: TextMeasureCase): List<Redraw> {
        val ownWidth = measurer
            .measure(case = case, constraints = Constraints(), maxLines = case.limit.maxLines)
            .size.width
        return TextMeasureConstraint.entries.map { constraint ->
            redraw(measurer = measurer, case = case, constraint = constraint, ownWidth = ownWidth)
        }
    }

    private fun redraw(
        measurer: CaseMeasurer,
        case: TextMeasureCase,
        constraint: TextMeasureConstraint,
        ownWidth: Int,
    ): Redraw {
        val query = constraint.queryFor(
            density = deviceDensity,
            ownWidthInPx = ownWidth,
            maxHeightInDp = case.limit.maxHeightInDp,
        )
        val measured = measurer.measure(
            case = case,
            constraints = query.toConstraints(),
            maxLines = case.limit.maxLines,
        )
        val box = Constraints.fixed(width = measured.size.width, height = measured.size.height)
        val oldLimitDrawn = measurer.measure(case = case, constraints = box, maxLines = case.limit.maxLines)
        val measuredLimitDrawn = measurer.measure(
            case = case,
            constraints = box,
            maxLines = measuredLineLimit(case = case, measured = measured),
        )
        return Redraw(
            subject = "${case.id} [$constraint]",
            oldLimit = linesOf(drawn = oldLimitDrawn, measured = measured),
            measuredLimit = linesOf(drawn = measuredLimitDrawn, measured = measured),
        )
    }

    private fun measuredLineLimit(case: TextMeasureCase, measured: TextLayoutResult): Int =
        if (case.overflow == TextOverflow.Ellipsis) {
            minOf(case.limit.maxLines, measured.lineCount)
        } else {
            case.limit.maxLines
        }

    private fun linesOf(drawn: TextLayoutResult, measured: TextLayoutResult): String? {
        val drawnLines = lineEnds(layout = drawn)
        val measuredLines = lineEnds(layout = measured)
        val same = drawnLines == measuredLines &&
            (0 until drawn.lineCount).all { drawn.isLineEllipsized(it) == measured.isLineEllipsized(it) } &&
            drawn.size == measured.size &&
            drawn.firstBaseline == measured.firstBaseline &&
            drawn.lastBaseline == measured.lastBaseline
        return if (same) null else "drawn $drawnLines ${drawn.size} measured $measuredLines ${measured.size}"
    }

    private fun lineEnds(layout: TextLayoutResult): List<Int> =
        (0 until layout.lineCount).map { line -> layout.getLineEnd(line, visibleEnd = true) }

    private class CaseMeasurer(
        private val textMeasurer: TextMeasurer,
        private val fonts: Map<TextGateFont, LoadedFont>,
        private val deviceDensity: Float,
    ) {
        fun measure(case: TextMeasureCase, constraints: Constraints, maxLines: Int): TextLayoutResult =
            textMeasurer.measure(
                text = case.sample.text,
                style = case.styleWith(fonts.getValue(case.font)),
                overflow = case.overflow,
                softWrap = true,
                maxLines = maxLines,
                constraints = constraints,
                density = case.densityAt(deviceDensity),
                skipCache = true,
            )
    }

    private class Redraw(
        val subject: String,
        val oldLimit: String?,
        val measuredLimit: String?,
    )

    private class RedrawOutcome(
        val comparisons: Int,
        val oldLimitMismatches: List<String>,
        val measuredLimitMismatches: List<String>,
    )
}
