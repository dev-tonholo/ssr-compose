package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontFamily
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.internal.session.DEVICE
import dev.tonholo.ssrcompose.consumer.internal.session.Harness
import dev.tonholo.ssrcompose.consumer.internal.session.acceptedHarness
import dev.tonholo.ssrcompose.consumer.internal.session.showing
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.test.runTest

private const val ROWS = 1_000
private const val NODES_PER_ROW = 2
private const val CHANGED_TEXT_COUNT = 1
private const val FIRST_ROW_ID = 2
private const val ROW = "row"
private const val LABEL = "label"
private const val UPDATE = "updated"
private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val THIRD_REVISION = 3L
private const val ROW_WIDTH = 100f
private const val ROW_HEIGHT = 20f
private const val SCENE_DENSITY = 1f
private val VERSION = FontBundleVersion(value = "1")

class ShownUpdateTest {
    @Test
    fun `given a thousand rows, when one node changes, then other rows skip composition and measurement`() = runTest {
        // Arrange
        val probe = FakeRows()
        val reports = ScreenReports()
        val harness = acceptedHarness(fonts = ::fontsNamedAfterRows)
        harness.changeDevice(device = DEVICE.copy(density = SCENE_DENSITY))
        harness.deliverScreen(revision = FIRST_REVISION, document = rows(), fontVersion = VERSION)
        val shown = mutableStateOf(value = harness.showingInProbeFonts())

        withDesktopScene { scene ->
            scene.setContent {
                ScreenContent(shown = shown.value, pending = null, components = probe.components, reports = reports)
            }
            scene.renderFrame()
            assertEquals(expected = ROWS, actual = probe.bindings.size)
            assertEquals(expected = ROWS, actual = probe.fonts.size)
            assertEquals(expected = ROWS, actual = probe.measures.size)
            probe.clear()

            // Act
            harness.deliverScreen(
                revision = SECOND_REVISION,
                document = rows(updatedText = true),
                fontVersion = VERSION,
            )
            shown.value = harness.showingInProbeFonts()
            scene.renderFrame()

            // Assert
            assertEquals(expected = CHANGED_TEXT_COUNT, actual = probe.fonts.size)
            assertEquals(expected = UPDATE, actual = probe.fonts.first())
            assertTrue(actual = probe.bindings.isEmpty())
            assertTrue(actual = probe.measures.isEmpty())
            probe.clear()

            harness.deliverScreen(
                revision = THIRD_REVISION,
                document = rows(updatedText = true, updatedComponent = true),
                fontVersion = VERSION,
            )
            shown.value = harness.showingInProbeFonts()
            scene.renderFrame()
            assertEquals(expected = listOf(UPDATE), actual = probe.bindings)
            assertEquals(expected = listOf(UPDATE), actual = probe.measures)
            assertTrue(actual = probe.fonts.isEmpty())
        }
    }
}

/** The shown frame without the app's fonts, so that the probe's fonts draw it. */
private fun Harness.showingInProbeFonts() = showing().copy(fonts = null)

private fun fontsNamedAfterRows() = AppFonts(
    version = VERSION,
    families = (List(size = ROWS) { row -> row.toString() } + UPDATE)
        .associateWith { FontFamily.SansSerif }
        .toImmutableMap(),
)

private fun ImageComposeScene.renderFrame() = render().close()

private fun rows(updatedText: Boolean = false, updatedComponent: Boolean = false) =
    documentOf(*Array<DocumentNode>(ROWS * NODES_PER_ROW) { index ->
        val row = index / NODES_PER_ROW
        val id = FIRST_ROW_ID + index
        val label = row.toString()
        if (index % NODES_PER_ROW == 0) {
            val text = if (row == ROWS - 1 && updatedText) UPDATE else label
            DocumentNode.Text(
                id = id,
                x = 0f,
                y = row * ROW_HEIGHT,
                width = ROW_WIDTH,
                height = ROW_HEIGHT,
                text = text,
                style = plainStyle(family = text),
            )
        } else {
            val value = if (row == ROWS - 1 && updatedComponent) UPDATE else label
            componentNode(id = id, name = ROW, values = mapOf(LABEL to DataValue.Text(value = value))).copy(
                x = ROW_WIDTH,
                y = row * ROW_HEIGHT,
                width = ROW_WIDTH,
                height = ROW_HEIGHT,
                maxWidth = ROW_WIDTH,
                maxHeight = if (value == UPDATE) ROW_HEIGHT / 2 else ROW_HEIGHT,
            )
        }
    })

private class FakeRows {
    val fonts = mutableListOf<String?>()
    val bindings = mutableListOf<String>()
    val measures = mutableListOf<String>()
    val components = AppComponents(
        fonts = DocumentFonts { family ->
            fonts += family
            FontFamily.SansSerif
        },
        bindings = ComponentBindings {
            bind(name = ROW) { scope ->
                val label = scope.text(name = LABEL)
                bindings += label
                Box(
                    modifier = Modifier.layout { measurable, constraints ->
                        measures += label
                        val placeable = measurable.measure(constraints = constraints)
                        layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
                    },
                )
            }
        },
    )

    fun clear() {
        fonts.clear()
        bindings.clear()
        measures.clear()
    }
}
