package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ExperimentalComposeApi
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import java.util.WeakHashMap
import kotlin.math.roundToInt
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.skia.Image

internal const val ROW = "row"
internal const val LABEL = "label"
internal const val ROW_SIDE = 10f
internal const val VIEWPORT_SIDE = 100f
internal const val ROWS_SCROLL_ID = 2
internal const val FIRST_ROW_NODE_ID = 10
internal const val CONSUMER_TRACE = "dev.tonholo.ssrcompose.consumer."
private const val FIRST_REVISION = 1L
private const val SETTLE_FRAMES = 60
private val FRAME_TIME = 16.milliseconds
private val frameClocks = WeakHashMap<ImageComposeScene, Long>()

/** Draws the rows of a scroll and records what the binding of each row is asked to do. */
internal class RowsProbe {
    val composed = mutableListOf<String>()
    val measured = mutableListOf<String>()
    val fonts = mutableListOf<String?>()
    val remembered = mutableMapOf<String, MutableList<Any>>()

    /** How many text sizes were turned into pixels, which a text does each time it is laid out. */
    var textSizesResolved = 0
    val components = AppComponents(
        fonts = DocumentFonts { family ->
            fonts += family
            FontFamily.SansSerif
        },
        bindings = ComponentBindings {
            bind(name = ROW) { scope ->
                val label = scope.text(name = LABEL)
                composed += label
                remembered.getOrPut(key = label) { mutableListOf() } += remember { Any() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { contentDescription = label }
                        .layout { measurable, constraints ->
                            measured += label
                            val placeable = measurable.measure(constraints = constraints)
                            layout(width = placeable.width, height = placeable.height) {
                                placeable.place(x = 0, y = 0)
                            }
                        },
                )
            }
        },
    )

    fun onTextSize() {
        textSizesResolved += 1
    }

    fun clear() {
        composed.clear()
        measured.clear()
        fonts.clear()
        textSizesResolved = 0
    }
}

/** A [Density] that tells [onResolved] each time the font scale is read, which a text does to size itself. */
private class TextSizeCountingDensity(
    private val delegate: Density,
    private val onResolved: () -> Unit,
) : Density by delegate {
    override val fontScale: Float
        get() {
            onResolved()
            return delegate.fontScale
        }
}

/** What one row of the scroll is, as Compose's semantics tree of the scene holds it. */
internal data class SceneRow(val label: String, val isPlaced: Boolean, val x: Float, val y: Float)

internal fun rowLabel(index: Int) = "row-$index"

/** A row at [x], [y] that is [width] by [height] and says [label] through its component values. */
internal fun rowNode(
    index: Int,
    x: Float,
    y: Float,
    width: Float,
    height: Float,
) = componentNode(
    id = FIRST_ROW_NODE_ID + index,
    name = ROW,
    values = mapOf(LABEL to DataValue.Text(value = rowLabel(index = index))),
).copy(x = x, y = y, width = width, height = height, maxWidth = width, maxHeight = height)

/** [count] rows of [ROW_SIDE] along the axis, each one after the other, in a scroll that shows [VIEWPORT_SIDE]. */
internal fun scrollOfRows(
    count: Int,
    orientation: DocumentNode.Scroll.Orientation = DocumentNode.Scroll.Orientation.Vertical,
): ScreenDocument = scrollOf(
    children = rowsOf(count = count, orientation = orientation),
    orientation = orientation,
    content = count * ROW_SIDE,
)

internal fun rowsOf(
    count: Int,
    orientation: DocumentNode.Scroll.Orientation = DocumentNode.Scroll.Orientation.Vertical,
): List<DocumentNode.Component> = (0 until count).map { index ->
    if (orientation == DocumentNode.Scroll.Orientation.Vertical) {
        rowNode(index = index, x = 0f, y = index * ROW_SIDE, width = VIEWPORT_SIDE, height = ROW_SIDE)
    } else {
        rowNode(index = index, x = index * ROW_SIDE, y = 0f, width = ROW_SIDE, height = VIEWPORT_SIDE)
    }
}

/** A scroll of [children] with [content] along its axis, in a viewport of [VIEWPORT_SIDE] by [VIEWPORT_SIDE]. */
internal fun scrollOf(
    children: List<DocumentNode>,
    orientation: DocumentNode.Scroll.Orientation,
    content: Float,
): ScreenDocument {
    val vertical = orientation == DocumentNode.Scroll.Orientation.Vertical
    return documentOf(
        DocumentNode.Scroll(
            id = ROWS_SCROLL_ID,
            x = 0f,
            y = 0f,
            width = VIEWPORT_SIDE,
            height = VIEWPORT_SIDE,
            orientation = orientation,
            contentWidth = if (vertical) VIEWPORT_SIDE else content,
            contentHeight = if (vertical) content else VIEWPORT_SIDE,
            children = children,
        ),
    )
}

/** Shows [document] as `SsrScreen` draws a shown screen, and draws one frame. */
internal fun ImageComposeScene.show(
    document: ScreenDocument,
    probe: RowsProbe,
    reports: ScreenReports = ScreenReports(),
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    components: AppComponents = probe.components,
    density: Float = 1f,
) {
    val shown = shownFrame(revision = FIRST_REVISION, document = document, density = density)
    setContent {
        val density = LocalDensity.current
        val counting = remember(density) { TextSizeCountingDensity(delegate = density, onResolved = probe::onTextSize) }
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection, LocalDensity provides counting) {
            ScreenContent(shown = shown, pending = null, components = components, reports = reports)
        }
    }
    renderNextFrame()
}


/** Every row in the semantics tree, in the tree's order. */
internal fun ImageComposeScene.rows(): List<SceneRow> =
    semanticsOwners.flatMap { owner -> owner.unmergedRootSemanticsNode.rowsBelow() }

internal fun ImageComposeScene.placedLabels(): List<String> =
    rows().filter { row -> row.isPlaced }.map { row -> row.label }

internal fun ImageComposeScene.row(index: Int): SceneRow =
    assertNotNull(actual = rows().firstOrNull { row -> row.label == rowLabel(index = index) })

/** Where the scroll container is, in px: how far it is scrolled and how much of the content it shows. */
internal class ScrollPosition(val offset: Int, val viewport: Int)

internal fun ImageComposeScene.scrollPosition(vertical: Boolean = true): ScrollPosition {
    val container = scrollContainer()
    val range = if (vertical) {
        container.config[SemanticsProperties.VerticalScrollAxisRange]
    } else {
        container.config[SemanticsProperties.HorizontalScrollAxisRange]
    }
    return ScrollPosition(
        offset = range.value().roundToInt(),
        viewport = if (vertical) container.size.height else container.size.width,
    )
}

/**
 * Moves the scroll by [delta] px along its axis with the container's own `ScrollBy` action, as a service does. Fails
 * when the scroll stays where it is.
 */
internal fun ImageComposeScene.scrollBy(delta: Float, vertical: Boolean = true) {
    val offsetBefore = scrollPosition(vertical = vertical).offset
    val action = assertNotNull(actual = scrollContainer().config.getOrNull(key = SemanticsActions.ScrollBy)?.action)
    assertTrue(actual = action(if (vertical) 0f else delta, if (vertical) delta else 0f))
    settle()
    assertNotEquals(illegal = offsetBefore, actual = scrollPosition(vertical = vertical).offset)
}

/** How many times the scene's compositions have been recomposed so far. */
@OptIn(ExperimentalComposeApi::class)
internal fun recompositionCount(): Long =
    Recomposer.runningRecomposers.value.sumOf { recomposer -> recomposer.changeCount }

/** Draws frames until what is animated or collected has had time to finish. */
internal fun ImageComposeScene.settle() {
    repeat(times = SETTLE_FRAMES) { renderNextFrame() }
}

/** Draws one frame, 16 ms after the last one drawn by [scrollBy], so that animated scrolls move. */
private fun ImageComposeScene.renderNextFrame() {
    drawNextFrame().close()
}

private fun ImageComposeScene.drawNextFrame(): Image {
    val next = frameClocks.getOrDefault(this, 0L) + FRAME_TIME.inWholeNanoseconds
    frameClocks[this] = next
    return render(nanoTime = next)
}

/** The pixels of one more frame, as the scene draws them, one ARGB value each, row after row. */
internal fun ImageComposeScene.pixels(): IntArray = drawNextFrame().use { image ->
    val bitmap = image.toComposeImageBitmap()
    IntArray(size = bitmap.width * bitmap.height).also { buffer -> bitmap.readPixels(buffer = buffer) }
}

private fun ImageComposeScene.scrollContainer(): SemanticsNode =
    semanticsOwners.firstNotNullOf { owner -> owner.unmergedRootSemanticsNode.findScrollContainer() }

private fun SemanticsNode.findScrollContainer(): SemanticsNode? =
    when {
        config.contains(key = SemanticsProperties.VerticalScrollAxisRange) ||
            config.contains(key = SemanticsProperties.HorizontalScrollAxisRange) -> this
        else -> children.firstNotNullOfOrNull { child -> child.findScrollContainer() }
    }

private fun SemanticsNode.rowsBelow(): List<SceneRow> {
    val label = config.getOrNull(key = SemanticsProperties.ContentDescription)?.firstOrNull()
    val own = if (label != null && label.startsWith(prefix = "row-")) {
        listOf(SceneRow(label = label, isPlaced = layoutInfo.isPlaced, x = positionInRoot.x, y = positionInRoot.y))
    } else {
        emptyList()
    }
    return own + children.flatMap { child -> child.rowsBelow() }
}
