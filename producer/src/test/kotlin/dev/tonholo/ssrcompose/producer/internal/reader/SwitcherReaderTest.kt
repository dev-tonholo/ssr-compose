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
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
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
    fun `given an app component in the hidden variant, when read, then the screen is not sendable`() {
        // Arrange
        val hidden = 1

        // Act
        val reason = reasonOf {
            LocalSwitcher(variants = 2) { variant ->
                if (variant == hidden) Box { ConsumerComponent(catalogVersion = SESSION_CATALOG, name = NAME) }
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
        )

        // Act
        val failures = calls.map { call -> runCatching { readSceneOf(content = call) }.exceptionOrNull() }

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
    fun `given the last variant selected, when the screen drops it, then the new last one is selected`() {
        // Arrange
        val count = mutableIntStateOf(value = 3)
        openTestScene(spec = SceneSpec()) { LocalSwitcher(variants = count.intValue) { Block() } }.use { scene ->
            scene.render()
            val switcher = scene.read { roots -> roots.single().children.single().config[SwitcherKey] }
            Snapshot.withMutableSnapshot { switcher.select(2) }
            scene.render()

            // Act
            Snapshot.withMutableSnapshot { count.intValue = 2 }
            scene.render()

            // Assert
            assertEquals(expected = 1, actual = scene.document().onlySwitcher().selected)
        }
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

    private fun ScreenScene.document(): ScreenDocument =
        assertIs<ScreenRead.Document>(value = readWithNoReports()).document

    private fun ScreenDocument.onlySwitcher(): DocumentNode.Switcher =
        assertIs<DocumentNode.Switcher>(value = root.children.single())
}
