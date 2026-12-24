Crew role: worker · Dispatched by: engineering-manager · Item: #343 (send the app's messages off the main thread)

# Goal and why

SC-017 says that an update which changes one row of a 1,000-row screen may take 8 ms (median) of the app's main thread on the slow reference phone. With the open pull request for this item the median is 8.67 ms. The trace of one update shows seven wake-ups of the main thread. Two groups of them need not be there:

- 0.6 to 0.7 ms: the bench app counts the bytes of each frame on the main thread. That is the measuring tool, not the library, and it makes every figure too high.
- about 0.45 ms: after the acknowledgement was encoded on another thread, the main thread wakes up again only to call `connection.send` and to note that the message left.

After this change both are gone.

# Size

Medium: two small classes of the bench app and the session's sending. The code is short. The order of the messages is part of the contract, so the proof matters more than the code. About 350 changed lines, never more than 700.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code. Follow the coroutine rules in `common.md`.

# Base

`main`. Your prompt names the exact commit. Your branch: `perf/343/send-off-main`.

# Part 1: the counter of the bench app

`samples/app/src/bench/kotlin/dev/tonholo/ssrcompose/samples/app/harness/CountingConnection.kt`. Today `WireCounters` holds four plain numbers and does each update and each read in `withContext(owner)`, with the main dispatcher as `owner`.

Make it hold one `MutableStateFlow<WireTotals>` for received frames and one for sent frames, changed with `update { }`. One immutable `WireTotals` holds frames and bytes, so a read still never sees a frame without its bytes. No dispatcher, no `suspend`:

- `val received: WireTotals` and `val sent: WireTotals`, read from the flows
- `fun onReceived(frame: ByteArray)` and `fun onSent(frame: ByteArray)`

Change the callers: `CountingConnection` in the same file, `BenchmarkRun.kt` and the tests in `samples/app/src/bench/test/kotlin/dev/tonholo/ssrcompose/samples/app/harness/CountingConnectionTest.kt`. The test "given counters owned by a dispatcher, when read from elsewhere, then the read waits for the owner" describes the old way: remove it with its `FakeQueueDispatcher`. New test: "given frames counted by many coroutines at once, when read, then none is lost", with 8 coroutines on `Dispatchers.Default` that count 10,000 frames each. Break: write `value = value + frame` in place of `update`.

# Part 2: the session sends off the main thread

`<session>` is `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/`.

## How it is today

- The session's state lives on the main thread (ADR 0040). Frames are taken, decoded and reconciled in `decodingContext`.
- `ConsumerSession.kt` calls `connection.send` in five places, all on the main thread: the introduction (line 230), a font change (line 294), a report or an acknowledgement (line 300), `OpenScreen` (line 309), `DeviceChanged` (line 320). Only reports and acknowledgements are encoded in `decodingContext`, by `encodeReport` (line 394). A viewport is encoded in place, because two messages that hop between threads on their own could change their order.
- `ReportQueue.sendPaced` sends one message after the other and waits for each. `QueueProgress.settlingAfter` notes when it left. Then the loop waits for something new.

## What to build

1. A new internal class in its own file `<session>MessageSender.kt`. It sends the messages of one conversation one at a time, in the order they were given to it:

   ```kotlin
   /**
    * Sends the messages of one conversation over [connection], one at a time and in the order [send] was called.
    * They are encoded and sent where [run] was called.
    */
   internal class MessageSender(private val connection: Connection, private val codec: MessageCodec) {
       private val queued = Channel<QueuedMessage>()

       /** Returns once [message] has left. */
       suspend fun send(message: ConsumerMessage) {
           val left = CompletableDeferred<Unit>()
           queued.send(element = QueuedMessage(message = message, left = left))
           left.await()
       }

       /** Sends what [send] is given, until cancelled. */
       suspend fun run(): Nothing {
           while (true) {
               val next = queued.receive()
               connection.send(frame = codec.encode(message = next.message))
               next.left.complete(value = Unit)
           }
       }
   }
   ```

   This is a sketch. Keep its behaviour, improve its form when you see how.

2. `Conversation` in `ConsumerSession.kt` has one `MessageSender`. `talk()` sends the introduction in `decodingContext` and waits for it, then starts the sender in `decodingContext` with `scope.launchSending`, then takes frames as today. Every other `connection.send(frame = codec.encode(message = x))` becomes `sender.send(message = x)`. `encodeReport` goes away. `launchSending` keeps its rule: a send that the connection cancels while the conversation goes on ends the conversation as a failure.

3. The acknowledgement does not make the main thread wait for it. `ReportQueue.sendPaced` gets a parameter `waitingContext: CoroutineContext = EmptyCoroutineContext`, and `SessionDocuments.sendReports` passes one on, with the same default. The session gives `decodingContext`. In `sendPaced`, `sendAcknowledgement` becomes a child coroutine, `launch(context = waitingContext, start = CoroutineStart.UNDISPATCHED)`: it runs on the queue's thread until the message is handed over, so the order of the messages is the order of the calls, and it goes on in `waitingContext` once the message left. There it settles the progress and ends. The queue's own thread goes to sleep at once and is not woken up for it.

4. Nothing is chosen before the message ahead of it has left, as today. So when something new waits while an acknowledgement is still leaving, the loop first waits for that job, and then looks again at what is waiting, because it may have been dropped meanwhile. Reports and viewports keep waiting for their own send, since the pacer notes the time after it.

5. `QueueProgress.settle` can now be called from another thread. `settled` is a `MutableStateFlow` and `update` is atomic, so only its KDoc and its annotation change (`@AnyThread` from `androidx.annotation` on `settle`, which the owner allowed with ADR 0040). Everything else of the class stays on the main thread. Check that nothing else is touched off the main thread.

## Facts

- `Main.immediate` runs a resumed coroutine in place when it is on the main thread already. So `acknowledge()` wakes the loop of `sendPaced` inside the same call, and the acknowledgement is handed over there.
- A rendezvous `Channel` completes `send` without suspending when the receiver already waits, and keeps waiting senders in order.
- A sender that fails cancels the scope of the conversation, and with it everyone who waits in `MessageSender.send`.
- `decodingContext` is `Dispatchers.Default` in production, a dispatcher of the test scheduler in most tests, `HeldDispatcher` in tests that go step by step.
- Producers see no difference: the same messages in the same order.

# Tests

Tests first. Each new test must fail under its break. The other tests of the session, the queue and the contract tests stay as they are, with one exception named below. If another one fails, the code is wrong, not the test: say so in the report before you touch it.

| Where | Test | Break |
|---|---|---|
| new `MessageSenderTest` in `commonTest` | given a message that is slow to leave, when a second is given, then it leaves after the first | Start a coroutine for each message in `run` |
| same | given a message on its way, when it has not left, then the one who gave it still waits | Take out `left.await()` |
| `ReportQueueTest` | given an acknowledgement still leaving, when a size comes, then its report starts only after it left | Do not wait for the job |
| same | given an acknowledgement still leaving, when the size behind it is dropped, then nothing follows | Do not look again after the wait |
| `ConsumerSessionMainThreadTest` | the first test now expects the thread of `connection.send` to be the decoding thread, also for the introduction. All else in it stays | Call `connection.send` from the main context |
| same | given an acknowledgement on its way, when it has left, then the main thread is not woken | Give the queue `EmptyCoroutineContext` |

For the last one use `HeldDispatcher` as the main context: hold the send with `connection.beforeSend`, let the screen be handled, then `hold()` the main dispatcher, let the send go on, and check that the acknowledgement was sent and that `releaseNext()` returns `false`.

# Texts to change

- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/connection/Connection.kt`: one line of KDoc on `send`: the app calls it off the main thread, one frame at a time. `incoming` has such a line already.
- KDoc of `ConsumerSession` (lines 61 and 62), `ReportQueue` and `QueueProgress`, only where they are no longer true.
- `docs/adr/0040-the-consumer-session-is-main-thread-only.md`: the paragraph "Amended on 2026-12-23 for #343" gets one or two sentences: the session also encodes and sends there, one message at a time and in the order they were given, and the main thread does not wake up when an acknowledgement has left. What is sent, and when, is still decided on the main thread.
- Nothing else. No figures: they come from the phone, later.

# Commits

1. `perf(samples): count the bench app's bytes off the main thread`
2. `perf(consumer): send messages off the main thread`
3. `perf(consumer): let the main thread sleep while an acknowledgement leaves`

Texts go with the commit that makes them true. Each commit is green alone.

# Commands

- Part 1: `./gradlew -p samples/app check`. It needs no device.
- Part 2: `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :core:check :contract-tests:check` on each commit, and `./gradlew :consumer:compileAndroidDeviceTest` once, since device tests use `beforeSend`.
- The full check of the common rules on the last commit.
- Run `ConsumerSessionMainThreadTest`, `ReportQueueTest` and `MessageSenderTest` 50 times in a loop once and say how often they failed.

# Done

- `connection.send` is called in one place besides the introduction, and never on the main thread.
- The table above was red under each break, with the assertion that failed in the report.
- No test but the one named was changed in what it expects.

# Out of scope

How frames are taken, decoded and reconciled (`decode`, `onScreen`, `firstProblem`), `HandledEffect`, `PlacedNodes.kt`, `DocumentReconciler.kt` (an open pull request changes these three), the producer, the contract's rules, `measurements.md`, `tasks.md`, measuring time.

# When stuck

If the order of two messages changes in any existing test, stop there: write in the report which test, which order it saw, and what you think causes it. Do not change the test.

# Report

As in `common.md`. Add the list of the five places that sent a frame, each with how it sends now.
