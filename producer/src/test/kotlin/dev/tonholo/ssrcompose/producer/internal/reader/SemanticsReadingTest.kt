package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.NodeRole
import dev.tonholo.ssrcompose.core.document.NodeSemantics
import dev.tonholo.ssrcompose.core.document.NodeToggleState
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.testing.documentOf
import dev.tonholo.ssrcompose.producer.testing.firstText
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private const val TEXT = "text"
private const val TEXT_SIZE_SP = 16
private const val BOX_DP = 10
private const val DESCRIPTION = "description"

class SemanticsReadingTest {
    @Test
    fun `given a box with the switch role, when read, then it is sent as a switch`() {
        // Arrange
        val modifier = Modifier.size(BOX_DP.dp).semantics { role = Role.Switch }

        // Act
        val actual = documentOf { Box(modifier = modifier) }.root.children.single()

        // Assert
        assertEquals(
            expected = NodeSemantics(role = NodeRole.Switch),
            actual = assertIs<DocumentNode.Box>(value = actual).semantics,
        )
    }

    @Test
    fun `given a text with the button role, when read, then it is sent as a button`() {
        // Arrange
        val modifier = Modifier.semantics { role = Role.Button }

        // Act
        val actual = documentOf {
            ScaledBasicText(text = TEXT, modifier = modifier, style = robotoStyle(sizeSp = TEXT_SIZE_SP))
        }.root.firstText()

        // Assert
        assertEquals(expected = NodeSemantics(role = NodeRole.Button), actual = actual.semantics)
    }

    @Test
    fun `given a box with a description, when read, then it is sent with the description`() {
        // Arrange
        val modifier = Modifier.size(BOX_DP.dp).semantics { contentDescription = DESCRIPTION }

        // Act
        val actual = documentOf { Box(modifier = modifier) }.root.children.single()

        // Assert
        assertEquals(
            expected = NodeSemantics(description = DESCRIPTION),
            actual = assertIs<DocumentNode.Box>(value = actual).semantics,
        )
    }

    @Test
    fun `given a text with a description, when read, then it is sent with the description`() {
        // Arrange
        val modifier = Modifier.semantics { contentDescription = DESCRIPTION }

        // Act
        val actual = documentOf {
            ScaledBasicText(text = TEXT, modifier = modifier, style = robotoStyle(sizeSp = TEXT_SIZE_SP))
        }.root.firstText()

        // Assert
        assertEquals(expected = NodeSemantics(description = DESCRIPTION), actual = actual.semantics)
    }

    @Test
    fun `given a text marked as a heading, when read, then it is sent as a heading`() {
        // Arrange
        val modifier = Modifier.semantics { heading() }

        // Act
        val actual = documentOf {
            ScaledBasicText(text = TEXT, modifier = modifier, style = robotoStyle(sizeSp = TEXT_SIZE_SP))
        }.root.firstText()

        // Assert
        assertEquals(expected = NodeSemantics(heading = true), actual = actual.semantics)
    }

    @Test
    fun `given a selected box, when read, then it is sent as selected`() {
        // Arrange
        val modifier = Modifier.size(BOX_DP.dp).semantics { selected = true }

        // Act
        val actual = documentOf { Box(modifier = modifier) }.root.children.single()

        // Assert
        assertEquals(
            expected = NodeSemantics(selected = true),
            actual = assertIs<DocumentNode.Box>(value = actual).semantics,
        )
    }

    @Test
    fun `given a box toggled on, when read, then it is sent with that toggle state`() {
        // Arrange
        val modifier = Modifier.size(BOX_DP.dp).semantics { toggleableState = ToggleableState.On }

        // Act
        val actual = documentOf { Box(modifier = modifier) }.root.children.single()

        // Assert
        assertEquals(
            expected = NodeSemantics(toggleState = NodeToggleState.On),
            actual = assertIs<DocumentNode.Box>(value = actual).semantics,
        )
    }
}
