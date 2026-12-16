package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentFonts
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.internal.session.DEVICE
import dev.tonholo.ssrcompose.consumer.internal.session.acceptedHarness
import dev.tonholo.ssrcompose.consumer.internal.session.showing
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private const val SMALL_ROWS = 20
private const val LARGE_ROWS = 40
private const val FIRST_ROW_ID = 2
private const val ROW = "row"
private const val LABEL = "label"
private const val UPDATED = "updated"
private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val ROW_WIDTH = 100f
private const val ROW_HEIGHT = 20f
private const val SCENE_DENSITY = 1f
private const val CONSUMER_TRACE = "dev.tonholo.ssrcompose.consumer."
private const val DOCUMENT_TRACE = "dev.tonholo.ssrcompose.consumer.internal.document."

@OptIn(InternalComposeTracingApi::class)
class ShownRecompositionCountTest {
    @Test
    fun `given component rows, when one row changes, then recomposition count does not grow with row count`() =
        runTest {
            // Arrange
            val smallCount = countRecompositionsOnLastRowUpdate(rows = SMALL_ROWS)

            // Act
            val largeCount = countRecompositionsOnLastRowUpdate(rows = LARGE_ROWS)

            // Assert
            assertEquals(expected = smallCount, actual = largeCount)
        }
}

private fun TestScope.countRecompositionsOnLastRowUpdate(rows: Int): Int {
    val components = rowComponents()
    val reports = ScreenReports()
    val harness = acceptedHarness()
    harness.changeDevice(device = DEVICE.copy(density = SCENE_DENSITY))
    harness.deliverScreen(revision = FIRST_REVISION, document = componentRows(rows = rows))
    val shown = mutableStateOf(value = harness.showing())
    return withTraceCount(matches = ::isConsumerTrace) { recompositions ->
        withDesktopScene { scene ->
            scene.setContent {
                ScreenContent(shown = shown.value, pending = null, components = components, reports = reports)
            }
            scene.render().close()
            recompositions.reset()

            harness.deliverScreen(
                revision = SECOND_REVISION,
                document = componentRows(rows = rows, updatedRow = rows - 1),
            )
            shown.value = harness.showing()
            scene.render().close()
            recompositions.value
        }
    }
}

private fun isConsumerTrace(info: String) =
    info.startsWith(prefix = CONSUMER_TRACE) && !info.startsWith(prefix = DOCUMENT_TRACE)

private fun rowComponents() = AppComponents(
    fonts = DocumentFonts { null },
    bindings = ComponentBindings {
        bind(name = ROW) { scope ->
            scope.text(name = LABEL)
            Box(modifier = Modifier)
        }
    },
)

private class TraceCount {
    var value = 0
        private set

    fun increment() {
        value += 1
    }

    fun reset() {
        value = 0
    }
}

@OptIn(InternalComposeTracingApi::class)
private fun <T> withTraceCount(matches: (String) -> Boolean, block: (TraceCount) -> T): T {
    val count = TraceCount()
    val tracer = object : CompositionTracer {
        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
            if (matches(info)) count.increment()
        }

        override fun traceEventEnd() = Unit

        override fun isTraceInProgress(): Boolean = true
    }
    Composer.setTracer(tracer = tracer)
    try {
        return block(count)
    } finally {
        Composer.setTracer(tracer = null)
    }
}

private fun componentRows(rows: Int, updatedRow: Int? = null) = documentOf(
    *Array<DocumentNode>(rows) { row ->
        val value = if (row == updatedRow) UPDATED else row.toString()
        componentNode(id = FIRST_ROW_ID + row, name = ROW, values = mapOf(LABEL to DataValue.Text(value = value))).copy(
            x = 0f,
            y = row * ROW_HEIGHT,
            width = ROW_WIDTH,
            height = ROW_HEIGHT,
        )
    },
)
