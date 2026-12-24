package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.semanticsNodes
import dev.tonholo.ssrcompose.consumer.testing.textNode
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.consumer.testing.withTraceCount
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ActionId
import kotlin.test.Test
import kotlin.test.assertEquals

private const val CARD = 2
private const val AFTER = 3
private const val SWITCHER = 4
private const val OTHER_SWITCHER = 5
private const val GAINED = 6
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
private const val FOOTER = "Footer"
private const val SWITCHER_TRACE = "SwitcherNodes"
private val VARIANT_ACTION = ActionId(value = "variant")
private val AFTER_ACTION = ActionId(value = "after")
private val INSIDE_SWITCHER = Offset(x = 50f, y = 10f)
private val TOP_OF_SWITCHER = Offset(x = 50f, y = 5f)
private val OVERLAPPED = Offset(x = 50f, y = 15f)
private val BELOW_SWITCHER = Offset(x = 50f, y = 40f)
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

private fun labelled(switcher: Int = SWITCHER, y: Float = 0f, selected: Int = 0) = switcher(
    listOf(text(id = switcher * 10, label = COLLAPSED, click = switchTo(variant = 1, switcher = switcher))),
    listOf(text(id = switcher * 10 + 1, label = EXPANDED)),
    id = switcher,
    y = y,
    selected = selected,
)

private fun expandable(width: Float = WIDTH, height: Float = TALL) = switcher(
    listOf(box(id = 40, click = switchTo(variant = 1))),
    listOf(box(id = 41, width = width, height = height, click = Click.Remote(action = VARIANT_ACTION))),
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
    private var document by mutableStateOf(first)

    init {
        scene.setContent {
            CompositionLocalProvider(
                LocalSwitcherChoices provides (choices ?: LocalSwitcherChoices.current),
                LocalSwitched provides { switcher, variant -> switched += switcher to variant },
                LocalRemoteClick provides { actions += it },
            ) {
                Box {
                    DrawnDocument(document = document, fonts = rememberBundledFonts()) {}
                    appAfter()
                }
            }
        }
        scene.render().close()
    }

    fun show(next: ScreenDocument) {
        document = next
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
    fun `given a larger variant, when shown, then the node after the switcher stays where it was`() {
        // Arrange
        val tall = switcher(
            listOf(text(id = 40, label = COLLAPSED, click = switchTo(variant = 1))),
            listOf(text(id = 41, label = EXPANDED), box(id = 42, height = TALL)),
        )
        val document = documentOf(tall, text(id = AFTER, label = FOOTER, y = HEIGHT))

        // Act
        val top = onScreen(document = document) {
            tap(position = INSIDE_SWITCHER)
            scene.textNode(text = FOOTER).positionInRoot.y
        }

        // Assert
        assertEquals(expected = HEIGHT, actual = top)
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
        val scroll = DocumentNode.Scroll(
            id = CARD,
            x = 0f,
            y = 0f,
            width = WIDTH,
            height = SCROLL_HEIGHT,
            orientation = DocumentNode.Scroll.Orientation.Vertical,
            contentWidth = WIDTH,
            contentHeight = SCROLL_HEIGHT,
            children = listOf(labelled()),
        )

        // Act
        val shown = textsAfterATap(document = documentOf(scroll))

        // Assert
        assertEquals(expected = listOf(EXPANDED), actual = shown)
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
