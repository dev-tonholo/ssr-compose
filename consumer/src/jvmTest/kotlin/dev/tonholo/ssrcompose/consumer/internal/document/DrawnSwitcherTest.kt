package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.internal.measure.WithSlotLocals
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.composeOnce
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.semanticsNodes
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.consumer.testing.withTraceCount
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.message.ActionId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val CARD = 2
private const val AFTER = 3
private const val SWITCHER = 4
private const val OTHER_SWITCHER = 5
private const val GAINED = 6
private const val IDS_PER_SWITCHER = 10
private const val FIRST_ROW_ID = 100
private const val FEW_ROWS = 10
private const val MANY_ROWS = 1_000
private const val OVER_LIST = 70f
private const val PANEL = "panel"
private const val CONTENT = "content"
private const val NODE_TRACE = "DrawnNode"
private const val WIDTH = 100f
private const val HEIGHT = 20f
private const val TALL = 60f
private const val WIDE = 160f
private const val AFTER_HEIGHT = 40f
private const val LOW = 100f
private const val SCROLL_HEIGHT = 200f
private const val COLLAPSED = "Collapsed"
private const val EXPANDED = "Expanded"
private const val THIRD = "Third"
private const val SWITCHER_TRACE = "SwitcherNodes"
private val VARIANT_ACTION = ActionId(value = "variant")
private val OTHER_ACTION = ActionId(value = "other")
private val AFTER_ACTION = ActionId(value = "after")
private val INSIDE_SWITCHER = Offset(x = 50f, y = 10f)
private val TOP_OF_SWITCHER = Offset(x = 50f, y = 5f)
private val OVERLAPPED = Offset(x = 50f, y = 15f)
private val ON_SECOND_ROW = Offset(x = 50f, y = 30f)
private val BELOW_SWITCHER = Offset(x = 50f, y = 40f)
private val ON_BUTTON = Offset(x = 50f, y = 80f)
private val BESIDE_SWITCHER = Offset(x = 130f, y = 10f)

private fun text(id: Int, label: String, y: Float = 0f, click: Click? = null) = DocumentNode.Text(
    id = id,
    x = 0f,
    y = y,
    width = WIDTH,
    height = HEIGHT,
    text = label,
    style = plainStyle(),
    click = click,
)

private fun box(
    id: Int,
    x: Float = 0f,
    y: Float = 0f,
    width: Float = WIDTH,
    height: Float = HEIGHT,
    click: Click? = null,
    children: List<DocumentNode> = emptyList(),
) = DocumentNode.Box(
    id = id,
    x = x,
    y = y,
    width = width,
    height = height,
    click = click,
    children = children,
)

private fun switcher(
    vararg variants: List<DocumentNode>,
    id: Int = SWITCHER,
    y: Float = 0f,
    selected: Int = 0,
) = DocumentNode.Switcher(
    id = id,
    x = 0f,
    y = y,
    width = WIDTH,
    height = HEIGHT,
    selected = selected,
    largestWidth = WIDE,
    largestHeight = SCROLL_HEIGHT,
    variants = variants.toList(),
)

private fun switchTo(variant: Int, switcher: Int = SWITCHER) = Click.Local(switcher = switcher, variant = variant)

private fun variantNodeId(switcher: Int, variant: Int) = switcher * IDS_PER_SWITCHER + variant

private fun labelled(switcher: Int = SWITCHER, y: Float = 0f, selected: Int = 0) = switcher(
    listOf(
        text(
            id = variantNodeId(switcher = switcher, variant = 0),
            label = COLLAPSED,
            click = switchTo(variant = 1, switcher = switcher),
        ),
    ),
    listOf(text(id = variantNodeId(switcher = switcher, variant = 1), label = EXPANDED)),
    id = switcher,
    y = y,
    selected = selected,
)

private fun expandable(
    width: Float = WIDTH,
    height: Float = TALL,
    id: Int = SWITCHER,
    action: ActionId = VARIANT_ACTION,
) = switcher(
    listOf(
        box(id = variantNodeId(switcher = id, variant = 0), click = switchTo(variant = 1, switcher = id)),
    ),
    listOf(
        box(
            id = variantNodeId(switcher = id, variant = 1),
            width = width,
            height = height,
            click = Click.Remote(action = action),
        ),
    ),
    id = id,
)

private val boxAfter = box(id = AFTER, y = HEIGHT, height = AFTER_HEIGHT, click = Click.Remote(action = AFTER_ACTION))

private fun inCard(switcher: DocumentNode) = documentOf(box(id = CARD, children = listOf(switcher)), boxAfter)

private class Screen(
    val scene: ImageComposeScene,
    first: ScreenDocument,
    choices: SwitcherChoices?,
    appAfter: @Composable () -> Unit,
) {
    val switched = mutableListOf<Pair<Int, Int>>()
    val actions = mutableListOf<ActionId>()
    private var shown by mutableStateOf(shownFrame(revision = 1L, document = first))

    init {
        val reports = ScreenReports(onRemoteClick = { actions += it })
        scene.setContent {
            CompositionLocalProvider(
                LocalSwitcherChoices provides (choices ?: LocalSwitcherChoices.current),
                LocalSwitched provides { switcher, variant -> switched += switcher to variant },
            ) {
                val fonts = rememberBundledFonts()
                val components = remember(fonts) { panels(fonts = fonts) }
                Box {
                    ScreenContent(shown = shown, pending = null, components = components, reports = reports)
                    appAfter()
                }
            }
        }
        scene.render().close()
    }

    fun show(next: ScreenDocument) {
        shown = shownFrame(revision = shown.revision + 1, document = next, held = shown.applied)
        scene.render().close()
    }

    fun tap(position: Offset) {
        scene.sendPointerEvent(eventType = PointerEventType.Press, position = position)
        scene.sendPointerEvent(eventType = PointerEventType.Release, position = position)
        scene.render().close()
    }

    fun texts(): List<String> = scene.semanticsNodes()
        .flatMap { node -> node.config.getOrNull(key = SemanticsProperties.Text).orEmpty() }
        .map { it.text }
}

private fun panels(fonts: DocumentFonts) = AppComponents(
    fonts = fonts,
    bindings = ComponentBindings {
        bind(name = PANEL) { scope -> scope.slot(name = CONTENT)() }
    },
)

private fun panelWith(node: DocumentNode) = componentNode(id = CARD, name = PANEL)
    .copy(width = WIDTH, height = HEIGHT, maxWidth = WIDTH)
    .copy(slots = mapOf(CONTENT to SlotContent(width = WIDTH, height = HEIGHT, nodes = listOf(node))))

private fun scroll(vararg children: DocumentNode) = DocumentNode.Scroll(
    id = CARD,
    x = 0f,
    y = 0f,
    width = WIDTH,
    height = SCROLL_HEIGHT / 2,
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    contentWidth = WIDTH,
    contentHeight = SCROLL_HEIGHT,
    children = children.toList(),
)

private fun textRows(rows: Int) = Array<DocumentNode>(rows) { row ->
    text(id = FIRST_ROW_ID + row, label = "Row $row", y = row * HEIGHT)
}

private fun switcherRows(rows: Int) = Array<DocumentNode>(rows) { row ->
    box(id = FIRST_ROW_ID + row, y = row * HEIGHT, children = listOf(expandable(id = FIRST_ROW_ID + rows + row)))
}

private fun compositionsToGainASwitcher(rows: Int): Int =
    withTraceCount(matches = { info -> NODE_TRACE in info }) { compositions ->
        onScreen(document = documentOf(*textRows(rows = rows))) {
            compositions.reset()
            show(next = documentOf(*textRows(rows = rows), labelled()))
            compositions.value
        }
    }

private fun <T> onScreen(
    document: ScreenDocument,
    choices: SwitcherChoices? = SwitcherChoices(),
    appAfter: @Composable () -> Unit = {},
    act: Screen.() -> T,
) = withDesktopScene { scene ->
    Screen(scene = scene, first = document, choices = choices, appAfter = appAfter).act()
}

private fun textsAfterATap(document: ScreenDocument, choices: SwitcherChoices? = SwitcherChoices()) =
    onScreen(document = document, choices = choices) {
        tap(position = INSIDE_SWITCHER)
        texts()
    }

private fun actionsOfTaps(document: ScreenDocument, positions: List<Offset>) = onScreen(document = document) {
    positions.forEach { tap(position = it) }
    actions
}

class DrawnSwitcherTest {
    @Test
    fun `given a local click, when tapped, then the chosen variant shows and is reported`() {
        // Arrange
        val document = documentOf(labelled())

        // Act
        val result = onScreen(document = document) {
            tap(position = INSIDE_SWITCHER)
            texts() to switched
        }

        // Assert
        assertEquals(expected = listOf(EXPANDED) to listOf(SWITCHER to 1), actual = result)
    }

    @Test
    fun `given a switcher inside a card, when its larger variant shows, then it takes a tap over the box after`() {
        // Arrange
        val document = inCard(switcher = expandable())

        // Act
        val actions = actionsOfTaps(document = document, positions = listOf(INSIDE_SWITCHER, BELOW_SWITCHER))

        // Assert
        assertEquals(expected = listOf(VARIANT_ACTION), actual = actions)
    }

    @Test
    fun `given two larger variants in a row, when the first covers the second, then the first takes the tap`() {
        // Arrange
        val first = box(id = CARD, children = listOf(expandable()))
        val second = box(
            id = GAINED,
            y = HEIGHT,
            children = listOf(expandable(id = OTHER_SWITCHER, action = OTHER_ACTION)),
        )
        val document = documentOf(first, second, boxAfter.copy(y = HEIGHT + HEIGHT))

        // Act
        val taps = listOf(ON_SECOND_ROW, INSIDE_SWITCHER, ON_SECOND_ROW)
        val actions = actionsOfTaps(document = document, positions = taps)

        // Assert
        assertEquals(expected = listOf(VARIANT_ACTION), actual = actions)
    }

    @Test
    fun `given a raised switcher, when a smaller variant is chosen, then the later node is on top again`() {
        // Arrange
        val switcher = switcher(
            listOf(box(id = 40, click = switchTo(variant = 1))),
            listOf(box(id = 41, click = switchTo(variant = 0)), box(id = 42, y = HEIGHT, height = AFTER_HEIGHT)),
        )
        val later = box(id = AFTER, y = HEIGHT / 2, click = Click.Remote(action = AFTER_ACTION))
        val document = documentOf(box(id = CARD, children = listOf(switcher)), later)

        // Act
        val taps = listOf(TOP_OF_SWITCHER, TOP_OF_SWITCHER, OVERLAPPED)
        val actions = actionsOfTaps(document = document, positions = taps)

        // Assert
        assertEquals(expected = listOf(AFTER_ACTION), actual = actions)
    }

    @Test
    fun `given app content after the document, when a variant overflows, then the content stays on top`() {
        // Arrange
        var appTaps = 0
        val app = Modifier.padding(top = HEIGHT.dp).size(width = WIDTH.dp, height = TALL.dp).clickable { appTaps += 1 }

        // Act
        onScreen(document = documentOf(expandable()), appAfter = { Box(modifier = app) }) {
            tap(position = INSIDE_SWITCHER)
            tap(position = BELOW_SWITCHER)
        }

        // Assert
        assertEquals(expected = 1, actual = appTaps)
    }

    @Test
    fun `given a screen that gains a switcher, when its wider variant shows, then it takes a tap beside it`() {
        // Arrange
        val beside = box(id = AFTER, x = WIDTH, click = Click.Remote(action = AFTER_ACTION))
        val wider = documentOf(expandable(width = WIDE, height = HEIGHT), beside)

        // Act
        val actions = onScreen(document = documentOf(box(id = GAINED), beside)) {
            show(next = wider)
            tap(position = INSIDE_SWITCHER)
            tap(position = BESIDE_SWITCHER)
            actions
        }

        // Assert
        assertEquals(expected = listOf(VARIANT_ACTION), actual = actions)
    }

    @Test
    fun `given a choice, when a new document still names the old selected variant, then the choice stays`() {
        // Arrange
        val next = documentOf(labelled(y = LOW))

        // Act
        val shown = onScreen(document = documentOf(labelled())) {
            tap(position = INSIDE_SWITCHER)
            show(next = next)
            texts()
        }

        // Assert
        assertEquals(expected = listOf(EXPANDED), actual = shown)
    }

    @Test
    fun `given a choice out of range in a new document, when drawn, then the selected variant shows`() {
        // Arrange
        val three = switcher(
            listOf(text(id = 40, label = COLLAPSED, click = switchTo(variant = 2))),
            listOf(text(id = 41, label = EXPANDED)),
            listOf(text(id = 42, label = THIRD)),
        )

        // Act
        val shown = onScreen(document = documentOf(three)) {
            tap(position = INSIDE_SWITCHER)
            show(next = documentOf(labelled(selected = 1)))
            texts()
        }

        // Assert
        assertEquals(expected = listOf(EXPANDED), actual = shown)
    }

    @Test
    fun `given two switchers, when one is tapped, then only that one recomposes`() {
        // Arrange
        val document = documentOf(labelled(), labelled(switcher = OTHER_SWITCHER, y = LOW))

        withTraceCount(matches = { info -> SWITCHER_TRACE in info }) { recompositions ->
            onScreen(document = document) {
                recompositions.reset()

                // Act
                tap(position = INSIDE_SWITCHER)
            }

            // Assert
            assertEquals(expected = 1, actual = recompositions.value)
        }
    }

    @Test
    fun `given no choices provided, when tapped, then the selected variant stays`() {
        // Arrange
        val document = documentOf(labelled())

        // Act
        val shown = textsAfterATap(document = document, choices = null)

        // Assert
        assertEquals(expected = listOf(COLLAPSED), actual = shown)
    }

    @Test
    fun `given a switcher in a scroll, when a variant is chosen, then it shows`() {
        // Arrange
        val document = documentOf(scroll(labelled()))

        // Act
        val shown = textsAfterATap(document = document)

        // Assert
        assertEquals(expected = listOf(EXPANDED), actual = shown)
    }

    @Test
    fun `given a switcher in a scroll, when its variant covers a later row, then it takes the tap over the row`() {
        // Arrange
        val row = box(id = GAINED, y = HEIGHT, height = AFTER_HEIGHT, click = Click.Remote(action = AFTER_ACTION))
        val document = documentOf(scroll(expandable(), row))

        // Act
        val actions = actionsOfTaps(document = document, positions = listOf(INSIDE_SWITCHER, BELOW_SWITCHER))

        // Assert
        assertEquals(expected = listOf(VARIANT_ACTION), actual = actions)
    }

    @Test
    fun `given a button over a scroll, when a variant stays inside the scroll, then the button takes the tap`() {
        // Arrange
        val button = box(id = AFTER, y = OVER_LIST, click = Click.Remote(action = AFTER_ACTION))
        val document = documentOf(scroll(expandable(height = AFTER_HEIGHT)), button)

        // Act
        val actions = actionsOfTaps(document = document, positions = listOf(INSIDE_SWITCHER, ON_BUTTON))

        // Assert
        assertEquals(expected = listOf(AFTER_ACTION), actual = actions)
    }

    @Test
    fun `given a later node that only overlaps a card, when the variant misses it, then the node stays on top`() {
        // Arrange
        val overlapping = box(id = AFTER, y = HEIGHT / 2, click = Click.Remote(action = AFTER_ACTION))
        val wide = expandable(width = WIDE, height = HEIGHT)
        val document = documentOf(box(id = GAINED, children = listOf(wide)), overlapping)

        // Act
        val actions = actionsOfTaps(document = document, positions = listOf(TOP_OF_SWITCHER, OVERLAPPED))

        // Assert
        assertEquals(expected = listOf(AFTER_ACTION), actual = actions)
    }

    @Test
    fun `given a switcher in a slot, when its larger variant shows, then it takes a tap over the node after`() {
        // Arrange
        val document = documentOf(panelWith(node = expandable()), boxAfter)

        // Act
        val actions = actionsOfTaps(document = document, positions = listOf(INSIDE_SWITCHER, BELOW_SWITCHER))

        // Assert
        assertEquals(expected = listOf(VARIANT_ACTION), actual = actions)
    }

    @Test
    fun `given 1000 rows with a switcher each, when one is tapped, then only its row is placed again`() {
        // Arrange
        val document = shownFrame(revision = 1L, document = documentOf(*switcherRows(rows = MANY_ROWS))).applied
        val choices = SwitcherChoices()
        val counts = LayoutCounts()

        withDesktopScene { scene ->
            scene.setContent {
                CompositionLocalProvider(LocalSwitcherChoices provides choices) {
                    val raising = rememberSwitcherRaising(document = document)
                    document.document.root.children.forEach { row ->
                        Box(modifier = Modifier.raisedTo(zIndex = raising?.zIndexStateOf(id = row.id)).counted(counts))
                    }
                }
            }
            scene.render().close()
            counts.reset()

            // Act
            choices.choose(switcher = FIRST_ROW_ID + MANY_ROWS, variant = 1)
            scene.render().close()
        }

        // Assert
        assertEquals(expected = 1, actual = counts.placed)
    }

    @Test
    fun `given a slot of the shown screen, when its locals are replayed to measure, then nothing raises it`() {
        // Arrange
        var captured: CompositionLocalContext? = null
        var replayed: SwitcherRaising? = null
        val raising = SwitcherRaising(choices = SwitcherChoices())

        // Act
        composeOnce {
            CompositionLocalProvider(LocalSwitcherRaising provides raising) {
                captured = currentCompositionLocalContext
            }
            captured?.let { context -> WithSlotLocals(context = context) { replayed = LocalSwitcherRaising.current } }
        }

        // Assert
        assertNull(actual = replayed)
    }

    @Test
    fun `given a choice, when its switcher is dropped and drawn again, then the selected variant shows`() {
        // Arrange
        val choices = SwitcherChoices()

        // Act
        val shown = onScreen(document = documentOf(labelled()), choices = choices) {
            tap(position = INSIDE_SWITCHER)
            choices.keepOnly(switchers = emptySet())
            scene.render().close()
            texts()
        }

        // Assert
        assertEquals(expected = listOf(COLLAPSED), actual = shown)
    }

    @Test
    fun `given a screen with no switcher, when it gains one, then its rows do not compose again`() {
        // Arrange
        val few = compositionsToGainASwitcher(rows = FEW_ROWS)

        // Act
        val many = compositionsToGainASwitcher(rows = FEW_ROWS * 2)

        // Assert
        assertEquals(expected = few, actual = many)
    }

    @Test
    fun `given a choice, when its switcher is not kept, then the selected variant is back`() {
        // Arrange
        val choices = SwitcherChoices()
        choices.choose(switcher = SWITCHER, variant = 1)
        choices.choose(switcher = OTHER_SWITCHER, variant = 1)

        // Act
        choices.keepOnly(switchers = setOf(SWITCHER))

        // Assert
        val shown = listOf(SWITCHER, OTHER_SWITCHER).map { choices.variantOf(node = labelled(switcher = it)) }
        assertEquals(expected = listOf(1, 0), actual = shown)
    }
}
