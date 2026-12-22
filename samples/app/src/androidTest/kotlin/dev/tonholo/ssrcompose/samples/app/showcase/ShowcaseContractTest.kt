@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.app.showcase

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.SsrScreen
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

private const val SCREEN_TIMEOUT_MILLIS = 10_000L
private const val SHOWCASE = "showcase"
private const val APP_VERSION = "1.0"
private const val APP_VARIANT = "debug"
private const val ORDER_CARD = "OrderCard"
private const val CONTENT_SLOT = "content"
private const val PREPARING = "Preparing"
private const val PICKED_UP = "Picked up"
private const val CARD_TITLE = "Your order"
private const val EXPANDED = "Expanded"

class ShowcaseContractTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun given_recorded_delivery__when_open_card_and_server_ticks__then_lines_stay_and_status_updates() =
        runTest {
            // Arrange
            val connection = FakeReplayConnection(frames = recordedDeliveryFrames())
            val first = connection.recorded.first()
            val cardOpened = connection.recorded.first { it.orderCardTexts().isNotEmpty() }
            val last = connection.recorded.last()
            var problem: ScreenProblem? = null
            fun awaitOrProblem(condition: () -> Boolean) {
                compose.waitUntil(timeoutMillis = SCREEN_TIMEOUT_MILLIS) { problem != null || condition() }
                assertNull(actual = problem)
            }
            compose.setContent {
                ShowcaseScreen {
                    SsrScreen(
                        screen = first.screen,
                        bindings = ShowcaseBindings,
                        catalogVersion = CatalogVersion(value = SHOWCASE),
                        connection = { connection },
                        app = AppIdentity(version = APP_VERSION, variant = APP_VARIANT, flavor = SHOWCASE),
                        modifier = Modifier.fillMaxSize(),
                        unavailable = { reported, _ ->
                            BasicText(text = reported.toString())
                            SideEffect { problem = reported }
                        },
                    )
                }
            }
            awaitOrProblem { compose.shows(CARD_TITLE) }
            compose.onNodeWithText(CARD_TITLE).performClick()
            val orderLine = cardOpened.orderCardTexts().first()
            awaitOrProblem { compose.shows(orderLine) }
            compose.stageNode(label = PREPARING).assertIsSelected()
            compose.stageNode(label = PICKED_UP).assertIsNotSelected()
            val statusTexts = last.serverTexts() - cardOpened.serverTexts().toSet()

            // Act
            connection.releaseTicks()
            awaitOrProblem { statusTexts.all { compose.shows(it) } }

            // Assert
            compose.stageNode(label = PICKED_UP).assertIsSelected()
            compose.stageNode(label = PREPARING).assertIsNotSelected()
            last.orderCardTexts().forEach { line ->
                assertTrue(actual = compose.shows(line), message = "$line is gone")
            }
            val expanded = SemanticsMatcher.expectValue(
                key = SemanticsProperties.StateDescription,
                expectedValue = EXPANDED,
            )
            compose.onNodeWithText(CARD_TITLE).assert(expanded)
        }
}

private fun ComposeContentTestRule.shows(text: String): Boolean =
    onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

private fun ComposeContentTestRule.stageNode(label: String) = onNode(
    matcher = hasText(text = label) and SemanticsMatcher.keyIsDefined(key = SemanticsProperties.Selected),
)

private fun ProducerMessage.Screen.orderCardTexts(): List<String> =
    components().single { it.name == ORDER_CARD }.slots.getValue(key = CONTENT_SLOT).nodes.flatMap { it.texts() }

private fun ProducerMessage.Screen.serverTexts(): List<String> = content.root.texts()

private fun ProducerMessage.Screen.components(): List<DocumentNode.Component> =
    content.root.walk().filterIsInstance<DocumentNode.Component>().toList()

private fun DocumentNode.texts(): List<String> = walk().filterIsInstance<DocumentNode.Text>().map { it.text }.toList()

private fun DocumentNode.walk(): Sequence<DocumentNode> = sequenceOf(this) + when (this) {
    is DocumentNode.Box -> children.asSequence().flatMap { it.walk() }
    is DocumentNode.Scroll -> children.asSequence().flatMap { it.walk() }
    is DocumentNode.Switcher -> variants.asSequence().flatten().flatMap { it.walk() }
    is DocumentNode.Component -> slots.values.asSequence().flatMap { it.nodes }.flatMap { it.walk() }
    is DocumentNode.Text -> emptySequence()
}
