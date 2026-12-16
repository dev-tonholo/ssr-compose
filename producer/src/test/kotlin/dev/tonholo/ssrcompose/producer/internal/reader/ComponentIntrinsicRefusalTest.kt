package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.semantics
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.hole.HoleLayout
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.readSceneOf
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import kotlin.test.Test
import kotlin.test.assertEquals

private const val COMPONENT_NAME = "Divider"
private const val CARD_NAME = "Card"
private const val SLOT_NAME = "content"
private const val TEXT = "Beside"
private const val TEXT_SIZE_SP = 14

class ComponentIntrinsicRefusalTest {
    @Test
    fun `given an intrinsic width Column holding only a component, when first read, then its intrinsic size stops it`() {
        // Arrange
        val expected = ScreenRead.NotSendable(reason = NotSendableReason.ComponentIntrinsicSize)

        // Act
        val actual = readSceneOf {
            Column(modifier = Modifier.width(intrinsicSize = IntrinsicSize.Max)) {
                HoleLayout(catalogVersion = SESSION_CATALOG, name = COMPONENT_NAME)
            }
        }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given an intrinsic height Row with a component beside a text, when first read, then it is not sendable`() {
        // Arrange
        val expected = ScreenRead.NotSendable(reason = NotSendableReason.ComponentIntrinsicSize)

        // Act
        val actual = readSceneOf {
            Row(modifier = Modifier.height(intrinsicSize = IntrinsicSize.Min)) {
                ScaledBasicText(text = TEXT, style = robotoStyle(sizeSp = TEXT_SIZE_SP))
                HoleLayout(catalogVersion = SESSION_CATALOG, name = COMPONENT_NAME)
            }
        }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a component asked for its intrinsic size in a slot with no space, when read, then it is not sendable`() {
        // Arrange
        val expected = ScreenRead.NotSendable(reason = NotSendableReason.ComponentIntrinsicSize)

        // Act
        val actual = readSceneOf {
            HoleLayout(
                catalogVersion = SESSION_CATALOG,
                name = CARD_NAME,
                slots = mapOf(
                    SLOT_NAME to {
                        Column(modifier = Modifier.width(intrinsicSize = IntrinsicSize.Max)) {
                            HoleLayout(catalogVersion = SESSION_CATALOG, name = COMPONENT_NAME)
                        }
                    },
                ),
            )
        }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given an unplaced semantics Box holding a component asked for its intrinsic width, when read, then it is not sendable`() {
        // Arrange
        val expected = ScreenRead.NotSendable(reason = NotSendableReason.ComponentIntrinsicSize)

        // Act
        val actual = readSceneOf {
            Layout(
                content = {
                    Box(modifier = Modifier.semantics {}) {
                        HoleLayout(catalogVersion = SESSION_CATALOG, name = COMPONENT_NAME)
                    }
                },
            ) { measurables, constraints ->
                val wrapper = measurables.single()
                wrapper.maxIntrinsicWidth(height = constraints.maxHeight)
                wrapper.measure(constraints = constraints)
                layout(width = 0, height = 0) {}
            }
        }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }
}
