package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHole
import dev.tonholo.ssrcompose.producer.internal.hole.HoleLayout
import dev.tonholo.ssrcompose.producer.internal.hole.HoleMeasurement
import dev.tonholo.ssrcompose.producer.testing.OTHER_CATALOG
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.readSceneOf
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import kotlin.test.Test
import kotlin.test.assertEquals

private const val CARD_NAME = "Card"
private const val BADGE_NAME = "Badge"
private const val CONTENT_SLOT = "content"
private const val SIDE_PX = 200
private const val RAW_TEXT = "Raw"
private const val RAW_TEXT_SIZE_SP = 14

class ComponentCatalogGuardTest {
    @Test
    fun `given another catalog's component in a spaced slot inside a Box, when read, then it is OtherCatalog`() {
        // Arrange
        val cardHole = ComponentHole().apply {
            measurement = HoleMeasurement(
                size = IntSize(width = SIDE_PX, height = SIDE_PX),
                slots = mapOf(CONTENT_SLOT to Constraints(maxWidth = SIDE_PX, maxHeight = SIDE_PX)),
            )
        }

        // Act
        val read = readSceneOf { ForeignBadgeInCard(cardHole = cardHole) }

        // Assert
        assertEquals(
            expected = ScreenRead.OtherCatalog(component = BADGE_NAME, bridge = OTHER_CATALOG),
            actual = read,
        )
    }

    @Test
    fun `given another catalog's component in a slot with no space, when read, then it is OtherCatalog`() {
        // Arrange
        val cardHole = ComponentHole()

        // Act
        val read = readSceneOf { ForeignBadgeInCard(cardHole = cardHole) }

        // Assert
        assertEquals(
            expected = ScreenRead.OtherCatalog(component = BADGE_NAME, bridge = OTHER_CATALOG),
            actual = read,
        )
    }

    @Test
    fun `given another catalog's component after an unsendable text, when read, then it is OtherCatalog`() {
        // Arrange
        val expected = ScreenRead.OtherCatalog(component = BADGE_NAME, bridge = OTHER_CATALOG)

        // Act
        val actual = readSceneOf {
            Column {
                BasicText(text = RAW_TEXT, style = robotoStyle(sizeSp = RAW_TEXT_SIZE_SP))
                HoleLayout(catalogVersion = OTHER_CATALOG, name = BADGE_NAME)
            }
        }

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Composable
    private fun ForeignBadgeInCard(cardHole: ComponentHole) {
        Box {
            HoleLayout(
                catalogVersion = SESSION_CATALOG,
                name = CARD_NAME,
                slots = mapOf(
                    CONTENT_SLOT to { HoleLayout(catalogVersion = OTHER_CATALOG, name = BADGE_NAME) },
                ),
                hole = cardHole,
            )
        }
    }
}
