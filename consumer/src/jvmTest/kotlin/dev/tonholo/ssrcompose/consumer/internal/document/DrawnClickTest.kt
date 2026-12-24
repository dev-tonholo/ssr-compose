package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.semanticsNodes
import dev.tonholo.ssrcompose.consumer.testing.textBox
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.NodeRole
import dev.tonholo.ssrcompose.core.document.NodeSemantics
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ActionId
import kotlin.test.Test
import kotlin.test.assertEquals

private const val BOX_ID = 3
private const val NODE_WIDTH = 120f
private const val NODE_HEIGHT = 50f
private const val CLICK_LABEL = "Add one"
private val FIRST_ACTION = ActionId(value = "a1")
private val SECOND_ACTION = ActionId(value = "a2")
private val NODE_CENTER = Offset(x = NODE_WIDTH / 2, y = NODE_HEIGHT / 2)

private fun box(click: Click?) = DocumentNode.Box(
    id = BOX_ID,
    x = 0f,
    y = 0f,
    width = NODE_WIDTH,
    height = NODE_HEIGHT,
    click = click,
)

private fun ImageComposeScene.draw(document: () -> ScreenDocument, onRemoteClick: (ActionId) -> Unit = {}) {
    setContent {
        CompositionLocalProvider(LocalRemoteClick provides onRemoteClick) {
            DrawnDocument(document = document(), fonts = rememberBundledFonts()) {}
        }
    }
    render().close()
}

private fun ImageComposeScene.tap(position: Offset) {
    sendPointerEvent(eventType = PointerEventType.Press, position = position)
    sendPointerEvent(eventType = PointerEventType.Release, position = position)
}

private fun actionsReportedByATapOn(node: DocumentNode): List<ActionId> {
    val reported = mutableListOf<ActionId>()
    withDesktopScene { scene ->
        scene.draw(document = { documentOf(node) }, onRemoteClick = { reported += it })
        scene.tap(position = NODE_CENTER)
    }
    return reported
}

class DrawnClickTest {
    @Test
    fun `given a box with a remote click, when tapped, then its action is reported`() {
        // Arrange
        val box = box(click = Click.Remote(action = FIRST_ACTION))

        // Act
        val reported = actionsReportedByATapOn(node = box)

        // Assert
        assertEquals(expected = listOf(FIRST_ACTION), actual = reported)
    }

    @Test
    fun `given a text with a remote click, when tapped, then its action is reported`() {
        // Arrange
        val text = textBox(text = CLICK_LABEL, width = NODE_WIDTH, height = NODE_HEIGHT)
            .copy(click = Click.Remote(action = FIRST_ACTION))

        // Act
        val reported = actionsReportedByATapOn(node = text)

        // Assert
        assertEquals(expected = listOf(FIRST_ACTION), actual = reported)
    }

    @Test
    fun `given a remote click with a label and a role, when drawn, then the node offers both`() {
        // Arrange
        val box = box(click = Click.Remote(action = FIRST_ACTION, label = CLICK_LABEL, role = NodeRole.Switch))

        // Act
        val offered = withDesktopScene { scene ->
            scene.draw(document = { documentOf(box) })
            scene.semanticsNodes()
                .filter { node -> SemanticsActions.OnClick in node.config }
                .map { node ->
                    node.config[SemanticsActions.OnClick].label to
                        node.config.getOrNull(key = SemanticsProperties.Role)
                }
        }

        // Assert
        assertEquals(expected = listOf(CLICK_LABEL to Role.Switch), actual = offered)
    }

    @Test
    fun `given a text with semantics and a remote click, when drawn, then one node carries both`() {
        // Arrange
        val text = textBox(text = CLICK_LABEL, width = NODE_WIDTH, height = NODE_HEIGHT).copy(
            semantics = NodeSemantics(heading = true, role = NodeRole.Button),
            click = Click.Remote(action = FIRST_ACTION, role = NodeRole.Button),
        )

        // Act
        val nodesWithRole = withDesktopScene { scene ->
            scene.draw(document = { documentOf(text) })
            scene.semanticsNodes()
                .filter { node -> SemanticsProperties.Role in node.config }
                .map { node ->
                    (SemanticsActions.OnClick in node.config) to (SemanticsProperties.Heading in node.config)
                }
        }

        // Assert
        assertEquals(expected = listOf(true to true), actual = nodesWithRole)
    }

    @Test
    fun `given a box with no click, when drawn, then it offers no click`() {
        // Arrange
        val box = box(click = null)

        // Act
        val clickable = withDesktopScene { scene ->
            scene.draw(document = { documentOf(box) })
            scene.semanticsNodes().count { node -> SemanticsActions.OnClick in node.config }
        }

        // Assert
        assertEquals(expected = 0, actual = clickable)
    }

    @Test
    fun `given a shown click, when its action changes, then a tap reports the new one`() {
        // Arrange
        val reported = mutableListOf<ActionId>()
        var document by mutableStateOf(value = documentOf(box(click = Click.Remote(action = FIRST_ACTION))))

        withDesktopScene { scene ->
            scene.draw(document = { document }, onRemoteClick = { reported += it })
            scene.tap(position = NODE_CENTER)

            // Act
            document = documentOf(box(click = Click.Remote(action = SECOND_ACTION)))
            scene.render().close()
            scene.tap(position = NODE_CENTER)
        }

        // Assert
        assertEquals(expected = listOf(FIRST_ACTION, SECOND_ACTION), actual = reported)
    }
}
