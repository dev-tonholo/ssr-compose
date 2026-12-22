# Run report: 519 drawn frames

## Result

Blocked. The assertion the brief asks for is red on untouched production code. The panel is drawn once with the new tick at the old height. No work commit was made. The work branch `crew/519-drawn-frames` is at its base, `9ec60287`, which is also its last code commit.

## What happens

The draws of the panel on the clean code, as (tick, height): (0, 16), (0, 16), (1, 16), (1, 36).

The messages at the moment of the (1, 16) draw, as (revision, tick, panel height, pending):

- revision 3, tick 0, height 16, not pending, shown
- revision 4, tick 1, height 16, pending, refused by the app
- revision 5, tick 1, height 36, not pending, sent after the refusal

The (1, 16) draw comes after revision 5 is sent. No draw of tick 1 happens while revision 4 is refused and the correction is held. The app shows revision 5 directly. The visible panel then composes with tick 1 and is drawn before its own `LaunchedEffect` has grown it. The off-screen copy that measured the new height is a different instance, and it is never drawn.

The same four draws appear with the hold turned off, so the hold does not cause them.

So the test of `9ec60287` passes while the panel is drawn in its old box for one frame. The claim in the brief's goal ("never drawn in its old box") does not hold today. Seen on the desktop scene only. Not checked on a device.

## What I did

I wrote two variants. Neither is committed. Both patches are at the end and apply to `9ec60287`.

- strict: the brief as written. Every recorded draw is checked. Red on clean code.
- narrow: only the draws recorded up to the release of the hold are checked. Green on clean code. It does not see the frame above. It is a weaker assertion than the brief asks for, so I did not commit it.

Both add a `beforeSend` hook to `RecordingConnection` with a no-op default, hold the second tick 1 screen of the producer until the app has answered and one more frame is rendered, and record draws with `drawBehind`.

Two things had to differ from the brief's plan:

- The old height is taken from the last draw of tick 0, not from the document. With the break, the app shows the unmeasured document first and `startHeight` is 0, so a check against it passes with nothing to catch.
- The test waits for a tick 0 draw with a height above 0 before it changes the tick. Without that the reference could be 0 with the break.

## Commands

All with `LANG=C.UTF-8 LC_ALL=C.UTF-8`.

| Command | Code | Exit |
|---|---|---|
| `./gradlew :contract-tests:jvmTest --tests '*ConfirmedShow*'` | strict, clean | 1 |
| same | strict, break | 1 |
| same | narrow, clean | 0 |
| same | narrow, break | 1 |
| `./gradlew :contract-tests:jvmTest :contract-tests:detekt --continue` | strict, clean | 1 (13 tests, 1 failed) |
| same | narrow, clean | 0 |

On the last code commit, `9ec60287`, with a clean tree:

| Command | Exit |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1. The only failed test is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which the run rules allow |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

20 separate JVMs, three at a time, with `org.junit.runner.JUnitCore` on the Gradle test classpath and JVM arguments:

- narrow: 20 runs, 0 failures.
- strict: 20 runs, 20 failures, all with the same four draws.

## Red output

strict, clean code:

```
java.lang.AssertionError: draws: [PanelDraw(tick=0, height=16.0), PanelDraw(tick=0, height=16.0), PanelDraw(tick=1, height=16.0), PanelDraw(tick=1, height=36.0)]
    at ConfirmedShowContractTest.kt:177
```

The break was `return flushPendingOnStart` as the first line of `MeasureCollector.isConfirmed()`. It was undone by deleting that line.

strict, break:

```
java.lang.AssertionError: draws: [PanelDraw(tick=0, height=0.0), PanelDraw(tick=0, height=0.0), PanelDraw(tick=0, height=0.0), PanelDraw(tick=0, height=16.0), PanelDraw(tick=0, height=16.0), PanelDraw(tick=1, height=16.0), PanelDraw(tick=1, height=36.0), PanelDraw(tick=1, height=36.0)]
    at ConfirmedShowContractTest.kt:177
```

The strict variant is red with and without the break, so it cannot tell them apart.

narrow, break (held draws only):

```
java.lang.AssertionError: draws: [PanelDraw(tick=0, height=0.0), PanelDraw(tick=0, height=0.0), PanelDraw(tick=0, height=16.0), PanelDraw(tick=0, height=16.0), PanelDraw(tick=1, height=16.0), PanelDraw(tick=1, height=36.0)]
    at ConfirmedShowContractTest.kt:177
```

Held draws of a clean run of the narrow logic: (0, 16), (0, 16).

## Skipped

- The work commit: see Result.
- Anything that needs a device.

## Noticed and not changed

- With the break, the older `shownScreens()` assertion fails before a draw check placed after it, and `startHeight` is the height of the unmeasured document.

## Open questions

1. Is one frame at the old height, when a confirmed correction is first shown, a defect or accepted? Choice taken: I changed no production code (out of scope) and did not accept it in the test.
2. If it is accepted, should the narrow patch go into `9ec60287`? It catches the bot's case (old height drawn while the revision is refused or shown too early). Choice taken: not committed.

## Patch: narrow

```diff
diff --git a/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ConfirmedShowContractTest.kt b/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ConfirmedShowContractTest.kt
index 5a4f301..ecd29b0 100644
--- a/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ConfirmedShowContractTest.kt
+++ b/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ConfirmedShowContractTest.kt
@@ -12,6 +12,7 @@ import androidx.compose.runtime.remember
 import androidx.compose.runtime.setValue
 import androidx.compose.ui.ImageComposeScene
 import androidx.compose.ui.Modifier
+import androidx.compose.ui.draw.drawBehind
 import androidx.compose.ui.geometry.Rect
 import androidx.compose.ui.platform.testTag
 import androidx.compose.ui.semantics.SemanticsNode
@@ -38,6 +39,7 @@ import kotlin.test.assertNull
 import kotlin.test.assertTrue
 import kotlin.time.Duration.Companion.milliseconds
 import kotlin.time.Duration.Companion.seconds
+import kotlinx.coroutines.CompletableDeferred
 import kotlinx.coroutines.ExperimentalCoroutinesApi
 import kotlinx.coroutines.delay
 import kotlinx.coroutines.flow.filterNotNull
@@ -128,20 +130,37 @@ class ConfirmedShowContractTest {
         var ticks by mutableIntStateOf(value = 0)
         val producer = producer { PanelAboveFooter(tick = ticks) }
         lateinit var recording: RecordingConnection
+        val draws = mutableListOf<PanelDraw>()
+        val correction = CompletableDeferred<Unit>()
 
         // Act
+        var answeredWhileHeld = false
+        var heldDraws = emptyList<PanelDraw>()
         var settled = false
         var drawnPanel: Rect? = null
         var drawnFooter: Rect? = null
         var startHeight: Float? = null
         runProducerScreen(
             producer = producer,
-            bindings = growingPanelBindings(),
-            serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
+            bindings = growingPanelBindings(onDraw = draws::add),
+            serverSide = { connection ->
+                RecordingConnection(
+                    delegate = connection,
+                    beforeSend = { screen ->
+                        if (screen.tick() == "1" && recording.hasSentTick(tick = "1")) correction.await()
+                    },
+                ).also { recording = it }
+            },
         ) { scene ->
-            scene.renderUntil { recording.lastShown()?.tick() == "0" }
+            scene.renderUntil {
+                recording.lastShown()?.tick() == "0" && draws.any { draw -> draw.height > 0f }
+            }
             startHeight = recording.lastShown()?.panel()?.height
             ticks++
+            answeredWhileHeld = scene.renderUntil { recording.hasReplyToTick(tick = "1") }
+            scene.render().close()
+            heldDraws = draws.toList()
+            correction.complete(value = Unit)
             settled = scene.renderUntil { recording.lastShown()?.tick() == "1" && recording.isLastSentShown() }
             repeat(times = SETTLING_FRAMES) { scene.render().close() }
             drawnPanel = scene.boundsOf { node -> node.config.getOrNull(SemanticsProperties.TestTag) == PANEL_TAG }
@@ -151,8 +170,14 @@ class ConfirmedShowContractTest {
         }
 
         // Assert
+        assertTrue(actual = answeredWhileHeld)
         assertTrue(actual = settled)
         val first = assertNotNull(actual = startHeight)
+        val oldHeight = heldDraws.last { draw -> draw.tick == "0" }.height
+        assertTrue(
+            actual = heldDraws.none { draw -> draw.tick == "1" && draw.height == oldHeight },
+            message = "draws: $heldDraws",
+        )
         val shownWithNewTick = recording.shownScreens().filter { screen -> screen.tick() == "1" }
         assertTrue(actual = shownWithNewTick.none { screen -> screen.panel().height == first })
         val last = shownWithNewTick.last()
@@ -178,13 +203,19 @@ private fun PanelAboveFooter(tick: Int) {
     }
 }
 
+private data class PanelDraw(val tick: String, val height: Float)
+
 /** A panel that shows its slot and, once its value changed, grows from an effect. */
-private fun growingPanelBindings() = ComponentBindings {
+private fun growingPanelBindings(onDraw: (PanelDraw) -> Unit) = ComponentBindings {
     bind(PANEL) { placed ->
         val tick = placed.text(name = TICK_PARAM)
         var growth by remember { mutableStateOf(value = 0.dp) }
         LaunchedEffect(tick) { if (tick != "0") growth = GROWTH_DP.dp }
-        Column(modifier = Modifier.testTag(tag = PANEL_TAG)) {
+        Column(
+            modifier = Modifier
+                .testTag(tag = PANEL_TAG)
+                .drawBehind { onDraw(PanelDraw(tick = tick, height = size.height)) },
+        ) {
             placed.slot(name = CONTENT)()
             Spacer(modifier = Modifier.height(height = growth))
         }
@@ -200,6 +231,13 @@ private fun RecordingConnection.lastShown() = shownScreens().lastOrNull()
 
 private fun RecordingConnection.isLastSentShown() = screens.lastOrNull()?.revision == lastShown()?.revision
 
+private fun RecordingConnection.hasSentTick(tick: String) = screens.any { screen -> screen.tick() == tick }
+
+private fun RecordingConnection.hasReplyToTick(tick: String): Boolean {
+    val revisions = screens.filter { screen -> screen.tick() == tick }.map { screen -> screen.revision }
+    return applied.any { reply -> reply.revision in revisions }
+}
+
 private fun ProducerMessage.Screen.panel() =
     content.root.depthFirst().filterIsInstance<DocumentNode.Component>().single()
 
diff --git a/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/RecordingConnection.kt b/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/RecordingConnection.kt
index 7eddbe6..8bba1cc 100644
--- a/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/RecordingConnection.kt
+++ b/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/RecordingConnection.kt
@@ -22,10 +22,14 @@ internal sealed interface Exchange {
     data class AppliedReceived(override val revision: Long) : Exchange
 }
 
-/** Wraps the producer's end of a connection and records each screen it sends and each reply it receives. */
+/**
+ * Wraps the producer's end of a connection and records each screen it sends and each reply it receives. A screen is
+ * recorded and sent once [beforeSend] returns.
+ */
 internal class RecordingConnection(
     private val delegate: Connection,
     private val codec: MessageCodec = MessageCodec.json(),
+    private val beforeSend: suspend (ProducerMessage.Screen) -> Unit = {},
 ) : Connection by delegate {
     private val recorded = MutableStateFlow(value = emptyList<Exchange>())
     private val sentScreens = MutableStateFlow(value = emptyList<ProducerMessage.Screen>())
@@ -55,6 +59,7 @@ internal class RecordingConnection(
     override suspend fun send(frame: ByteArray) {
         val message = codec.decodeProducerMessage(frame = frame)
         if (message is ProducerMessage.Screen) {
+            beforeSend(message)
             record(exchange = Exchange.ScreenSent(revision = message.revision))
             sentScreens.update { screens -> screens + message }
         }
```

## Patch: strict

```diff
diff --git a/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ConfirmedShowContractTest.kt b/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ConfirmedShowContractTest.kt
index 5a4f301..340b75c 100644
--- a/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ConfirmedShowContractTest.kt
+++ b/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ConfirmedShowContractTest.kt
@@ -12,6 +12,7 @@ import androidx.compose.runtime.remember
 import androidx.compose.runtime.setValue
 import androidx.compose.ui.ImageComposeScene
 import androidx.compose.ui.Modifier
+import androidx.compose.ui.draw.drawBehind
 import androidx.compose.ui.geometry.Rect
 import androidx.compose.ui.platform.testTag
 import androidx.compose.ui.semantics.SemanticsNode
@@ -38,6 +39,7 @@ import kotlin.test.assertNull
 import kotlin.test.assertTrue
 import kotlin.time.Duration.Companion.milliseconds
 import kotlin.time.Duration.Companion.seconds
+import kotlinx.coroutines.CompletableDeferred
 import kotlinx.coroutines.ExperimentalCoroutinesApi
 import kotlinx.coroutines.delay
 import kotlinx.coroutines.flow.filterNotNull
@@ -128,20 +130,35 @@ class ConfirmedShowContractTest {
         var ticks by mutableIntStateOf(value = 0)
         val producer = producer { PanelAboveFooter(tick = ticks) }
         lateinit var recording: RecordingConnection
+        val draws = mutableListOf<PanelDraw>()
+        val correction = CompletableDeferred<Unit>()
 
         // Act
+        var answeredWhileHeld = false
         var settled = false
         var drawnPanel: Rect? = null
         var drawnFooter: Rect? = null
         var startHeight: Float? = null
         runProducerScreen(
             producer = producer,
-            bindings = growingPanelBindings(),
-            serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
+            bindings = growingPanelBindings(onDraw = draws::add),
+            serverSide = { connection ->
+                RecordingConnection(
+                    delegate = connection,
+                    beforeSend = { screen ->
+                        if (screen.tick() == "1" && recording.hasSentTick(tick = "1")) correction.await()
+                    },
+                ).also { recording = it }
+            },
         ) { scene ->
-            scene.renderUntil { recording.lastShown()?.tick() == "0" }
+            scene.renderUntil {
+                recording.lastShown()?.tick() == "0" && draws.any { draw -> draw.height > 0f }
+            }
             startHeight = recording.lastShown()?.panel()?.height
             ticks++
+            answeredWhileHeld = scene.renderUntil { recording.hasReplyToTick(tick = "1") }
+            scene.render().close()
+            correction.complete(value = Unit)
             settled = scene.renderUntil { recording.lastShown()?.tick() == "1" && recording.isLastSentShown() }
             repeat(times = SETTLING_FRAMES) { scene.render().close() }
             drawnPanel = scene.boundsOf { node -> node.config.getOrNull(SemanticsProperties.TestTag) == PANEL_TAG }
@@ -151,8 +168,13 @@ class ConfirmedShowContractTest {
         }
 
         // Assert
+        assertTrue(actual = answeredWhileHeld)
         assertTrue(actual = settled)
         val first = assertNotNull(actual = startHeight)
+        val newTickDraws = draws.filter { draw -> draw.tick == "1" }
+        assertTrue(actual = newTickDraws.isNotEmpty())
+        val oldHeight = draws.last { draw -> draw.tick == "0" }.height
+        assertTrue(actual = newTickDraws.none { draw -> draw.height == oldHeight }, message = "draws: $draws")
         val shownWithNewTick = recording.shownScreens().filter { screen -> screen.tick() == "1" }
         assertTrue(actual = shownWithNewTick.none { screen -> screen.panel().height == first })
         val last = shownWithNewTick.last()
@@ -178,13 +200,19 @@ private fun PanelAboveFooter(tick: Int) {
     }
 }
 
+private data class PanelDraw(val tick: String, val height: Float)
+
 /** A panel that shows its slot and, once its value changed, grows from an effect. */
-private fun growingPanelBindings() = ComponentBindings {
+private fun growingPanelBindings(onDraw: (PanelDraw) -> Unit) = ComponentBindings {
     bind(PANEL) { placed ->
         val tick = placed.text(name = TICK_PARAM)
         var growth by remember { mutableStateOf(value = 0.dp) }
         LaunchedEffect(tick) { if (tick != "0") growth = GROWTH_DP.dp }
-        Column(modifier = Modifier.testTag(tag = PANEL_TAG)) {
+        Column(
+            modifier = Modifier
+                .testTag(tag = PANEL_TAG)
+                .drawBehind { onDraw(PanelDraw(tick = tick, height = size.height)) },
+        ) {
             placed.slot(name = CONTENT)()
             Spacer(modifier = Modifier.height(height = growth))
         }
@@ -200,6 +228,13 @@ private fun RecordingConnection.lastShown() = shownScreens().lastOrNull()
 
 private fun RecordingConnection.isLastSentShown() = screens.lastOrNull()?.revision == lastShown()?.revision
 
+private fun RecordingConnection.hasSentTick(tick: String) = screens.any { screen -> screen.tick() == tick }
+
+private fun RecordingConnection.hasReplyToTick(tick: String): Boolean {
+    val revisions = screens.filter { screen -> screen.tick() == tick }.map { screen -> screen.revision }
+    return applied.any { reply -> reply.revision in revisions }
+}
+
 private fun ProducerMessage.Screen.panel() =
     content.root.depthFirst().filterIsInstance<DocumentNode.Component>().single()
 
diff --git a/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/RecordingConnection.kt b/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/RecordingConnection.kt
index 7eddbe6..8bba1cc 100644
--- a/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/RecordingConnection.kt
+++ b/contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/RecordingConnection.kt
@@ -22,10 +22,14 @@ internal sealed interface Exchange {
     data class AppliedReceived(override val revision: Long) : Exchange
 }
 
-/** Wraps the producer's end of a connection and records each screen it sends and each reply it receives. */
+/**
+ * Wraps the producer's end of a connection and records each screen it sends and each reply it receives. A screen is
+ * recorded and sent once [beforeSend] returns.
+ */
 internal class RecordingConnection(
     private val delegate: Connection,
     private val codec: MessageCodec = MessageCodec.json(),
+    private val beforeSend: suspend (ProducerMessage.Screen) -> Unit = {},
 ) : Connection by delegate {
     private val recorded = MutableStateFlow(value = emptyList<Exchange>())
     private val sentScreens = MutableStateFlow(value = emptyList<ProducerMessage.Screen>())
@@ -55,6 +59,7 @@ internal class RecordingConnection(
     override suspend fun send(frame: ByteArray) {
         val message = codec.decodeProducerMessage(frame = frame)
         if (message is ProducerMessage.Screen) {
+            beforeSend(message)
             record(exchange = Exchange.ScreenSent(revision = message.revision))
             sentScreens.update { screens -> screens + message }
         }
```
