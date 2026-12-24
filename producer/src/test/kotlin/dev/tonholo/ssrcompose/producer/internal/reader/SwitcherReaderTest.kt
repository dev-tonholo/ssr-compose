package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.LocalSwitcher
import dev.tonholo.ssrcompose.producer.LocalSwitcherScope
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.scene.ScreenScene
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherKey
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.documentOf
import dev.tonholo.ssrcompose.producer.testing.openTestScene
import dev.tonholo.ssrcompose.producer.testing.readSceneOf
import dev.tonholo.ssrcompose.producer.testing.readWithNoReports
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.withRenderedScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val WIDE_DP = 100
private const val SHORT_DP = 20
private const val TALL_DP = 60
private const val OFFSET_DP = 30
private const val PADDING_DP = 8
private const val NAME = "Badge"
private const val TEXT_SIZE_SP = 16
private const val FEWEST_VARIANTS = 2
private const val MOST_VARIANTS = 16

class SwitcherReaderTest {
    @Test
    fun `given two variants of different size, when read, then both are sent and the box is the selected one's`() {
        // Arrange
        val heights = listOf(SHORT_DP, TALL_DP)

        // Act
        val switcher = switcherOf { variant -> Block(height = heights[variant]) }

        // Assert
        assertEquals(expected = 0, actual = switcher.selected)
        assertEquals(expected = WIDE_DP.toFloat() to SHORT_DP.toFloat(), actual = switcher.width to switcher.height)
        val sent = switcher.variants.map { variant -> variant.single().height }
        assertEquals(expected = heights.map { height -> height.toFloat() }, actual = sent)
    }

    @Test
    fun `given a larger second variant, when read, then the largest size is its size`() {
        // Arrange
        val sides = listOf(SHORT_DP, TALL_DP)

        // Act
        val switcher = switcherOf { variant -> Block(width = sides[variant], height = sides[variant]) }

        // Assert
        assertEquals(expected = TALL_DP to TALL_DP, actual = switcher.largest())
    }

    @Test
    fun `given a node offset past its variant, when read, then the largest size holds it`() {
        // Arrange
        val offset = Modifier.offset(x = OFFSET_DP.dp, y = OFFSET_DP.dp)

        // Act
        val switcher = switcherOf { Block(width = SHORT_DP, modifier = offset) }

        // Assert
        val extent = SHORT_DP + OFFSET_DP
        assertEquals(expected = extent to extent, actual = switcher.largest())
    }

    @Test
    fun `given a variant with padding after its node, when read, then the largest size holds the padding`() {
        // Arrange
        val padding = Modifier.padding(end = PADDING_DP.dp, bottom = PADDING_DP.dp)

        // Act
        val switcher = switcherOf { variant ->
            Box(modifier = if (variant == 1) padding else Modifier) { Block(width = SHORT_DP) }
        }

        // Assert
        val extent = SHORT_DP + PADDING_DP
        assertEquals(expected = extent to extent, actual = switcher.largest())
    }

    @Test
    fun `given initial 1, when read, then selected is 1 and the box is the second variant's`() {
        // Arrange
        val heights = listOf(SHORT_DP, TALL_DP)

        // Act
        val switcher = documentOf {
            LocalSwitcher(variants = 2, initial = 1) { variant -> Block(height = heights[variant]) }
        }.onlySwitcher()

        // Assert
        assertEquals(expected = 1 to TALL_DP.toFloat(), actual = switcher.selected to switcher.height)
    }

    @Test
    fun `given a padded switcher, when read, then its box leaves the padding out and its nodes start at its corner`() {
        // Arrange
        val modifier = Modifier.padding(all = PADDING_DP.dp)

        // Act
        val switcher = documentOf { LocalSwitcher(variants = 2, modifier = modifier) { Block() } }.onlySwitcher()

        // Assert
        val node = switcher.variants.first().single()
        val corners = listOf(switcher.x, switcher.y, node.x, node.y)
        assertEquals(expected = listOf(PADDING_DP, PADDING_DP, 0, 0), actual = corners.map { it.toInt() })
        assertEquals(expected = WIDE_DP.toFloat() to SHORT_DP.toFloat(), actual = switcher.width to switcher.height)
    }

    @Test
    fun `given a switcher with a test tag before its padding, when read, then its box leaves the padding out`() {
        // Arrange
        val modifier = Modifier.testTag(tag = NAME).padding(all = PADDING_DP.dp)

        // Act
        val switcher = documentOf { LocalSwitcher(variants = 2, modifier = modifier) { Block() } }.onlySwitcher()

        // Assert
        assertEquals(expected = PADDING_DP to PADDING_DP, actual = switcher.x.toInt() to switcher.y.toInt())
        assertEquals(expected = WIDE_DP.toFloat() to SHORT_DP.toFloat(), actual = switcher.width to switcher.height)
        assertEquals(expected = WIDE_DP to SHORT_DP, actual = switcher.largest())
    }

    @Test
    fun `given an app component in the hidden variant, when read, then the screen is not sendable`() {
        // Arrange
        val nested = Modifier.clickable {}

        // Act
        val reason = reasonOf {
            LocalSwitcher(variants = 2) { variant ->
                if (variant > 0) {
                    Box(modifier = nested) { ConsumerComponent(catalogVersion = SESSION_CATALOG, name = NAME) }
                }
            }
        }

        // Assert
        assertEquals(expected = NotSendableReason.ComponentInSwitcher, actual = reason)
    }

    @Test
    fun `given a switcher with a background, click, semantics or scroll, when read, then it is not sendable`() {
        // Arrange
        val modifiers: List<@Composable () -> Modifier> = listOf(
            { Modifier.background(color = Color.Red) },
            { Modifier.clickable {} },
            { Modifier.clickable(enabled = false) {} },
            { Modifier.semantics { contentDescription = NAME } },
            { Modifier.semantics { disabled() } },
            { Modifier.semantics(mergeDescendants = true) {} },
            { Modifier.clearAndSetSemantics {} },
            { Modifier.clearAndSetSemantics { contentDescription = NAME } },
            { Modifier.verticalScroll(state = rememberScrollState()) },
        )

        // Act
        val reasons = modifiers.map { modifier ->
            reasonOf { LocalSwitcher(variants = 2, modifier = modifier()) { Block() } }
        }

        // Assert
        assertEquals(expected = modifiers.map { NotSendableReason.SwitcherModifier }, actual = reasons)
    }

    @Test
    fun `given 1 or 17 variants, or a variant out of range, when composed, then it throws`() {
        // Arrange
        val calls: List<@Composable () -> Unit> = listOf(
            { LocalSwitcher(variants = FEWEST_VARIANTS - 1) {} },
            { LocalSwitcher(variants = MOST_VARIANTS + 1) {} },
            { LocalSwitcher(variants = 2, initial = -1) {} },
            { LocalSwitcher(variants = 2, initial = 2) {} },
            { LocalSwitcher(variants = 2) { Block(modifier = Modifier.switchTo(variant = -1)) } },
            { LocalSwitcher(variants = 2) { Block(modifier = Modifier.switchTo(variant = 2)) } },
        )

        // Act
        val failures = calls.map { call -> runCatching { withRenderedScene(content = call) {} }.exceptionOrNull() }

        // Assert
        failures.forEach { failure -> assertIs<IllegalArgumentException>(value = failure) }
    }

    @Test
    fun `given a higher text in the hidden variant, when aligned by baseline, then the shown text is aligned`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP)

        // Act
        val [text, switcher] = documentOf {
            Row {
                ScaledBasicText(text = NAME, modifier = Modifier.alignByBaseline(), style = style)
                LocalSwitcher(variants = 2, modifier = Modifier.alignByBaseline()) { variant ->
                    Box(modifier = Modifier.padding(top = ((1 - variant) * OFFSET_DP).dp)) {
                        ScaledBasicText(text = NAME, style = style)
                    }
                }
            }
        }.root.children

        // Assert
        val shown = assertIs<DocumentNode.Switcher>(value = switcher).variants.first().single()
        assertEquals(expected = text.y, actual = switcher.y + shown.y)
    }

    @Test
    fun `given text in the hidden variant only, when aligned by baseline, then the shown one stands on it`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP)

        // Act
        val [block, switcher] = documentOf {
            Row {
                Block(modifier = Modifier.alignBy { measured -> measured.measuredHeight }, height = TALL_DP)
                LocalSwitcher(variants = 2, modifier = Modifier.alignByBaseline()) { variant ->
                    if (variant == 0) Block() else ScaledBasicText(text = NAME, style = style)
                }
            }
        }.root.children

        // Assert
        assertEquals(expected = block.y + block.height, actual = switcher.y + switcher.height)
    }

    @Test
    fun `given a live screen, when select is called, then it shows that variant and the content below moves`() {
        // Arrange
        val heights = listOf(SHORT_DP, TALL_DP)
        openTestScene(spec = SceneSpec()) {
            Column {
                LocalSwitcher(variants = 2) { variant -> Block(height = heights[variant]) }
                Block()
            }
        }.use { scene ->
            scene.render()
            val switcher = scene.read { roots -> roots.single().children.first().config[SwitcherKey] }

            // Act
            Snapshot.withMutableSnapshot { switcher.select(1) }
            val woke = scene.hasInvalidations()
            scene.render()
            val [shown, below] = scene.document().root.children

            // Assert
            assertTrue(actual = woke)
            assertEquals(expected = 1, actual = assertIs<DocumentNode.Switcher>(value = shown).selected)
            assertEquals(expected = TALL_DP.toFloat(), actual = below.y)
        }
    }

    @Test
    fun `given a variant the screen drops, when read, then no selection or switchTo click names it`() {
        // Arrange
        val count = mutableIntStateOf(value = 3)
        var first: LocalSwitcherScope? = null
        openTestScene(spec = SceneSpec()) {
            Column {
                LocalSwitcher(variants = count.intValue) {
                    first = first ?: this
                    Block()
                }
                first?.run { Block(modifier = Modifier.switchTo(variant = 2)) }
            }
        }.use { scene ->
            scene.render()
            val switcher = scene.read { roots -> roots.single().children.first().config[SwitcherKey] }
            Snapshot.withMutableSnapshot { switcher.select(2) }
            scene.render()

            // Act
            Snapshot.withMutableSnapshot { count.intValue = 2 }
            scene.render()
            val [shown, stale] = scene.document().root.children

            // Assert
            assertEquals(expected = 1, actual = assertIs<DocumentNode.Switcher>(value = shown).selected)
            assertNull(actual = stale.click())
        }
    }

    @Test
    fun `given a switchTo modifier kept from before, when the screen adds a variant, then its click still works`() {
        // Arrange
        val count = mutableIntStateOf(value = 2)
        openTestScene(spec = SceneSpec()) {
            LocalSwitcher(variants = count.intValue) { Block(modifier = remember { Modifier.switchTo(variant = 1) }) }
        }.use { scene ->
            scene.render()

            // Act
            Snapshot.withMutableSnapshot { count.intValue = 3 }
            scene.render()
            val switcher = scene.document().onlySwitcher()

            // Assert
            val clicks = switcher.variants.map { variant -> variant.single().click() }
            val expected = Click.Local(switcher = switcher.id, variant = 1)
            assertEquals(expected = listOf(expected, expected, expected), actual = clicks)
        }
    }

    @Test
    fun `given a switchTo box and a switchTo text, when read, then each has a local click with this switcher's id`() {
        // Arrange
        val style = robotoStyle(sizeSp = TEXT_SIZE_SP)

        // Act
        val switcher = switcherOf { variant ->
            val modifier = Modifier.switchTo(variant = 1 - variant)
            if (variant == 0) {
                Block(modifier = modifier)
            } else {
                ScaledBasicText(text = NAME, modifier = modifier, style = style)
            }
        }

        // Assert
        val expected = listOf(1, 0).map { variant -> Click.Local(switcher = switcher.id, variant = variant) }
        assertEquals(expected = expected, actual = switcher.variants.map { variant -> variant.single().click() })
    }

    @Test
    fun `given a nested switcher, when a click inside names the outer one, then it carries the outer id`() {
        // Arrange
        val variant = 1

        // Act
        val outer = switcherOf {
            val outerScope = this
            LocalSwitcher(variants = 2) {
                with(receiver = outerScope) { Block(modifier = Modifier.switchTo(variant = variant)) }
            }
        }

        // Assert
        val inner = assertIs<DocumentNode.Switcher>(value = outer.variants.first().single())
        val click = inner.variants.first().single().click()
        assertEquals(expected = Click.Local(switcher = outer.id, variant = variant), actual = click)
    }

    @Test
    fun `given a switchTo box read before its switcher, when read, then it carries that switcher's id`() {
        // Arrange
        var scope: LocalSwitcherScope? = null

        // Act
        val [box, switcher] = documentOf {
            Column {
                LocalSwitcher(variants = 2, modifier = Modifier.zIndex(zIndex = 1f)) { scope = this }
                scope?.run { Block(modifier = Modifier.switchTo(variant = 1)) }
            }
        }.root.children

        // Assert
        assertEquals(expected = Click.Local(switcher = switcher.id, variant = 1), actual = box.click())
    }

    @Test
    fun `given switchTo next to a clickable on one node, when read, then the screen is not sendable`() {
        // Arrange
        val modifiers: List<LocalSwitcherScope.() -> Modifier> = listOf(
            { Modifier.clickable {}.switchTo(variant = 1) },
            { Modifier.switchTo(variant = 1).clickable {} },
        )

        // Act
        val reasons = modifiers.map { modifier ->
            reasonOf { LocalSwitcher(variants = 2) { Block(modifier = modifier()) } }
        }

        // Assert
        assertEquals(expected = modifiers.map { NotSendableReason.SeveralClicks }, actual = reasons)
    }

    @Test
    fun `given a disabled switchTo node, when read, then it has no click`() {
        // Arrange
        val disabled = Modifier.semantics { disabled() }

        // Act
        val switcher = switcherOf { Block(modifier = disabled.switchTo(variant = 1)) }

        // Assert
        assertNull(actual = switcher.variants.first().single().click())
    }

    @Test
    fun `given switchTo boxes for switchers the document does not hold, when read, then they have no click`() {
        // Arrange
        var unplaced: LocalSwitcherScope? = null
        var inUnshownSlot: LocalSwitcherScope? = null
        val slot: @Composable () -> Unit = { LocalSwitcher(variants = 2) { inUnshownSlot = this } }

        // Act
        val [_, first, second] = documentOf {
            Column {
                Layout(content = { LocalSwitcher(variants = 2) { unplaced = this } }) { _, _ ->
                    layout(width = 0, height = 0) {}
                }
                ConsumerComponent(catalogVersion = SESSION_CATALOG, name = NAME, slots = mapOf(NAME to slot))
                unplaced?.run { Block(modifier = Modifier.switchTo(variant = 1)) }
                inUnshownSlot?.run { Block(modifier = Modifier.switchTo(variant = 1)) }
            }
        }.root.children

        // Assert
        assertEquals(expected = listOf(null, null), actual = listOf(first.click(), second.click()))
    }

    @Composable
    private fun Block(modifier: Modifier = Modifier, width: Int = WIDE_DP, height: Int = SHORT_DP) {
        Box(modifier = modifier.size(width = width.dp, height = height.dp).background(color = Color.Red))
    }

    private fun switcherOf(content: @Composable LocalSwitcherScope.(variant: Int) -> Unit): DocumentNode.Switcher =
        documentOf { LocalSwitcher(variants = 2, content = content) }.onlySwitcher()

    private fun DocumentNode.Switcher.largest(): Pair<Int, Int> = largestWidth.toInt() to largestHeight.toInt()

    private fun reasonOf(content: @Composable () -> Unit): NotSendableReason =
        assertIs<ScreenRead.NotSendable>(value = readSceneOf(content = content)).reason

    private fun DocumentNode.click(): Click? = (this as? DocumentNode.Box)?.click ?: (this as? DocumentNode.Text)?.click

    private fun ScreenScene.document(): ScreenDocument =
        assertIs<ScreenRead.Document>(value = readWithNoReports()).document

    private fun ScreenDocument.onlySwitcher(): DocumentNode.Switcher =
        assertIs<DocumentNode.Switcher>(value = root.children.single())
}
