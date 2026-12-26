package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest

private const val PADDING_DP = 16
private const val TAP_IN_PADDING_DP = 4f

class TextClickPaddingContractTest {
    @Test
    fun `given a clickable padded text, when its text changes, then the ids stay and the update is a patch`() =
        runTest {
            // Arrange
            lateinit var recording: RecordingConnection
            val producer = producer { PaddedBuyButton() }

            withSession(
                producer = producer,
                serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
            ) { session ->
                val before = session.awaitShown()
                val boxBefore = assertIs<DocumentNode.Box>(value = before.document.root.children.single())
                val textBefore = assertIs<DocumentNode.Text>(value = boxBefore.children.single())
                val click = assertIs<Click.Remote>(value = boxBefore.click)
                session.reportHandled(revision = before.revision, shown = true)

                // Act
                session.trigger(action = click.action)
                val after = session.awaitShownAfter(revision = before.revision)
                val sent = recording.sent(revision = after.revision)

                // Assert
                val patch = assertIs<ProducerMessage.ScreenPatch>(value = sent)
                val boxAfter = assertIs<DocumentNode.Box>(value = after.document.root.children.single())
                val textAfter = assertIs<DocumentNode.Text>(value = boxAfter.children.single())
                assertEquals(expected = before.revision, actual = patch.base)
                assertEquals(expected = boxBefore.id, actual = boxAfter.id)
                assertEquals(expected = textBefore.id, actual = textAfter.id)
                assertEquals(expected = labelFor(taps = 1), actual = textAfter.text)
            }
        }

    @Test
    fun `given a clickable padded text, when tapped in its padding, then it runs and is one accessible node`() {
        // Arrange
        val producer = producer { PaddedBuyButton() }
        var mergedClickableNodes = emptyList<List<String>>()
        var afterTapTexts = emptySet<String>()

        // Act
        runProducerScreen(
            producer = producer,
            bindings = ComponentBindings {},
            serverSide = { connection -> RecordingConnection(delegate = connection) },
        ) { screen ->
            val scene = screen.scene
            screen.drawUntil { labelFor(taps = 0) in scene.texts() }
            mergedClickableNodes = scene.mergedClickableTexts()
            scene.tapInPadding()
            screen.drawUntil { labelFor(taps = 1) in scene.texts() }
            afterTapTexts = scene.texts()
        }

        // Assert
        assertEquals(expected = listOf(listOf(labelFor(taps = 0))), actual = mergedClickableNodes)
        assertEquals(expected = setOf(labelFor(taps = 1)), actual = afterTapTexts)
    }
}

private fun labelFor(taps: Int): String = "Buy $taps"

@Composable
private fun PaddedBuyButton() {
    var taps by remember { mutableIntStateOf(value = 0) }
    ScaledBasicText(
        text = labelFor(taps = taps),
        style = TextStyle(fontFamily = LocalConsumer.current.fonts.default),
        modifier = Modifier
            .clickable { taps++ }
            .padding(all = PADDING_DP.dp),
    )
}

private fun RecordingConnection.sent(revision: Long): ProducerMessage =
    sentFrames.map { frame -> CODEC.decodeProducerMessage(frame = frame) }
        .first { message ->
            (message is ProducerMessage.Screen && message.revision == revision) ||
                (message is ProducerMessage.ScreenPatch && message.revision == revision)
        }

private fun ImageComposeScene.tapInPadding() {
    val position = Offset(x = TAP_IN_PADDING_DP, y = TAP_IN_PADDING_DP)
    sendPointerEvent(eventType = PointerEventType.Press, position = position)
    sendPointerEvent(eventType = PointerEventType.Release, position = position)
}

private fun ImageComposeScene.mergedClickableTexts(): List<List<String>> =
    semanticsOwners.flatMap { owner -> owner.rootSemanticsNode.withDescendants().toList() }
        .filter { node -> SemanticsActions.OnClick in node.config }
        .map { node -> node.config.getOrNull(key = SemanticsProperties.Text).orEmpty().map { it.text } }

private fun ImageComposeScene.texts(): Set<String> =
    semanticsOwners.asSequence()
        .flatMap { owner -> owner.unmergedRootSemanticsNode.withDescendants() }
        .flatMap { node -> node.config.getOrNull(key = SemanticsProperties.Text).orEmpty() }
        .map { it.text }
        .toSet()

private fun SemanticsNode.withDescendants(): Sequence<SemanticsNode> =
    sequenceOf(this) + children.asSequence().flatMap { child -> child.withDescendants() }
