package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.NodeRole
import dev.tonholo.ssrcompose.core.document.NodeSemantics
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.testing.documentOf
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

private const val TEXT = "Buy"
private const val TWO_LINE_TEXT = "First line\nSecond line"
private const val TEXT_SIZE_SP = 16
private const val OUTER_PADDING_DP = 8
private const val INNER_PADDING_DP = 16
private const val FIXED_WIDTH_DP = 120
private const val CLICK_LABEL = "Buy now"
private const val DESCRIPTION = "Buy item"

class TextClickPaddingTest {
    @Test
    fun `given clickable before padding on a text, when read, then it wraps the text like a box`() {
        // Arrange
        val reference = assertIs<DocumentNode.Box>(
            value = documentOf {
                Box(
                    modifier = Modifier
                        .clickable(onClickLabel = CLICK_LABEL, role = Role.Button) {}
                        .padding(all = INNER_PADDING_DP.dp),
                ) {
                    ScaledBasicText(text = TEXT, style = robotoStyle(sizeSp = TEXT_SIZE_SP))
                }
            }.root.children.single(),
        )
        val referenceText = assertIs<DocumentNode.Text>(value = reference.children.single())

        // Act
        val actual = assertIs<DocumentNode.Box>(
            value = documentOf {
                ScaledBasicText(
                    text = TEXT,
                    style = robotoStyle(sizeSp = TEXT_SIZE_SP),
                    modifier = Modifier
                        .clickable(onClickLabel = CLICK_LABEL, role = Role.Button) {}
                        .padding(all = INNER_PADDING_DP.dp),
                )
            }.root.children.single(),
        )

        // Assert
        val actualText = assertIs<DocumentNode.Text>(value = actual.children.single())
        val click = assertIs<Click.Remote>(value = actual.click)
        assertEquals(expected = actionIdOf(nodeId = actual.id), actual = click.action)
        assertEquals(expected = CLICK_LABEL, actual = click.label)
        assertEquals(expected = NodeRole.Button, actual = click.role)
        assertEquals(expected = NodeSemantics(role = NodeRole.Button), actual = reference.semantics)
        assertEquals(expected = reference.semantics, actual = actual.semantics)
        assertEquals(expected = reference.x, actual = actual.x)
        assertEquals(expected = reference.y, actual = actual.y)
        assertEquals(expected = reference.width, actual = actual.width)
        assertEquals(expected = reference.height, actual = actual.height)
        assertEquals(expected = -actual.id, actual = actualText.id)
        assertEquals(expected = referenceText.x, actual = actualText.x)
        assertEquals(expected = referenceText.y, actual = actualText.y)
        assertEquals(expected = referenceText.width, actual = actualText.width)
        assertEquals(expected = referenceText.height, actual = actualText.height)
        assertNull(actual = actualText.click)
        assertNull(actual = actualText.semantics)
    }

    @Test
    fun `given semantics before padding on a text, when read, then it is one text in its place with the semantics`() {
        // Arrange
        val expectedSemantics = NodeSemantics(
            description = DESCRIPTION,
            heading = true,
            role = NodeRole.Button,
        )

        // Act
        val text = assertIs<DocumentNode.Text>(
            value = documentOf {
                ScaledBasicText(
                    text = TEXT,
                    style = robotoStyle(sizeSp = TEXT_SIZE_SP),
                    modifier = Modifier
                        .semantics {
                            contentDescription = DESCRIPTION
                            heading()
                            role = Role.Button
                        }
                        .padding(all = INNER_PADDING_DP.dp),
                )
            }.root.children.single(),
        )

        // Assert
        assertEquals(expected = expectedSemantics, actual = text.semantics)
        assertEquals(expected = INNER_PADDING_DP.toFloat(), actual = text.x)
        assertEquals(expected = INNER_PADDING_DP.toFloat(), actual = text.y)
        assertNull(actual = text.click)
    }

    @Test
    fun `given padding before and after clickable, when read, then outer stays outside and inner inside`() {
        // Arrange
        val expectedOuter = OUTER_PADDING_DP.toFloat()
        val expectedInner = INNER_PADDING_DP.toFloat()

        // Act
        val box = assertIs<DocumentNode.Box>(
            value = documentOf {
                ScaledBasicText(
                    text = TEXT,
                    style = robotoStyle(sizeSp = TEXT_SIZE_SP),
                    modifier = Modifier
                        .padding(all = OUTER_PADDING_DP.dp)
                        .clickable {}
                        .padding(all = INNER_PADDING_DP.dp),
                )
            }.root.children.single(),
        )

        // Assert
        val text = assertIs<DocumentNode.Text>(value = box.children.single())
        assertEquals(expected = expectedOuter, actual = box.x)
        assertEquals(expected = expectedOuter, actual = box.y)
        assertEquals(expected = expectedInner, actual = text.x)
        assertEquals(expected = expectedInner, actual = text.y)
        assertIs<Click.Remote>(value = box.click)
        assertNull(actual = text.click)
    }

    @Test
    fun `given an offset after clickable, when read, then the tap area stays and the text moves`() {
        // Arrange
        val offset = INNER_PADDING_DP.toFloat()

        // Act
        val box = assertIs<DocumentNode.Box>(
            value = documentOf {
                ScaledBasicText(
                    text = TEXT,
                    style = robotoStyle(sizeSp = TEXT_SIZE_SP),
                    modifier = Modifier.clickable {}.offset(x = INNER_PADDING_DP.dp, y = INNER_PADDING_DP.dp),
                )
            }.root.children.single(),
        )

        // Assert
        val text = assertIs<DocumentNode.Text>(value = box.children.single())
        assertEquals(expected = 0f to 0f, actual = box.x to box.y)
        assertEquals(expected = offset to offset, actual = text.x to text.y)
        assertEquals(expected = box.width to box.height, actual = text.width to text.height)
    }

    @Test
    fun `given padding before clickable on a text, when read, then it is sent as one text node`() {
        // Arrange
        val expected = INNER_PADDING_DP.toFloat()

        // Act
        val text = assertIs<DocumentNode.Text>(
            value = documentOf {
                ScaledBasicText(
                    text = TEXT,
                    style = robotoStyle(sizeSp = TEXT_SIZE_SP),
                    modifier = Modifier.padding(all = INNER_PADDING_DP.dp).clickable {},
                )
            }.root.children.single(),
        )

        // Assert
        assertEquals(expected = expected, actual = text.x)
        assertEquals(expected = expected, actual = text.y)
        assertIs<Click.Remote>(value = text.click)
    }

    @Test
    fun `given clickable with no padding on a text, when read, then it is sent as one text node`() {
        // Arrange
        val expected = 0f

        // Act
        val text = assertIs<DocumentNode.Text>(
            value = documentOf {
                ScaledBasicText(
                    text = TEXT,
                    style = robotoStyle(sizeSp = TEXT_SIZE_SP),
                    modifier = Modifier.clickable {},
                )
            }.root.children.single(),
        )

        // Assert
        assertEquals(expected = expected, actual = text.x)
        assertEquals(expected = expected, actual = text.y)
        assertIs<Click.Remote>(value = text.click)
    }

    @Test
    fun `given a two-line text with clickable before padding, when read, then inner text keeps its width`() {
        // Arrange
        val referenceText = assertIs<DocumentNode.Text>(
            value = documentOf {
                ScaledBasicText(
                    text = TWO_LINE_TEXT,
                    style = robotoStyle(sizeSp = TEXT_SIZE_SP),
                    modifier = Modifier
                        .width(width = FIXED_WIDTH_DP.dp)
                        .padding(all = INNER_PADDING_DP.dp),
                )
            }.root.children.single(),
        )

        // Act
        val actual = assertIs<DocumentNode.Box>(
            value = documentOf {
                ScaledBasicText(
                    text = TWO_LINE_TEXT,
                    style = robotoStyle(sizeSp = TEXT_SIZE_SP),
                    modifier = Modifier
                        .width(width = FIXED_WIDTH_DP.dp)
                        .clickable {}
                        .padding(all = INNER_PADDING_DP.dp),
                )
            }.root.children.single(),
        )

        // Assert
        val actualText = assertIs<DocumentNode.Text>(value = actual.children.single())
        assertEquals(expected = referenceText.width, actual = actualText.width)
        assertEquals(expected = referenceText.height, actual = actualText.height)
        assertEquals(expected = INNER_PADDING_DP.toFloat(), actual = actualText.x)
        assertEquals(expected = INNER_PADDING_DP.toFloat(), actual = actualText.y)
    }
}
