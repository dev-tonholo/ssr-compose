package dev.tonholo.ssrcompose.consumer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import dev.tonholo.ssrcompose.consumer.internal.read.ComponentCall
import dev.tonholo.ssrcompose.consumer.testing.FakeSlotHost
import dev.tonholo.ssrcompose.consumer.testing.composeAndRecompose
import dev.tonholo.ssrcompose.consumer.testing.emptyComponentSlots
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.message.ActionId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

private const val GREETING = "Greeting"
private const val TITLE = "title"
private const val CONTENT_SLOT = "content"
private const val FIRST_TEXT = "Pay now"
private const val SECOND_TEXT = "Pay later"
private const val FIRST_RENDER = 1
private const val SECOND_RENDER = 2
private const val FAREWELL = "Farewell"
private const val ON_CLICK = "onClick"
private const val ACTION = "a1"
private const val FIRST_SLOT_SIDE_DP = 10f
private const val SECOND_SLOT_SIDE_DP = 20f

private fun slotsHolding(side: Float) = emptyComponentSlots().apply {
    val content = SlotContent(width = side, height = side, nodes = emptyList())
    update(next = mapOf(CONTENT_SLOT to content), host = FakeSlotHost())
}

private fun scopeOf(call: ComponentCall) = PlacedComponentScope(call = call, slots = emptyComponentSlots())

private fun greeting(text: String, slotNames: Set<String> = emptySet()) = ComponentCall(
    name = GREETING,
    values = mapOf(TITLE to DataValue.Text(value = text)),
    slotNames = slotNames,
)

class PlacedComponentScopeSkippingTest {
    private var renders = 0

    @Composable
    private fun CountRenders(scope: PlacedComponentScope) {
        renders++
        scope.text(name = TITLE)
    }

    @Test
    fun `given an equal placed component in a new scope, when the screen recomposes, then the binding is skipped`() {
        // Arrange
        val tick = mutableIntStateOf(0)

        composeAndRecompose(
            content = {
                tick.intValue
                CountRenders(scope = scopeOf(call = greeting(text = FIRST_TEXT)))
            },
        ) { recompose ->
            // Act
            tick.intValue += 1
            recompose()
        }

        // Assert
        assertEquals(expected = FIRST_RENDER, actual = renders)
    }

    @Test
    fun `given a changed placed component, when the screen recomposes, then the binding runs again`() {
        // Arrange
        val call = mutableStateOf(value = greeting(text = FIRST_TEXT))

        composeAndRecompose(
            content = { CountRenders(scope = scopeOf(call = call.value)) },
        ) { recompose ->
            // Act
            call.value = greeting(text = SECOND_TEXT)
            recompose()
        }

        // Assert
        assertEquals(expected = SECOND_RENDER, actual = renders)
    }

    @Test
    fun `given a changed slotNames set, when the screen recomposes, then the binding runs again`() {
        // Arrange
        val call = mutableStateOf(value = greeting(text = FIRST_TEXT))

        composeAndRecompose(
            content = { CountRenders(scope = scopeOf(call = call.value)) },
        ) { recompose ->
            // Act
            call.value = greeting(text = FIRST_TEXT, slotNames = setOf(CONTENT_SLOT))
            recompose()
        }

        // Assert
        assertEquals(expected = SECOND_RENDER, actual = renders)
    }

    @Test
    fun `given calls that differ only in name, when scopes are compared, then they differ`() {
        // Arrange
        val call = greeting(text = FIRST_TEXT)

        // Act
        val first = scopeOf(call = call)
        val second = scopeOf(call = call.copy(name = FAREWELL))

        // Assert
        assertNotEquals<PlacedComponentScope>(illegal = first, actual = second)
    }

    @Test
    fun `given calls that differ only in callbacks, when scopes are compared, then they differ`() {
        // Arrange
        val call = greeting(text = FIRST_TEXT)

        // Act
        val first = scopeOf(call = call)
        val second = scopeOf(call = call.copy(callbacks = mapOf(ON_CLICK to ActionId(value = ACTION))))

        // Assert
        assertNotEquals<PlacedComponentScope>(illegal = first, actual = second)
    }

    @Test
    fun `given equal calls with different slot contents, when scopes are compared, then they are equal`() {
        // Arrange
        val call = greeting(text = FIRST_TEXT, slotNames = setOf(CONTENT_SLOT))
        val firstSlots = slotsHolding(side = FIRST_SLOT_SIDE_DP)
        val secondSlots = slotsHolding(side = SECOND_SLOT_SIDE_DP)

        // Act
        val firstScope = PlacedComponentScope(call = call, slots = firstSlots)
        val secondScope = PlacedComponentScope(call = call, slots = secondSlots)

        // Assert
        assertEquals(expected = firstScope, actual = secondScope)
        assertEquals(expected = firstScope.hashCode(), actual = secondScope.hashCode())
    }
}
