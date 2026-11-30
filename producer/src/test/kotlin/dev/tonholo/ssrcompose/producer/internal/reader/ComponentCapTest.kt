package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.producer.internal.hole.HoleLayout
import dev.tonholo.ssrcompose.producer.testing.OTHER_CATALOG
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.readSceneOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private const val COMPONENT_LIMIT = 10_000
private const val SLOT_LIMIT = 10_000
private const val SLOTS_PER_CARD = 2
private const val COMPONENT_NAME = "Badge"
private const val SLOT_NAME = "content"

class ComponentCapTest {
    @Test
    fun `given one component over the limit, when read, then it is not sendable as too many components`() {
        // Arrange
        val count = COMPONENT_LIMIT + 1

        // Act
        val read = readSceneOf { Badges(count = count) }

        // Assert
        assertEquals(
            expected = ScreenRead.NotSendable(reason = NotSendableReason.TooManyComponents),
            actual = read,
        )
    }

    @Test
    fun `given one given slot over the limit, when read, then it is not sendable as too many components`() {
        // Arrange
        val count = SLOT_LIMIT + 1

        // Act
        val read = readSceneOf { CardsWithSlots(slotCount = count) }

        // Assert
        assertEquals(
            expected = ScreenRead.NotSendable(reason = NotSendableReason.TooManyComponents),
            actual = read,
        )
    }

    @Test
    fun `given components and slots at both limits, when read, then the screen is sendable`() {
        // Arrange
        val count = COMPONENT_LIMIT

        // Act
        val read = readSceneOf { BadgesWithOneSlot(count = count) }

        // Assert
        assertIs<ScreenRead.Document>(value = read)
    }

    @Test
    fun `given components over the limit only with those in a slot with no space, when read, then it is refused`() {
        // Arrange
        val expected = ScreenRead.NotSendable(reason = NotSendableReason.TooManyComponents)

        // Act
        val actual = readSceneOf { CardHolding { Badges(count = COMPONENT_LIMIT) } }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given slots over the limit only with those in a slot with no space, when read, then it is refused`() {
        // Arrange
        val expected = ScreenRead.NotSendable(reason = NotSendableReason.TooManyComponents)

        // Act
        val actual = readSceneOf { CardHolding { CardsWithSlots(slotCount = SLOT_LIMIT) } }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given another catalog's component on a screen over the limit, when read, then it is OtherCatalog`() {
        // Arrange
        val expected = ScreenRead.OtherCatalog(component = COMPONENT_NAME, bridge = OTHER_CATALOG)

        // Act
        val actual = readSceneOf {
            Badges(count = COMPONENT_LIMIT)
            HoleLayout(catalogVersion = OTHER_CATALOG, name = COMPONENT_NAME)
        }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Composable
    private fun CardHolding(content: @Composable () -> Unit) {
        HoleLayout(catalogVersion = SESSION_CATALOG, name = COMPONENT_NAME, slots = mapOf(SLOT_NAME to content))
    }

    @Composable
    private fun BadgesWithOneSlot(count: Int) {
        repeat(times = count) {
            HoleLayout(catalogVersion = SESSION_CATALOG, name = COMPONENT_NAME, slots = mapOf(SLOT_NAME to {}))
        }
    }

    @Composable
    private fun Badges(count: Int) {
        repeat(times = count) {
            HoleLayout(catalogVersion = SESSION_CATALOG, name = COMPONENT_NAME)
        }
    }

    @Composable
    private fun CardsWithSlots(slotCount: Int) {
        val slotNames = List(size = slotCount) { index -> "slot$index" }
        slotNames.chunked(size = SLOTS_PER_CARD).forEach { names ->
            HoleLayout(
                catalogVersion = SESSION_CATALOG,
                name = COMPONENT_NAME,
                slots = names.associateWith { {} },
            )
        }
    }
}
