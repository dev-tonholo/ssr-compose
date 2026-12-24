package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.NodeRole
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.documentOf
import dev.tonholo.ssrcompose.producer.testing.openTestScene
import dev.tonholo.ssrcompose.producer.testing.readWithNoReports
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

private const val SIZE_DP = 20
private const val GROWN_SIZE_DP = 30
private const val TEXT_SIZE_SP = 16
private const val LABEL = "Add one"
private const val TEXT = "Tap me"

class ClickReadingTest {
    @Test
    fun `given a clickable box with a label and a role, when read, then it has a remote click with both`() {
        // Arrange
        val expected = Click.Remote(action = ActionId(""), label = LABEL, role = NodeRole.Button)

        // Act
        val box = assertIs<DocumentNode.Box>(
            value = documentOf {
                Box(Modifier.size(SIZE_DP.dp).clickable(onClickLabel = LABEL, role = Role.Button) {})
            }.root.children.single(),
        )

        // Assert
        val click = assertIs<Click.Remote>(value = box.click)
        assertEquals(expected = expected, actual = click.copy(action = ActionId("")))
    }

    @Test
    fun `given a clickable text, when read, then the text has a remote click`() {
        // Arrange
        val content = TEXT

        // Act
        val text = assertIs<DocumentNode.Text>(
            value = documentOf {
                ScaledBasicText(
                    text = content,
                    modifier = Modifier.clickable {},
                    style = robotoStyle(sizeSp = TEXT_SIZE_SP),
                )
            }.root.children.single(),
        )

        // Assert
        assertIs<Click.Remote>(value = text.click)
    }

    @Test
    fun `given a disabled clickable box, when read, then it has no click`() {
        // Arrange
        val enabled = false

        // Act
        val box = assertIs<DocumentNode.Box>(
            value = documentOf {
                Box(Modifier.size(SIZE_DP.dp).clickable(enabled = enabled) {})
            }.root.children.single(),
        )

        // Assert
        assertNull(actual = box.click)
    }

    @Test
    fun `given two clickable boxes, when read, then their action ids differ`() {
        // Arrange
        val count = 2

        // Act
        val boxes = documentOf {
            Column {
                repeat(times = count) { Box(Modifier.size(SIZE_DP.dp).clickable {}) }
            }
        }.root.children

        // Assert
        val [first, second] = boxes.map { node -> assertIs<DocumentNode.Box>(value = node).remoteAction() }
        assertNotEquals(illegal = first, actual = second)
    }

    @Test
    fun `given a clickable box, when state changes and it is read again, then its action id stays`() {
        // Arrange
        val side = mutableIntStateOf(value = SIZE_DP)
        openTestScene(spec = SceneSpec(), content = { Box(Modifier.size(side.intValue.dp).clickable {}) })
            .use { scene ->
                scene.render()
                val before = scene.readWithNoReports().onlyBox()

                // Act
                side.intValue = GROWN_SIZE_DP
                Snapshot.sendApplyNotifications()
                scene.render()
                val after = scene.readWithNoReports().onlyBox()

                // Assert
                assertNotEquals(illegal = before.width, actual = after.width)
                assertEquals(expected = before.remoteAction(), actual = after.remoteAction())
            }
    }

    @Test
    fun `given a box that clicks and scrolls, when read, then it is still sent as a scroll`() {
        // Arrange
        val side = SIZE_DP.dp

        // Act
        val node = documentOf {
            Box(Modifier.size(side).clickable {}.verticalScroll(rememberScrollState()))
        }.root.children.single()

        // Assert
        assertIs<DocumentNode.Scroll>(value = node)
    }

    private fun ScreenRead.onlyBox(): DocumentNode.Box = assertIs<DocumentNode.Box>(
        value = assertIs<ScreenRead.Document>(value = this).document.root.children.single(),
    )

    private fun DocumentNode.Box.remoteAction(): ActionId = assertIs<Click.Remote>(value = click).action
}
