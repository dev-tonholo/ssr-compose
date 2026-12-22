package dev.tonholo.ssrcompose.producer.internal

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.producer.ConsumerFonts
import dev.tonholo.ssrcompose.producer.internal.scene.FrameTimeSource
import dev.tonholo.ssrcompose.producer.internal.scene.sceneDispatcher
import dev.tonholo.ssrcompose.producer.testing.LayoutWritingScreen
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.SceneSpec
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.fakeServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.liveScaledTextScene
import dev.tonholo.ssrcompose.producer.testing.liveSetup
import dev.tonholo.ssrcompose.producer.testing.openTestScene
import dev.tonholo.ssrcompose.producer.testing.renderUntilIdle
import dev.tonholo.ssrcompose.producer.testing.shown
import dev.tonholo.ssrcompose.producer.testing.unboundedWindow
import dev.tonholo.ssrcompose.producer.testing.withGuard
import dev.tonholo.ssrcompose.producer.testing.writtenTexts
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * R20 "Scenes and threads", invariants 12 and 13, ADR 0021: every scene step runs on the producer's one scene thread,
 * and a composition that blocks holds back no other thread. The tests wait on latches; the timeouts only stop a
 * test that would otherwise hang.
 */
class SceneThreadTest {
    @Test
    fun `given 100 idle scene thread screens, when all states change from many threads, then each shows its change`() =
        withGuard {
            // Arrange
            val states = List(SCREEN_COUNT) { mutableStateOf(FIRST_TEXT) }
            val shown = List(SCREEN_COUNT) { MutableStateFlow<List<String>?>(null) }
            val expected = List(SCREEN_COUNT) { index -> listOf(changedText(index)) }
            val collectors = states.mapIndexed { index, state -> collectShown(state = state, into = shown[index]) }
            shown.forEach { screen -> screen.first { it != null } }

            // Act
            states.mapIndexed { index, state -> launch { state.value = changedText(index) } }.joinAll()
            val actual = shown.mapIndexed { index, screen -> screen.first { it == expected[index] } }
            collectors.forEach { it.cancelAndJoin() }

            // Assert
            assertEquals(expected = expected, actual = actual)
        }

    @Test
    fun `given two screens, when they run effects, recompose, are read and closed, then all ran on the scene thread`() =
        withGuard {
            // Arrange
            val threads = ConcurrentHashMap<String, MutableSet<Thread>>()
            val effectsDone = List(SCREEN_PAIR) { CompletableDeferred<Unit>() }
            val texts = List(SCREEN_PAIR) { mutableStateOf(FIRST_TEXT) }
            val screens = List(SCREEN_PAIR) { index ->
                LiveScreen(
                    fonts = { ConsumerFonts() },
                    window = unboundedWindow(),
                    catalogVersion = SESSION_CATALOG,
                    textLayout = fakeServerTextLayout(),
                    scaledTextScene = liveScaledTextScene(),
                    content = {
                        RecordingScreen(text = texts[index].value, threads = threads, done = effectsDone[index])
                    },
                    setup = liveSetup(),
                )
            }

            // Act
            val collectors = screens.mapIndexed { index, screen ->
                launch {
                    var frames = 0
                    screen.frames().collect {
                        frames++
                        if (frames == 1) {
                            effectsDone[index].await()
                            texts[index].value = SECOND_TEXT
                        }
                    }
                }
            }
            effectsDone.joinAll()
            threads.waitFor(step = RECOMPOSED)
            collectors.forEach { it.cancelAndJoin() }
            threads.waitFor(step = CLOSED)

            // Assert
            val usedThreads = threads.values.flatten().toSet()
            assertEquals(expected = RECORDED_STEPS.toSet(), actual = threads.keys)
            assertEquals(expected = 1, actual = usedThreads.size)
            assertEquals(expected = EXPECTED_SCENE_THREAD_NAME, actual = usedThreads.single().name.substringBefore(' '))
        }

    @Test
    fun `given an effect blocked off the scene thread, when another screen changes twice, then both changes show`() =
        withGuard {
            // Arrange
            val release = CountDownLatch(1)
            val effectBlocked = CompletableDeferred<Unit>()
            val watched = mutableStateOf(FIRST_TEXT)
            val watchedShown = MutableStateFlow<List<String>?>(null)
            val blocking = launch {
                LiveScreen(
                    fonts = { ConsumerFonts() },
                    window = unboundedWindow(),
                    catalogVersion = SESSION_CATALOG,
                    textLayout = fakeServerTextLayout(),
                    scaledTextScene = liveScaledTextScene(),
                    content = {
                        ShownText(text = FIRST_TEXT)
                        LaunchedEffect(Unit) {
                            withContext(Dispatchers.IO) {
                                effectBlocked.complete(Unit)
                                release.await()
                            }
                        }
                    },
                    setup = liveSetup(),
                ).frames().collect {}
            }
            val watching = collectShown(state = watched, into = watchedShown)
            try {
                effectBlocked.await()
                watchedShown.first { it != null }

                // Act
                watched.value = SECOND_TEXT
                val afterFirst = watchedShown.first { it == listOf(SECOND_TEXT) }
                watched.value = THIRD_TEXT
                val afterSecond = watchedShown.first { it == listOf(THIRD_TEXT) }

                // Assert
                val expected = listOf(listOf(SECOND_TEXT), listOf(THIRD_TEXT))
                assertEquals(expected = expected, actual = listOf(afterFirst, afterSecond))
            } finally {
                release.countDown()
                listOf(blocking, watching).forEach { it.cancelAndJoin() }
            }
        }

    @Test
    fun `given a blocked composition, when twice as many screens as cores change, then a Default coroutine runs`() =
        withGuard {
            // Arrange
            val release = CountDownLatch(1)
            val blocked = CompletableDeferred<Unit>()
            val blocking = mutableStateOf(FIRST_TEXT)
            val blockingShown = MutableStateFlow<List<String>?>(null)
            val screenCount = 2 * Runtime.getRuntime().availableProcessors()
            val states = List(screenCount) { mutableStateOf(FIRST_TEXT) }
            val shown = List(screenCount) { MutableStateFlow<List<String>?>(null) }
            val blockingCollector = launch {
                blockingScreen(state = blocking, blocked = blocked, release = release)
                    .frames()
                    .collect { blockingShown.value = it.shown().texts }
            }
            val collectors = states.mapIndexed { index, state -> collectShown(state = state, into = shown[index]) }
            try {
                shown.forEach { screen -> screen.first { it != null } }
                blockingShown.first { it != null }
                blocking.value = SECOND_TEXT
                blocked.await()

                // Act
                states.mapIndexed { index, state -> launch { state.value = changedText(index) } }.joinAll()
                val ranOnDefault = async(Dispatchers.Default) { true }.await()

                // Assert
                assertTrue(actual = ranOnDefault)
                assertEquals(expected = 1L, actual = release.count)
            } finally {
                release.countDown()
                (collectors + blockingCollector).forEach { it.cancelAndJoin() }
            }
        }

    @Test
    fun `given a blocked composition, when it is released, then the other screen shows its latest change`() =
        withGuard {
            // Arrange
            val release = CountDownLatch(1)
            val blocked = CompletableDeferred<Unit>()
            val blocking = mutableStateOf(FIRST_TEXT)
            val blockingShown = MutableStateFlow<List<String>?>(null)
            val watched = mutableStateOf(FIRST_TEXT)
            val watchedShown = MutableStateFlow<List<String>?>(null)
            val blockingCollector = launch {
                blockingScreen(state = blocking, blocked = blocked, release = release)
                    .frames()
                    .collect { blockingShown.value = it.shown().texts }
            }
            val watching = collectShown(state = watched, into = watchedShown)
            try {
                watchedShown.first { it != null }
                blockingShown.first { it != null }
                blocking.value = SECOND_TEXT
                blocked.await()
                watched.value = SECOND_TEXT
                watched.value = THIRD_TEXT

                // Act
                release.countDown()
                val actual = watchedShown.first { it == listOf(THIRD_TEXT) }

                // Assert
                assertEquals(expected = listOf(THIRD_TEXT), actual = actual)
            } finally {
                release.countDown()
                listOf(blockingCollector, watching).forEach { it.cancelAndJoin() }
            }
        }

    @Test
    fun `given a screen in first composition, when state changes before release, then it shows the new value`() =
        withGuard {
            // Arrange
            val composed = CompletableDeferred<Unit>()
            val release = CountDownLatch(1)
            val state = mutableStateOf(FIRST_TEXT)
            val shown = MutableStateFlow<List<String>?>(null)
            val notified = CompletableDeferred<Unit>()
            val applyHandle = Snapshot.registerApplyObserver { changed, _ ->
                if (state in changed) notified.complete(Unit)
            }
            val collector = launch {
                LiveScreen(
                    fonts = { ConsumerFonts() },
                    window = unboundedWindow(),
                    catalogVersion = SESSION_CATALOG,
                    textLayout = fakeServerTextLayout(),
                    scaledTextScene = liveScaledTextScene(),
                    content = {
                        ShownText(text = state.value)
                        composed.complete(Unit)
                        release.await()
                    },
                    setup = liveSetup(),
                ).frames().collect { shown.value = it.shown().texts }
            }
            try {
                composed.await()

                // Act
                state.value = SECOND_TEXT
                notified.await()
                release.countDown()
                val actual = shown.first { it == listOf(SECOND_TEXT) }

                // Assert
                assertEquals(expected = listOf(SECOND_TEXT), actual = actual)
            } finally {
                applyHandle.dispose()
                release.countDown()
                collector.cancelAndJoin()
            }
        }

    @Test
    fun `given setContent returned before first frame, when state changes before release, then it shows the new value`() =
        withGuard {
            // Arrange
            val beforeFirstFrame = CompletableDeferred<Unit>()
            val release = CountDownLatch(1)
            val state = mutableStateOf(FIRST_TEXT)
            val shown = MutableStateFlow<List<String>?>(null)
            val notified = CompletableDeferred<Unit>()
            val applyHandle = Snapshot.registerApplyObserver { changed, _ ->
                if (state in changed) notified.complete(Unit)
            }
            val frameTime = object : FrameTimeSource {
                private var reads = 0

                override fun nanoTime(): Long {
                    if (reads == 0) {
                        beforeFirstFrame.complete(Unit)
                        release.await()
                    }
                    reads++
                    return reads * FRAME_STEP_NANOS
                }
            }
            val collector = launch {
                LiveScreen(
                    fonts = { ConsumerFonts() },
                    window = unboundedWindow(),
                    catalogVersion = SESSION_CATALOG,
                    textLayout = fakeServerTextLayout(),
                    scaledTextScene = liveScaledTextScene(),
                    frameTime = frameTime,
                    content = { ShownText(text = state.value) },
                    setup = liveSetup(),
                ).frames().collect { shown.value = it.shown().texts }
            }
            try {
                beforeFirstFrame.await()

                // Act
                state.value = SECOND_TEXT
                notified.await()
                release.countDown()
                val actual = shown.first { it == listOf(SECOND_TEXT) }

                // Assert
                assertEquals(expected = listOf(SECOND_TEXT), actual = actual)
            } finally {
                applyHandle.dispose()
                release.countDown()
                collector.cancelAndJoin()
            }
        }

    @Test
    fun `given first composition before state read, when state changes before release, then it shows the new value`() =
        withGuard {
            // Arrange
            val composing = CompletableDeferred<Unit>()
            val release = CountDownLatch(1)
            val state = mutableStateOf(FIRST_TEXT)
            val shown = MutableStateFlow<List<String>?>(null)
            val notified = CompletableDeferred<Unit>()
            var applyHandle: ObserverHandle? = null
            val collector = launch {
                LiveScreen(
                    fonts = { ConsumerFonts() },
                    window = unboundedWindow(),
                    catalogVersion = SESSION_CATALOG,
                    textLayout = fakeServerTextLayout(),
                    scaledTextScene = liveScaledTextScene(),
                    content = {
                        composing.complete(Unit)
                        release.await()
                        ShownText(text = state.value)
                    },
                    setup = liveSetup(),
                ).frames().collect { shown.value = it.shown().texts }
            }
            try {
                composing.await()
                applyHandle = Snapshot.registerApplyObserver { changed, _ ->
                    if (state in changed) notified.complete(Unit)
                }

                // Act
                state.value = SECOND_TEXT
                notified.await()
                release.countDown()
                val actual = shown.first { it == listOf(SECOND_TEXT) }

                // Assert
                assertEquals(expected = listOf(SECOND_TEXT), actual = actual)
            } finally {
                applyHandle?.dispose()
                release.countDown()
                collector.cancelAndJoin()
            }
        }

    @Test
    fun `given recomposition before first state read, when state changes before release, then it shows the new value`() =
        withGuard {
            // Arrange
            val recomposing = CompletableDeferred<Unit>()
            val release = CountDownLatch(1)
            val showDetail = mutableStateOf(false)
            val detail = mutableStateOf(FIRST_TEXT)
            val shown = MutableStateFlow<List<String>?>(null)
            val notified = CompletableDeferred<Unit>()
            var applyHandle: ObserverHandle? = null
            val collector = launch {
                LiveScreen(
                    fonts = { ConsumerFonts() },
                    window = unboundedWindow(),
                    catalogVersion = SESSION_CATALOG,
                    textLayout = fakeServerTextLayout(),
                    scaledTextScene = liveScaledTextScene(),
                    content = {
                        if (showDetail.value) {
                            recomposing.complete(Unit)
                            release.await()
                            ShownText(text = detail.value)
                        } else {
                            ShownText(text = INITIAL_TEXT)
                        }
                    },
                    setup = liveSetup(),
                ).frames().collect { shown.value = it.shown().texts }
            }
            try {
                shown.first { it == listOf(INITIAL_TEXT) }
                showDetail.value = true
                recomposing.await()
                applyHandle = Snapshot.registerApplyObserver { changed, _ ->
                    if (detail in changed) notified.complete(Unit)
                }

                // Act
                detail.value = SECOND_TEXT
                notified.await()
                release.countDown()
                val actual = shown.first { it == listOf(SECOND_TEXT) }

                // Assert
                assertEquals(expected = listOf(SECOND_TEXT), actual = actual)
            } finally {
                applyHandle?.dispose()
                release.countDown()
                collector.cancelAndJoin()
            }
        }

    @Test
    fun `given subcomposition in BoxWithConstraints before state read, when state changes before release, then it shows the new value`() =
        withGuard {
            // Arrange
            val composingSub = CompletableDeferred<Unit>()
            val release = CountDownLatch(1)
            val showSub = mutableStateOf(false)
            val subState = mutableStateOf(FIRST_TEXT)
            val shown = MutableStateFlow<List<String>?>(null)
            val notified = CompletableDeferred<Unit>()
            var applyHandle: ObserverHandle? = null
            val collector = launch {
                LiveScreen(
                    fonts = { ConsumerFonts() },
                    window = unboundedWindow(),
                    catalogVersion = SESSION_CATALOG,
                    textLayout = fakeServerTextLayout(),
                    scaledTextScene = liveScaledTextScene(),
                    content = {
                        if (showSub.value) {
                            BoxWithConstraints {
                                composingSub.complete(Unit)
                                release.await()
                                ShownText(text = subState.value)
                            }
                        } else {
                            ShownText(text = INITIAL_TEXT)
                        }
                    },
                    setup = liveSetup(),
                ).frames().collect { shown.value = it.shown().texts }
            }
            try {
                shown.first { it == listOf(INITIAL_TEXT) }
                showSub.value = true
                composingSub.await()
                applyHandle = Snapshot.registerApplyObserver { changed, _ ->
                    if (subState in changed) notified.complete(Unit)
                }

                // Act
                subState.value = SECOND_TEXT
                notified.await()
                release.countDown()
                val actual = shown.first { it == listOf(SECOND_TEXT) }

                // Assert
                assertEquals(expected = listOf(SECOND_TEXT), actual = actual)
            } finally {
                applyHandle?.dispose()
                release.countDown()
                collector.cancelAndJoin()
            }
        }

    @Test
    fun `given derivedStateOf computed outside composition before read, when dependency changes before release, then it shows the new value`() =
        withGuard {
            // Arrange
            val composing = CompletableDeferred<Unit>()
            val release = CountDownLatch(1)
            val dependency = mutableStateOf(FIRST_TEXT)
            val derived = derivedStateOf { dependency.value }
            check(derived.value == FIRST_TEXT)
            val shown = MutableStateFlow<List<String>?>(null)
            val notified = CompletableDeferred<Unit>()
            var applyHandle: ObserverHandle? = null
            val collector = launch {
                LiveScreen(
                    fonts = { ConsumerFonts() },
                    window = unboundedWindow(),
                    catalogVersion = SESSION_CATALOG,
                    textLayout = fakeServerTextLayout(),
                    scaledTextScene = liveScaledTextScene(),
                    content = {
                        composing.complete(Unit)
                        release.await()
                        ShownText(text = derived.value)
                    },
                    setup = liveSetup(),
                ).frames().collect { shown.value = it.shown().texts }
            }
            try {
                composing.await()
                applyHandle = Snapshot.registerApplyObserver { changed, _ ->
                    if (dependency in changed) notified.complete(Unit)
                }

                // Act
                dependency.value = SECOND_TEXT
                notified.await()
                release.countDown()
                val actual = shown.first { it == listOf(SECOND_TEXT) }

                // Assert
                assertEquals(expected = listOf(SECOND_TEXT), actual = actual)
            } finally {
                applyHandle?.dispose()
                release.countDown()
                collector.cancelAndJoin()
            }
        }

    @Test
    fun `given a size callback wrote a state, when another thread writes it before its first read, then it shows`() =
        withGuard {
            // Arrange
            val composingSub = CompletableDeferred<Unit>()
            val sceneWriteAnnounced = CompletableDeferred<Unit>()
            val release = CountDownLatch(1)
            val showSub = mutableStateOf(false)
            val subState = mutableStateOf(FIRST_TEXT)
            val marker = mutableStateOf(UNSETTLED_TEXT)
            val shown = MutableStateFlow<List<String>?>(null)
            var applyHandle: ObserverHandle? = null
            val collector = launch {
                LiveScreen(
                    fonts = { ConsumerFonts() },
                    window = unboundedWindow(),
                    catalogVersion = SESSION_CATALOG,
                    textLayout = fakeServerTextLayout(),
                    scaledTextScene = liveScaledTextScene(),
                    content = {
                        if (showSub.value) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .size(BOX_SIZE_DP.dp)
                                        .onSizeChanged { subState.value = SCENE_WRITTEN_TEXT },
                                )
                                BoxWithConstraints {
                                    composingSub.complete(Unit)
                                    release.await()
                                    ShownText(text = subState.value)
                                }
                            }
                        } else {
                            ShownText(text = INITIAL_TEXT)
                        }
                        MarkerText(marker = marker)
                    },
                    setup = liveSetup(),
                ).frames().collect { shown.value = it.shown().texts }
            }
            try {
                val initial = listOf(INITIAL_TEXT, UNSETTLED_TEXT)
                shown.first { it == initial }
                applyHandle = Snapshot.registerApplyObserver { changed, _ ->
                    if (subState in changed) sceneWriteAnnounced.complete(Unit)
                }
                showSub.value = true
                composingSub.await()
                sceneWriteAnnounced.await()

                // Act
                Snapshot.withMutableSnapshot { subState.value = OTHER_WRITTEN_TEXT }
                release.countDown()
                shown.first { it != initial }
                marker.value = SETTLED_TEXT
                val actual = shown.first { SETTLED_TEXT in it.orEmpty() }

                // Assert
                assertEquals(expected = OTHER_WRITTEN_TEXT, actual = subState.value)
                assertEquals(expected = listOf(OTHER_WRITTEN_TEXT, SETTLED_TEXT), actual = actual)
            } finally {
                applyHandle?.dispose()
                release.countDown()
                collector.cancelAndJoin()
            }
        }

    @Test
    fun `given lists and size callbacks that write states, when the screen settles, then it stops rendering`() =
        withGuard {
            // Arrange
            val screen = LayoutWritingScreen(
                sizedText = SCENE_WRITTEN_TEXT,
                measuredText = MEASURED_TEXT,
                foreignText = OTHER_WRITTEN_TEXT,
            )
            withContext(sceneDispatcher) {
                val spec = SceneSpec(dispatcher = sceneDispatcher, textLayout = fakeServerTextLayout())
                openTestScene(spec = spec, content = { screen.Content() }).use { scene ->
                    // Act
                    scene.renderUntilIdle()
                    scene.render()
                    val busyWhenSettled = scene.hasInvalidations()
                    val settled = scene.writtenTexts()
                    screen.foreign.value = SECOND_TEXT
                    scene.renderUntilIdle()
                    val changed = scene.writtenTexts()

                    // Assert
                    assertFalse(actual = busyWhenSettled)
                    val expectedSettled = listOf(SCENE_WRITTEN_TEXT, MEASURED_TEXT, OTHER_WRITTEN_TEXT)
                    assertEquals(expected = expectedSettled, actual = settled)
                    val expectedChanged = listOf(SCENE_WRITTEN_TEXT, MEASURED_TEXT, SECOND_TEXT)
                    assertEquals(expected = expectedChanged, actual = changed)
                }
            }
        }

    @Composable
    private fun MarkerText(marker: State<String>) {
        ShownText(text = marker.value)
    }

    @Composable
    private fun RecordingScreen(
        text: String,
        threads: MutableMap<String, MutableSet<Thread>>,
        done: CompletableDeferred<Unit>,
    ) {
        threads.record(step = if (text == FIRST_TEXT) COMPOSED else RECOMPOSED)
        Box(
            Modifier
                .semantics { threads.record(step = READ) }
                .layout { measurable, constraints ->
                    threads.record(step = MEASURED)
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) { placeable.place(x = 0, y = 0) }
                }
                .size(BOX_SIZE_DP.dp),
        )
        ShownText(text = text)
        LaunchedEffect(Unit) {
            threads.record(step = EFFECT)
            yield()
            threads.record(step = EFFECT)
            done.complete(Unit)
        }
        DisposableEffect(Unit) { onDispose { threads.record(step = CLOSED) } }
    }

    private fun blockingScreen(
        state: MutableState<String>,
        blocked: CompletableDeferred<Unit>,
        release: CountDownLatch,
    ) =
        LiveScreen(
            fonts = { ConsumerFonts() },
            window = unboundedWindow(),
            catalogVersion = SESSION_CATALOG,
            textLayout = fakeServerTextLayout(),
            scaledTextScene = liveScaledTextScene(),
            content = {
                ShownText(text = state.value)
                if (state.value == SECOND_TEXT) {
                    blocked.complete(Unit)
                    release.await()
                }
            },
            setup = liveSetup(),
        )

    private fun CoroutineScope.collectShown(state: MutableState<String>, into: MutableStateFlow<List<String>?>): Job =
        launch {
            LiveScreen(
                fonts = { ConsumerFonts() },
                window = unboundedWindow(),
                catalogVersion = SESSION_CATALOG,
                content = { ShownText(text = state.value) },
                setup = liveSetup(),
                textLayout = fakeServerTextLayout(),
                scaledTextScene = liveScaledTextScene(),
            )
                .frames()
                .collect { into.value = it.shown().texts }
        }

    private fun MutableMap<String, MutableSet<Thread>>.record(step: String) {
        computeIfAbsent(step) { ConcurrentHashMap.newKeySet() }.add(Thread.currentThread())
    }

    private suspend fun Map<String, Set<Thread>>.waitFor(step: String) {
        while (step !in this) yield()
    }

    private fun changedText(index: Int) = "$SECOND_TEXT $index"

    private companion object {
        const val INITIAL_TEXT = "Initial"
        const val FIRST_TEXT = "Welcome"
        const val SECOND_TEXT = "Updated"
        const val THIRD_TEXT = "Updated again"
        const val SCENE_WRITTEN_TEXT = "Written by the scene"
        const val OTHER_WRITTEN_TEXT = "Written by another thread"
        const val UNSETTLED_TEXT = "Unsettled"
        const val SETTLED_TEXT = "Settled"
        const val SCREEN_COUNT = 100
        const val SCREEN_PAIR = 2
        const val BOX_SIZE_DP = 10
        const val MEASURED_TEXT = "Written while measuring"
        const val COMPOSED = "composed"
        const val RECOMPOSED = "recomposed"
        const val MEASURED = "measured"
        const val READ = "read"
        const val EFFECT = "effect"
        const val CLOSED = "closed"
        val RECORDED_STEPS = listOf(COMPOSED, RECOMPOSED, MEASURED, READ, EFFECT, CLOSED)
        const val EXPECTED_SCENE_THREAD_NAME = "ssr-compose-scene"
        const val FRAME_STEP_NANOS = 1_000_000L
    }
}
