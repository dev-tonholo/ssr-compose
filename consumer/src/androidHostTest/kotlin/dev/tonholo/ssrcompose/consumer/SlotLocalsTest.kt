package dev.tonholo.ssrcompose.consumer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocal
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import dev.tonholo.ssrcompose.consumer.internal.document.ComponentSlots
import dev.tonholo.ssrcompose.consumer.internal.document.SlotCopy
import dev.tonholo.ssrcompose.consumer.internal.document.SlotHost
import dev.tonholo.ssrcompose.consumer.internal.document.SlotSpaceReporter
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.WithSlotLocals
import dev.tonholo.ssrcompose.consumer.testing.InHeadlessUi
import dev.tonholo.ssrcompose.consumer.testing.composeAndRecompose
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val SLOT_NAME = "content"
private const val COMPONENT_ID = 1
private const val INITIAL_VALUE = "first value"
private const val UPDATED_VALUE = "second value"
private val LocalSlotValue = staticCompositionLocalOf { "default value" }

class SlotLocalsTest {
    @Test
    fun `given live slot, when its local changes, then replay follows it`() {
        // Arrange
        val sizes = MeasuredSizes()
        val host = FakeRecordingSlotHost(sizes = sizes)
        val slot = ComponentSlots(componentId = COMPONENT_ID, host = host).composableOf(name = SLOT_NAME)
        val value = mutableStateOf(value = INITIAL_VALUE)
        val shown = mutableStateOf(value = true)
        var replayed: String? = null

        composeAndRecompose(content = {
            InHeadlessUi {
                CompositionLocalProvider(LocalSlotValue provides value.value) {
                    if (shown.value) slot()
                }
                ReplaySlotLocalEffect(context = host.copy.value?.let(sizes.slotLocals::get)) { replayed = it }
            }
        }) { recompose ->
            // Act
            recompose()
            val initial = replayed
            value.value = UPDATED_VALUE
            recompose()
            recompose()
            val updated = replayed
            val copy = assertNotNull(actual = host.copy.value)
            shown.value = false
            recompose()

            // Assert
            assertEquals(expected = INITIAL_VALUE, actual = initial)
            assertEquals(expected = UPDATED_VALUE, actual = updated)
            assertNull(actual = sizes.slotLocals[copy])
        }
    }

    @Test
    fun `given two copies of one slot, when replayed, then each uses its own local value`() {
        // Arrange
        val sizes = MeasuredSizes()
        val host = FakeRecordingSlotHost(sizes = sizes)
        val slot = ComponentSlots(componentId = COMPONENT_ID, host = host).composableOf(name = SLOT_NAME)
        val replayed = mutableStateMapOf<SlotCopy, String>()

        composeAndRecompose(content = {
            InHeadlessUi {
                CompositionLocalProvider(LocalSlotValue provides INITIAL_VALUE) { slot() }
                CompositionLocalProvider(LocalSlotValue provides UPDATED_VALUE) { slot() }
                host.copies.keys.forEach { copy ->
                    ReplaySlotLocalEffect(context = sizes.slotLocals[copy]) { replayed[copy] = it }
                }
            }
        }) { recompose ->
            // Act
            recompose()
            val values = replayed.values.toSet()

            // Assert
            assertEquals(expected = setOf(INITIAL_VALUE, UPDATED_VALUE), actual = values)
        }
    }

    @Test
    fun `given live non-static local, when its value changes, then replay follows it`() {
        // Arrange
        val local = compositionLocalOf { "default value" }
        val sizes = MeasuredSizes()
        val host = FakeRecordingSlotHost(sizes = sizes)
        val slot = ComponentSlots(componentId = COMPONENT_ID, host = host).composableOf(name = SLOT_NAME)
        val value = mutableStateOf(value = INITIAL_VALUE)
        var replayed: String? = null

        composeAndRecompose(content = {
            InHeadlessUi {
                CompositionLocalProvider(local provides value.value) { slot() }
                val slotLocals = host.copies.keys.firstOrNull()?.let(sizes.slotLocals::get)
                ReplaySlotLocalEffect(context = slotLocals, local = local) {
                    replayed = it
                }
            }
        }) { recompose ->
            // Act
            recompose()
            val initial = replayed
            value.value = UPDATED_VALUE
            recompose()
            recompose()
            val updated = replayed

            // Assert
            assertEquals(expected = INITIAL_VALUE, actual = initial)
            assertEquals(expected = UPDATED_VALUE, actual = updated)
        }
    }
}

@Composable
private fun ReplaySlotLocalEffect(
    context: CompositionLocalContext?,
    local: CompositionLocal<String> = LocalSlotValue,
    onReplayed: (String) -> Unit,
) {
    context?.let {
        WithSlotLocals(context = it) {
            val value = local.current
            SideEffect { onReplayed(value) }
        }
    }
}

private class FakeRecordingSlotHost(
    private val sizes: MeasuredSizes,
) : SlotHost, SlotSpaceReporter by sizes {
    val copy = mutableStateOf<SlotCopy?>(value = null)
    val copies = mutableStateMapOf<SlotCopy, CompositionLocalContext>()

    @Composable
    override fun SlotNode(node: DocumentNode) = Unit

    override fun slotLocalsChanged(copy: SlotCopy, context: CompositionLocalContext) {
        sizes.slotLocals.record(copy = copy, context = context)
        copies[copy] = context
        this.copy.value = copy
    }
}
