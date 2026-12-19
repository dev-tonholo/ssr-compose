package dev.tonholo.ssrcompose.contracttests.textgate

import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class EllipsisFixDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val deviceDensity = context.resources.displayMetrics.density

    @Test
    fun given_every_case__when_remeasured_with_measured_limit__then_no_line_differs() {
        // Arrange
        val fonts = loadFonts()

        // Act
        val outcome = remeasureOnMainThread(fonts)

        // Assert
        MeasureCheckOutput.device(density = deviceDensity)
        MeasureCheckOutput.line(
            "ellipsis fix: ${outcome.comparisons} comparisons, " +
                "${outcome.oldLimitMismatches.size} with the old line limit, " +
                "${outcome.measuredLimitMismatches.size} with the measured line limit",
        )
        assertTrue(
            actual = outcome.measuredLimitMismatches.isEmpty(),
            message = "measured line limit: ${outcome.measuredLimitMismatches.size}\n" +
                outcome.measuredLimitMismatches.joinToString(separator = "\n"),
        )
        assumeTrue(
            "the old line limit does not reproduce the failure on this device, so the control is inconclusive",
            outcome.oldLimitMismatches.isNotEmpty(),
        )
    }

    private fun loadFonts(): Map<TextGateFont, LoadedFont> {
        val loader = FontFileLoader(
            copyDirectory = context.cacheDir,
            classLoader = checkNotNull(javaClass.classLoader),
        )
        return TextGateFont.entries.associateWith(loader::load)
    }

    private fun remeasureOnMainThread(fonts: Map<TextGateFont, LoadedFont>): RemeasureOutcome {
        var outcome: RemeasureOutcome? = null
        instrumentation.runOnMainSync { outcome = remeasureAll(fonts) }
        return checkNotNull(outcome)
    }

    private fun remeasureAll(fonts: Map<TextGateFont, LoadedFont>): RemeasureOutcome {
        val measurer = CaseMeasurer(
            textMeasurer = TextMeasurer(
                defaultFontFamilyResolver = createFontFamilyResolver(context),
                defaultDensity = TextMeasureCases.all.first().densityAt(deviceDensity),
                defaultLayoutDirection = LayoutDirection.Ltr,
            ),
            fonts = fonts,
            deviceDensity = deviceDensity,
        )
        val remeasures = TextMeasureCases.all.flatMap { case ->
            remeasureEveryConstraint(measurer = measurer, case = case)
        }
        return RemeasureOutcome(
            comparisons = remeasures.size,
            oldLimitMismatches = remeasures.mapNotNull { remeasure ->
                remeasure.oldLimit?.let { "${remeasure.subject} $it" }
            },
            measuredLimitMismatches = remeasures.mapNotNull { remeasure ->
                remeasure.measuredLimit?.let { "${remeasure.subject} $it" }
            },
        )
    }

    private fun remeasureEveryConstraint(measurer: CaseMeasurer, case: TextMeasureCase): List<Remeasure> {
        val ownWidth = measurer
            .measure(case = case, constraints = Constraints(), maxLines = case.limit.maxLines)
            .size.width
        return TextMeasureConstraint.entries.map { constraint ->
            remeasure(measurer = measurer, case = case, constraint = constraint, ownWidth = ownWidth)
        }
    }

    private fun remeasure(
        measurer: CaseMeasurer,
        case: TextMeasureCase,
        constraint: TextMeasureConstraint,
        ownWidth: Int,
    ): Remeasure {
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
        val fixedBox = Constraints.fixed(width = measured.size.width, height = measured.size.height)
        val oldLimitRemeasured = measurer.measure(
            case = case,
            constraints = fixedBox,
            maxLines = case.limit.maxLines,
        )
        val measuredLimitRemeasured = measurer.measure(
            case = case,
            constraints = fixedBox,
            maxLines = measuredLineLimit(case = case, measured = measured),
        )
        return Remeasure(
            subject = "${case.id} [$constraint]",
            oldLimit = mismatchOf(remeasured = oldLimitRemeasured, measured = measured),
            measuredLimit = mismatchOf(remeasured = measuredLimitRemeasured, measured = measured),
        )
    }

    private fun measuredLineLimit(case: TextMeasureCase, measured: TextLayoutResult): Int =
        if (case.overflow == TextOverflow.Ellipsis) {
            minOf(case.limit.maxLines, measured.lineCount)
        } else {
            case.limit.maxLines
        }

    private fun mismatchOf(remeasured: TextLayoutResult, measured: TextLayoutResult): String? {
        val remeasuredLines = lineEnds(layout = remeasured)
        val measuredLines = lineEnds(layout = measured)
        val same = remeasuredLines == measuredLines &&
            (0 until remeasured.lineCount).all {
                remeasured.isLineEllipsized(it) == measured.isLineEllipsized(it)
            } &&
            remeasured.size == measured.size &&
            remeasured.firstBaseline == measured.firstBaseline &&
            remeasured.lastBaseline == measured.lastBaseline
        if (same) return null
        return "remeasured $remeasuredLines ${remeasured.size} measured $measuredLines ${measured.size}"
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

    private class Remeasure(
        val subject: String,
        val oldLimit: String?,
        val measuredLimit: String?,
    )

    private class RemeasureOutcome(
        val comparisons: Int,
        val oldLimitMismatches: List<String>,
        val measuredLimitMismatches: List<String>,
    )
}
