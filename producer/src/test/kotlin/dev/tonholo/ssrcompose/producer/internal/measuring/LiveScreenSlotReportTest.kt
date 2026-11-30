package dev.tonholo.ssrcompose.producer.internal.measuring

import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHole
import dev.tonholo.ssrcompose.producer.internal.hole.HoleLayout
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.test.runTest

private const val SECTION = "Section"
private const val CARD = "Card"
private const val CONTENT_SLOT = "content"
private const val SLOT_THE_COMPONENT_DOES_NOT_GIVE = "footer"
private const val WIDTH_DP = 120f
private const val HEIGHT_DP = 40f
private const val SLOT_SIDE_DP = 100f
private val CATALOG = CatalogVersion(value = "1.0.0")
private val SLOT_SPACE = SlotSpace(maxWidth = SLOT_SIDE_DP, maxHeight = SLOT_SIDE_DP)

class LiveScreenSlotReportTest {
    @Test
    fun `given a given slot a report leaves out, when applied, then nothing in that slot holds the screen pending`() =
        runTest {
            // Arrange
            val screen = testLiveScreen {
                ConsumerComponent(
                    catalogVersion = CATALOG,
                    name = SECTION,
                    slots = mapOf(CONTENT_SLOT to { ConsumerComponent(catalogVersion = CATALOG, name = CARD) }),
                )
            }

            screen.frames().test {
                val first = awaitItem()

                // Act
                screen.measured(
                    revision = first.sent().revision,
                    components = listOf(first.reportOf(name = SECTION, width = WIDTH_DP, height = HEIGHT_DP)),
                )
                val second = awaitItem()

                // Assert
                assertFalse(actual = second.sent().pending)
                assertEquals(
                    expected = SlotContent(width = 0f, height = 0f, space = null, nodes = emptyList()),
                    actual = second.component(name = SECTION).slots.getValue(key = CONTENT_SLOT),
                )
            }
        }

    @Test
    fun `given a report naming a slot the component does not give, when applied, then no space is kept for it`() =
        runTest {
            // Arrange
            val hole = ComponentHole()
            val screen = testLiveScreen {
                HoleLayout(
                    catalogVersion = CATALOG,
                    name = SECTION,
                    slots = mapOf(CONTENT_SLOT to {}),
                    hole = hole,
                )
            }

            screen.frames().test {
                val first = awaitItem()

                // Act
                screen.measured(
                    revision = first.sent().revision,
                    components = listOf(
                        first.reportOf(
                            name = SECTION,
                            width = WIDTH_DP,
                            height = HEIGHT_DP,
                            slots = mapOf(CONTENT_SLOT to SLOT_SPACE, SLOT_THE_COMPONENT_DOES_NOT_GIVE to SLOT_SPACE),
                        ),
                    ),
                )
                awaitItem()

                // Assert
                assertEquals(expected = setOf(CONTENT_SLOT), actual = hole.measurement?.slots?.keys)
            }
        }
}
