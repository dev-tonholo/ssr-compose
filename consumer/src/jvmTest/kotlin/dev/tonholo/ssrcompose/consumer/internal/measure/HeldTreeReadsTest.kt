package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ControlledComposition
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.currentComposer
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.SubcomposeLayoutState
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

private const val SLOT = "slot"
private const val EFFECT_TURNS = 8
private const val OLD = 1
private const val NEW = 2
private const val SIDE_DP = 10

/** What can be heard of the states a tree reads while it is composed and measured off screen. */
class HeldTreeReadsTest {
    @Test
    fun `given an outer observer, when a slot is composed and measured, then it hears only the measure pass`() {
        // Arrange
        val composition = mutableIntStateOf(value = OLD)
        val measure = mutableIntStateOf(value = OLD)
        val nestedComposition = mutableIntStateOf(value = OLD)
        val nestedMeasure = mutableIntStateOf(value = OLD)
        val states = listOf<Any>(composition, measure, nestedComposition, nestedMeasure)

        // Act
        val held = hold {
            composition.intValue
            MeasuringBox(onMeasure = { measure.intValue }) {
                Nested {
                    nestedComposition.intValue
                    MeasuringBox(onMeasure = { nestedMeasure.intValue })
                }
            }
        }

        // Assert
        assertEquals(expected = listOf<Any>(measure, nestedMeasure), actual = states.filter(predicate = held::heard))
        assertEquals(expected = listOf<Any>(composition), actual = states.filter(predicate = held::observedBySlot))
    }

    @Test
    fun `given derived states, when a cached value is read, then the states below it are still heard`() {
        // Arrange
        val fresh = mutableIntStateOf(value = OLD)
        val cached = mutableIntStateOf(value = OLD)
        val computed = mutableIntStateOf(value = OLD)
        val measuredFresh = mutableIntStateOf(value = OLD)
        val measuredCached = mutableIntStateOf(value = OLD)
        val measuredComputed = mutableIntStateOf(value = OLD)
        val bases = listOf(fresh, cached, computed, measuredFresh, measuredCached, measuredComputed)
        val inComposition = listOf(
            derivedStateOf { fresh.intValue },
            derivedStateOf { cached.intValue }.also { it.value },
            computedStateOf { computed.intValue },
        )
        val inMeasure = listOf(
            derivedStateOf { measuredFresh.intValue },
            derivedStateOf { measuredCached.intValue }.also { it.value },
            computedStateOf { measuredComputed.intValue },
        )

        // Act
        val held = hold {
            inComposition.forEach { state -> state.value }
            MeasuringBox(onMeasure = { inMeasure.forEach { state -> state.value } })
        }

        // Assert
        assertEquals(
            expected = listOf<Any>(fresh, cached, computed),
            actual = bases.filter(predicate = held::observedBySlot),
        )
        assertEquals(
            expected = listOf<Any>(measuredFresh, measuredCached, measuredComputed),
            actual = bases.filter(predicate = held::heard),
        )
    }

    @Test
    fun `given reads in effects and callbacks, when the window ends, then none is heard`() {
        // Arrange
        val effect = mutableIntStateOf(value = OLD)
        val flow = mutableIntStateOf(value = OLD)
        val sized = mutableIntStateOf(value = OLD)
        val positioned = mutableIntStateOf(value = OLD)
        val unobserved = mutableIntStateOf(value = OLD)
        val states = listOf<Any>(effect, flow, sized, positioned, unobserved)

        // Act
        val held = hold {
            Snapshot.withoutReadObservation { unobserved.intValue }
            LaunchedEffect(Unit) {
                effect.intValue
                snapshotFlow { flow.intValue }.collect {}
            }
            MeasuringBox(
                onMeasure = {},
                modifier = Modifier
                    .onSizeChanged { sized.intValue }
                    .onGloballyPositioned { positioned.intValue },
            )
        }

        // Assert
        assertEquals(
            expected = emptyList(),
            actual = states.filter { state -> held.heard(state = state) || held.observedBySlot(state = state) },
        )
    }

    @Test
    fun `given a local that holds a state, when the app read another for its value, then only the first is seen`() {
        // Arrange
        val heldByLocal = mutableIntStateOf(value = OLD)
        val readByApp = mutableIntStateOf(value = OLD)
        val localState = compositionLocalOf<State<Int>> { heldByLocal }
        val localValue = compositionLocalOf { OLD }

        // Act
        val held = hold(
            host = { content -> CompositionLocalProvider(localValue provides readByApp.intValue, content = content) },
        ) {
            localState.current.value
            localValue.current
        }

        // Assert
        assertEquals(
            expected = listOf<Any>(heldByLocal),
            actual = listOf(heldByLocal, readByApp).filter(predicate = held::observedBySlot),
        )
    }

    @Test
    fun `given a write by another thread, when a composition reads after it was heard, then it reads the old value`() {
        // Arrange
        val state = mutableIntStateOf(value = OLD)
        val other = CoroutineScope(context = Dispatchers.Default)
        var heard = false
        var heardBeforeRead = false
        var read = 0
        val writes = Snapshot.registerGlobalWriteObserver { written -> if (written === state) heard = true }

        // Act
        hold {
            val writing = other.launch { state.intValue = NEW }
            while (!writing.isCompleted) Unit
            heardBeforeRead = heard
            read = state.intValue
        }
        writes.dispose()

        // Assert
        assertEquals(expected = true, actual = heardBeforeRead)
        assertEquals(expected = OLD, actual = read)
    }
}

private class Held(private val reads: List<Any>, private val slot: ControlledComposition?) {
    fun heard(state: Any): Boolean = reads.any { it === state }

    fun observedBySlot(state: Any): Boolean = slot?.observesAnyOf(values = setOf(state)) == true
}

/** Composes and measures [content] in a slot, as an arrival does, with an observer around it. */
private fun hold(
    host: @Composable (content: @Composable () -> Unit) -> Unit = { content -> content() },
    content: @Composable () -> Unit,
): Held = runBlocking(context = Dispatchers.Main) {
    withDesktopScene(context = coroutineContext) { scene ->
        val slots = SubcomposeLayoutState()
        val reads = mutableListOf<Any>()
        var composition: ControlledComposition? = null
        scene.setContent { host { SubcomposeLayout(state = slots) { layout(width = 0, height = 0) {} } } }
        scene.render().close()
        val handle = Snapshot.observe(readObserver = { state -> reads += state }) {
            slots.precompose(slotId = SLOT) {
                composition = currentComposer.composition
                content()
            }.also { slot -> if (slot.placeablesCount > 0) slot.premeasure(index = 0, constraints = Constraints()) }
        }
        repeat(times = EFFECT_TURNS) { yield() }
        Held(reads = reads, slot = composition).also { handle.dispose() }
    }
}

@Composable
private fun MeasuringBox(onMeasure: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    Box(
        modifier = modifier.size(size = SIDE_DP.dp).layout { measurable, constraints ->
            onMeasure()
            val placeable = measurable.measure(constraints = constraints)
            layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
        },
    ) { content() }
}

@Composable
private fun Nested(content: @Composable () -> Unit) {
    SubcomposeLayout { constraints ->
        val placeables = subcompose(slotId = SLOT, content = content).map { it.measure(constraints = constraints) }
        layout(width = constraints.maxWidth, height = constraints.maxHeight) {
            placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
        }
    }
}
