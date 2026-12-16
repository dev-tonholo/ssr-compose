package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

private const val INITIAL_REVISION = 1L
private const val UPDATED_REVISION = 2L
private const val SCROLL_ID = 2
private const val BINDING_ID = 3
private const val BINDING = "counter"
private const val LABEL = "label"
private const val INITIAL_LABEL = "initial"
private const val UPDATED_LABEL = "updated"
private const val VIEWPORT = 100f
private const val CONTENT_HEIGHT = 300f
private const val SCROLL_BY = 40f
private const val SETTLE_FRAMES = 40
private val FRAME_TIME = 16.milliseconds

class ShownStateTest {
    @Test
    fun `given a scrolled screen, when its binding changes, then scroll and remembered state survive`() {
        // Arrange
        val probe = FakeRememberingBinding()
        val reports = ScreenReports()
        val shown = mutableStateOf(
            value = shownFrame(revision = INITIAL_REVISION, document = scrollWith(label = INITIAL_LABEL)),
        )
        withDesktopScene { scene ->
            scene.setContent {
                ScreenContent(shown = shown.value, pending = null, components = probe.components, reports = reports)
            }
            scene.render().close()
            scene.scrollBy()
            val initial = probe.rendered.single()
            assertEquals(expected = SCROLL_BY, actual = scene.scrollOffset())

            // Act
            shown.value = shownFrame(
                revision = UPDATED_REVISION,
                document = scrollWith(label = UPDATED_LABEL),
                held = shown.value.applied,
            )
            scene.render(nanoTime = (FRAME_TIME * SETTLE_FRAMES).inWholeNanoseconds).close()

            // Assert
            val updated = probe.rendered.last()
            assertEquals(expected = UPDATED_LABEL, actual = updated.first)
            assertSame(expected = initial.second, actual = updated.second)
            assertEquals(expected = SCROLL_BY, actual = scene.scrollOffset())
        }
    }
}

private fun scrollWith(label: String) = documentOf(
    DocumentNode.Scroll(
        id = SCROLL_ID,
        x = 0f,
        y = 0f,
        width = VIEWPORT,
        height = VIEWPORT,
        orientation = DocumentNode.Scroll.Orientation.Vertical,
        contentWidth = VIEWPORT,
        contentHeight = CONTENT_HEIGHT,
        children = listOf(
            componentNode(id = BINDING_ID, name = BINDING, values = mapOf(LABEL to DataValue.Text(value = label))),
        ),
    ),
)

private fun ImageComposeScene.scrollBy() {
    val action = assertNotNull(actual = scrollNode().config.getOrNull(key = SemanticsActions.ScrollBy)?.action)
    assertTrue(actual = action(0f, SCROLL_BY))
    repeat(times = SETTLE_FRAMES) { index -> render(nanoTime = (FRAME_TIME * index).inWholeNanoseconds).close() }
}

private fun ImageComposeScene.scrollOffset() = scrollNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

private fun ImageComposeScene.scrollNode() =
    semanticsOwners.firstNotNullOf { owner -> owner.unmergedRootSemanticsNode.findScroll() }

private fun SemanticsNode.findScroll(): SemanticsNode? =
    when {
        config.contains(key = SemanticsProperties.VerticalScrollAxisRange) -> this
        else -> children.firstNotNullOfOrNull { child -> child.findScroll() }
    }

private class FakeRememberingBinding {
    val rendered = mutableListOf<Pair<String, Any>>()
    val components = AppComponents(
        fonts = DocumentFonts { null },
        bindings = ComponentBindings {
            bind(name = BINDING) { scope ->
                rendered += scope.text(name = LABEL) to remember { Any() }
                Box(modifier = Modifier)
            }
        },
    )
}
