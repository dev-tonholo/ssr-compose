package dev.tonholo.ssrcompose.producer.internal.action

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotApplyConflictException
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.reader.ScreenRead
import dev.tonholo.ssrcompose.producer.internal.scene.ScreenScene
import dev.tonholo.ssrcompose.producer.testing.PlacedBy
import dev.tonholo.ssrcompose.producer.testing.readWithNoReports
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.withRenderedScene
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

private const val SIZE_DP = 100
private const val TEXT_SIZE_SP = 16

class RemoteClicksTest {
    @Test
    fun `given an offered click, when run, then the screen reads the new state`() {
        // Arrange
        val taps = mutableIntStateOf(value = 0)
        withRenderedScene(content = { CountingBox(taps = taps.intValue) { taps.intValue++ } }) { scene ->
            val offered = scene.onlyBox().remoteAction()
            val call = assertNotNull(actual = scene.find(action = offered, offered = setOf(offered)))

            // Act
            val run = runInSnapshot(call = call)
            scene.showChanges()

            // Assert
            assertEquals(expected = ActionRun.Ran, actual = run)
            val text = assertIs<DocumentNode.Text>(value = scene.onlyBox().children.single())
            assertEquals(expected = "Tapped 1", actual = text.text)
        }
    }

    @Test
    fun `given a lambda that writes state and throws, when run, then the state and the document stay`() {
        // Arrange
        val taps = mutableIntStateOf(value = 0)
        val failure = IllegalStateException("the server's lambda failed")
        val content = @Composable {
            CountingBox(taps = taps.intValue) {
                taps.intValue++
                throw failure
            }
        }
        withRenderedScene(content = content) { scene ->
            val before = scene.onlyBox()
            val offered = before.remoteAction()
            val call = assertNotNull(actual = scene.find(action = offered, offered = setOf(offered)))

            // Act
            val run = runInSnapshot(call = call)
            Snapshot.sendApplyNotifications()

            // Assert
            assertSame(expected = failure, actual = assertIs<ActionRun.Failed>(value = run).cause)
            assertFalse(actual = scene.hasInvalidations())
            scene.render()
            assertEquals(expected = 0, actual = taps.intValue)
            assertEquals(expected = before, actual = scene.onlyBox())
        }
    }

    @Test
    fun `given a state written elsewhere while a click runs, when it ends, then the run fails and names it`() {
        // Arrange
        val state = mutableIntStateOf(value = 0)

        // Act
        val run = runInSnapshot {
            state.intValue = 1
            Snapshot.global { state.intValue = 2 }
        }

        // Assert
        assertIs<SnapshotApplyConflictException>(value = assertIs<ActionRun.Failed>(value = run).cause)
        assertEquals(expected = 2, actual = state.intValue)
    }

    @Test
    fun `given a lambda that throws a cancellation, when run, then it fails like any other and the state stays`() {
        // Arrange
        val state = mutableIntStateOf(value = 0)
        val cancellation = CancellationException()

        // Act
        val run = runInSnapshot {
            state.intValue = 1
            throw cancellation
        }

        // Assert
        assertEquals(expected = ActionRun.Failed(cause = cancellation), actual = run)
        assertEquals(expected = 0, actual = state.intValue)
    }

    @Test
    fun `given a lambda that changes, when the click is run, then the newest lambda runs`() {
        // Arrange
        val version = mutableIntStateOf(value = 1)
        val ran = mutableListOf<Int>()
        val content = @Composable {
            val current = version.intValue
            Box(
                Modifier.size(SIZE_DP.dp).semantics {
                    onClick {
                        ran += current
                        true
                    }
                },
            )
        }
        withRenderedScene(content = content) { scene ->
            val offered = scene.onlyBox().remoteAction()
            assertNotNull(actual = scene.find(action = offered, offered = setOf(offered)))
            version.intValue = 2
            scene.showChanges()
            val call = assertNotNull(actual = scene.find(action = offered, offered = setOf(offered)))

            // Act
            runInSnapshot(call = call)

            // Assert
            assertEquals(expected = listOf(2), actual = ran)
        }
    }

    @Test
    fun `given an action that was not offered, when looked up, then nothing is found`() {
        // Arrange
        withRenderedScene(content = { Box(Modifier.size(SIZE_DP.dp).clickable {}) }) { scene ->
            val action = scene.onlyBox().remoteAction()

            // Act
            val call = scene.find(action = action, offered = emptySet())

            // Assert
            assertNull(actual = call)
        }
    }

    @Test
    fun `given a click whose node left the screen, when looked up, then nothing is found`() {
        // Arrange
        val shown = mutableStateOf(value = true)
        val content = @Composable {
            PlacedBy(content = { Box(Modifier.size(SIZE_DP.dp).clickable {}) }) { placeable ->
                if (shown.value) placeable.place(x = 0, y = 0)
            }
        }
        withRenderedScene(content = content) { scene ->
            val offered = scene.onlyBox().remoteAction()
            shown.value = false
            scene.showChanges()

            // Act
            val call = scene.find(action = offered, offered = setOf(offered))

            // Assert
            assertNull(actual = call)
        }
    }

    @Test
    fun `given an offered click that became disabled, when looked up, then nothing is found`() {
        // Arrange
        val enabled = mutableStateOf(value = true)
        withRenderedScene(content = { Box(Modifier.size(SIZE_DP.dp).clickable(enabled = enabled.value) {}) }) { scene ->
            val offered = scene.onlyBox().remoteAction()
            enabled.value = false
            scene.showChanges()

            // Act
            val call = scene.find(action = offered, offered = setOf(offered))

            // Assert
            assertNull(actual = call)
        }
    }

    @Test
    fun `given clicks in scroll children, slots and variants, when collected, then every action is there`() {
        // Arrange
        val scrolled = DocumentNode.Scroll(
            id = 2, x = 0f, y = 0f, width = 1f, height = 1f,
            orientation = DocumentNode.Scroll.Orientation.Vertical,
            contentWidth = 1f,
            contentHeight = 1f,
            children = listOf(clickBox(id = 3)),
        )
        val component = DocumentNode.Component(
            id = 4, x = 0f, y = 0f, width = 1f, height = 1f, maxWidth = null, maxHeight = null, name = "Card",
            slots = mapOf("content" to SlotContent(width = 1f, height = 1f, nodes = listOf(clickBox(id = 5)))),
        )
        val switcher = DocumentNode.Switcher(
            id = 6, x = 0f, y = 0f, width = 1f, height = 1f,
            selected = 0,
            largestWidth = 1f,
            largestHeight = 1f,
            variants = listOf(listOf(clickBox(id = 7)), listOf(clickBox(id = 8))),
        )
        val document = ScreenDocument(
            root = clickBox(id = 1).copy(click = null, children = listOf(scrolled, component, switcher)),
        )

        // Act
        val actions = document.remoteActions()

        // Assert
        assertEquals(expected = listOf("3", "5", "7", "8").map { ActionId(value = it) }.toSet(), actual = actions)
    }

    private fun clickBox(id: Int): DocumentNode.Box = DocumentNode.Box(
        id = id, x = 0f, y = 0f, width = 1f, height = 1f,
        click = Click.Remote(action = ActionId(value = "$id")),
    )

    @Composable
    private fun CountingBox(taps: Int, onTap: () -> Unit) {
        Box(Modifier.size(SIZE_DP.dp).clickable(onClick = onTap)) {
            ScaledBasicText(text = "Tapped $taps", style = robotoStyle(sizeSp = TEXT_SIZE_SP))
        }
    }

    private fun ScreenScene.showChanges() {
        Snapshot.sendApplyNotifications()
        render()
    }

    private fun ScreenScene.find(action: ActionId, offered: Set<ActionId>): (() -> Unit)? =
        read { roots -> findRemoteClick(roots = roots, action = action, offered = offered) }

    private fun ScreenScene.onlyBox(): DocumentNode.Box = assertIs<DocumentNode.Box>(
        value = assertIs<ScreenRead.Document>(value = readWithNoReports()).document.root.children.single(),
    )

    private fun DocumentNode.Box.remoteAction(): ActionId = assertIs<Click.Remote>(value = click).action
}
