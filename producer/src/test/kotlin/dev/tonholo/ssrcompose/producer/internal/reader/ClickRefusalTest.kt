package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.producer.testing.readSceneOf
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SIZE_DP = 20
private val SEVERAL_CLICKS = ScreenRead.NotSendable(reason = NotSendableReason.SeveralClicks)

class ClickRefusalTest {
    @Test
    fun `given a card that adds its own click to the one it was given, when read, then it is not sendable`() {
        // Arrange
        val given = Modifier.clickable {}

        // Act
        val actual = readSceneOf { ClickableCard(modifier = given) }

        // Assert
        assertEquals(expected = SEVERAL_CLICKS, actual = actual)
    }

    @Test
    fun `given a disabled click next to an enabled one, when read, then it is not sendable`() {
        // Arrange
        val given = Modifier.clickable(enabled = false) {}

        // Act
        val actual = readSceneOf { ClickableCard(modifier = given) }

        // Assert
        assertEquals(expected = SEVERAL_CLICKS, actual = actual)
    }

    @Test
    fun `given each other kind of click next to a clickable, when read, then none is sendable`() {
        // Arrange
        val others = listOf(
            Modifier.combinedClickable {},
            Modifier.selectable(selected = true) {},
            Modifier.toggleable(value = true) {},
            Modifier.triStateToggleable(state = ToggleableState.On) {},
        )

        // Act
        val actual = others.map { other -> readSceneOf { ClickableCard(modifier = other) } }

        // Assert
        assertEquals(expected = others.map { SEVERAL_CLICKS }, actual = actual)
    }
}

@Composable
private fun ClickableCard(modifier: Modifier) {
    Box(modifier.clickable {}.size(SIZE_DP.dp))
}
