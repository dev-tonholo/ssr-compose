package dev.tonholo.ssrcompose.producer.internal.text

import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrain
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextIntrinsics
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextLayoutDirection
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextLineHeight
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextMeasurement
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextOverflow as EngineTextOverflow
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextRequest
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** Validates `minLines` and `maxLines` with Compose `BasicText`'s exact checks and error messages. */
internal fun validateMinMaxLines(minLines: Int, maxLines: Int) {
    require(value = minLines > 0 && maxLines > 0) {
        "both minLines $minLines and maxLines $maxLines must be greater than zero"
    }
    require(value = minLines <= maxLines) {
        "minLines $minLines must be less than or equal to maxLines $maxLines"
    }
}

/** Caches the last `minLines` height by style and direction so text changes in the same style do not re-measure. */
internal class MinLinesCache {
    private var lastKey: MinLinesKey? = null
    private var lastHeightPx: Int = 0

    fun heightPx(layout: ServerTextLayout, request: TextRequest, minLines: Int): Int {
        val key = MinLinesKey(
            font = request.font,
            sizePx = request.sizePx,
            locale = request.locale,
            lineHeight = request.lineHeight,
            layoutDirection = request.layoutDirection,
            minLines = minLines,
        )
        if (key == lastKey) return lastHeightPx
        val height = layout.minLinesHeightPx(request = request, minLines = minLines)
        lastKey = key
        lastHeightPx = height
        return height
    }
}

private data class MinLinesKey(
    val font: TextFont,
    val sizePx: Float,
    val locale: Locale,
    val lineHeight: TextLineHeight?,
    val layoutDirection: TextLayoutDirection,
    val minLines: Int,
)

/**
 * Measure policy for server text that delegates measurement and intrinsics to [ServerTextLayout].
 */
internal class ServerTextMeasurePolicy(
    private val text: String,
    private val mark: ScaledTextMark,
    private val minLines: Int,
    private val scene: ScaledTextScene,
    private val layout: ServerTextLayout,
    private val minLinesCache: MinLinesCache,
) : MeasurePolicy {
    var effectiveMaxLines: Int = mark.maxLines
        private set

    private var lastMeasureRequest: TextRequest? = null
    private var lastMeasureMaxHeight: Int = Constraints.Infinity
    private var lastMeasurement: TextMeasurement? = null
    private var lastMeasuredMaxLines: Int = mark.maxLines
    private var lastEffectiveMaxLines: Int = mark.maxLines
    private var lastIntrinsicsRequest: TextRequest? = null
    private var lastIntrinsics: TextIntrinsics? = null

    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val baseRequest = layout.requestFor(
            text = text,
            mark = mark,
            scene = scene,
            density = density,
            layoutDirection = layoutDirection,
            constraints = constraints,
        ) ?: return zeroMeasureResult(constraints = constraints)

        val effectiveConstraints = effectiveConstraints(constraints = constraints, request = baseRequest)
        [val measured, val usedMaxLines] = measureWithCache(
            baseRequest = baseRequest,
            maxHeight = effectiveConstraints.maxHeight,
        )
        effectiveMaxLines = usedMaxLines
        val constrained = effectiveConstraints.constrain(
            size = IntSize(width = measured.widthPx, height = measured.heightPx),
        )
        return layout(
            width = constrained.width,
            height = constrained.height,
            alignmentLines = mapOf(
                FirstBaseline to measured.firstBaselinePx,
                LastBaseline to measured.lastBaselinePx,
            ),
        ) {}
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = intrinsicsFor(density = density, layoutDirection = layoutDirection)?.minWidthPx ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = intrinsicsFor(density = density, layoutDirection = layoutDirection)?.maxWidthPx ?: 0

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ): Int = intrinsicHeight(width = width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ): Int = intrinsicHeight(width = width)

    private fun MeasureScope.zeroMeasureResult(constraints: Constraints): MeasureResult {
        val constrained = constraints.constrain(size = IntSize.Zero)
        return layout(width = constrained.width, height = constrained.height) {}
    }

    private fun effectiveConstraints(constraints: Constraints, request: TextRequest): Constraints =
        if (minLines > 1) {
            val minHeightPx = minLinesCache.heightPx(layout = layout, request = request, minLines = minLines)
            Constraints(
                minWidth = constraints.minWidth,
                maxWidth = constraints.maxWidth,
                minHeight = minHeightPx.coerceAtMost(maximumValue = constraints.maxHeight),
                maxHeight = constraints.maxHeight,
            )
        } else {
            constraints
        }

    private fun measureWithCache(baseRequest: TextRequest, maxHeight: Int): Pair<TextMeasurement, Int> {
        val cached = lastMeasurement
        val ellipsisSameHeight =
            baseRequest.overflow != EngineTextOverflow.Ellipsis || maxHeight == lastMeasureMaxHeight
        if (cached != null && baseRequest == lastMeasureRequest && ellipsisSameHeight) {
            return cached to lastEffectiveMaxLines
        }
        var measured = layout.measure(request = baseRequest)
        var measuredMaxLines = baseRequest.maxLines
        if (
            baseRequest.overflow == EngineTextOverflow.Ellipsis &&
            measured.heightPx > maxHeight &&
            baseRequest.maxLines > 1
        ) {
            val fittingCount = measured.lineBottomsPx.count { bottom -> bottom <= maxHeight }
            val clampedMaxLines = max(fittingCount, 1)
            if (clampedMaxLines != baseRequest.maxLines) {
                measured = layout.measure(request = baseRequest.copy(maxLines = clampedMaxLines))
                measuredMaxLines = clampedMaxLines
            }
        }
        val usedMaxLines = if (baseRequest.overflow == EngineTextOverflow.Ellipsis) {
            max(min(baseRequest.maxLines, measured.lineCount), 1)
        } else {
            baseRequest.maxLines
        }
        lastMeasureRequest = baseRequest
        lastMeasureMaxHeight = maxHeight
        lastMeasurement = measured
        lastMeasuredMaxLines = measuredMaxLines
        lastEffectiveMaxLines = usedMaxLines
        return measured to usedMaxLines
    }

    private fun intrinsicsFor(density: Float, layoutDirection: LayoutDirection): TextIntrinsics? {
        val request = layout.requestFor(
            text = text,
            mark = mark,
            scene = scene,
            density = density,
            layoutDirection = layoutDirection,
            constraints = Constraints(),
        ) ?: return null
        val cached = lastIntrinsics
        return if (cached != null && request == lastIntrinsicsRequest) {
            cached
        } else {
            layout.intrinsics(request = request).also { computed ->
                lastIntrinsicsRequest = request
                lastIntrinsics = computed
            }
        }
    }

    private fun IntrinsicMeasureScope.intrinsicHeight(width: Int): Int {
        val request = layout.requestFor(
            text = text,
            mark = mark,
            scene = scene,
            density = density,
            layoutDirection = layoutDirection,
            constraints = Constraints(maxWidth = width),
        ) ?: return 0
        val cached = lastMeasurement
        val textHeight = if (
            cached != null &&
            request == lastMeasureRequest &&
            lastMeasuredMaxLines == request.maxLines
        ) {
            cached.heightPx
        } else {
            layout.measure(request = request).heightPx
        }
        return if (minLines > 1) {
            maxOf(textHeight, minLinesCache.heightPx(layout = layout, request = request, minLines = minLines))
        } else {
            textHeight
        }
    }
}
