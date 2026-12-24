PASS

Review of `feat/387/send-trigger`, head `954c51b8`, base `fde11232` (one commit). No critical, major or medium finding. Nobody tapped on a device or an emulator.

## Findings

All are minor or nits and do not block.

1. Minor, `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSession.kt:295`. A tap that waits when the screen turns into a problem stays in the queue. A retry on the same conversation then sends it after the second `OpenScreen`. Case: a send is held, taps `a1` and `a2`, `ScreenUnavailable`, `retry()`, send released. Probe output: `[OpenScreen, Trigger, ScreenApplied, OpenScreen, Trigger] [a1, a2]`. It needs a slow send, the producer ignores `Trigger` today, and the item brief asks to empty the queue only in `onAccepted()`. The worker's report names it. Suggestion for a later item (T067): decide whether `answerRetries()` also calls `taps.clear()`, because an action ID may mean something else on the new screen.
2. Nit, `specs/001-consumer-catalog-bridge/contracts/messages.md:61`. "sends `Trigger` for a tap" has no exception. The code drops a tap when 32 already wait, when no screen is shown, and when the conversation ends first. The KDoc of `trigger` says so. Fix, if wanted: add one sentence to the contract.
3. Nit, `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSessionTriggerTest.kt:81`. The break in the item brief for the order test ("a coroutine for each tap") leaves it green, because `MessageSender` keeps the order. Only the 40 taps test fails (`Sent 40 taps`). The order test does fail when a tap is lost (capacity 1). No change needed.

## The points to look at first

1. Threads. 200 rounds with a one-thread main dispatcher, `Dispatchers.Default` for decoding and 32 taps each: all sent once and in order. A tap the loop holds when the conversation ends is cancelled with the loop, and `coroutineScope` waits for the loop before the next conversation starts.
2. Ended conversation. Probe with a held send and taps before the end, after the end and before it is noticed, inside `close()` (state still `Showing`), on the problem and while connecting: the second connection got no `Trigger`.
3. Bound. 1000 taps behind a held send: 33 sent, `a0` to `a32`. `add` uses `trySend`, which never suspends.
4. `endingOf`. The body is the same as on the base, with the receiver and the channel passed in. A report for a revision that is no longer held still waits again. Read only, no probe.
5. Recomposition. Composed library bodies for two documents that differ in one text, 20 and 40 rows: head 30 and 30 (31 and 31 with remote clicks), base 28 and 28 (29 and 29). The two extra bodies do not grow with the rows. The same probe with a new click function on each revision gave 165 and 305, so it does see that fault.
6. Cost. A tap is one state read and one `trySend`. A screen without a click never reads `LocalRemoteClick`; it gets one provider around the shown document. Read only, no timing.
7. Texts. `messages.md` and `T125-app-components.md` match the code, except nit 2. `docs/limitations.md` still says rightly that the producer ignores `Trigger`. `consumer-api.md` says nothing about clicks.

## The checks

1. Item brief: each decision and each file is done. The differences (`WaitingTaps.kt`, `endingOf`, `rememberScreenReports`, one line in the T125 design) are explained in the worker's report and stay in scope. The KDoc of `LocalRemoteClick` is unchanged and still true.
2. Callers and readers: `ScreenReports` has a default for the new callback, so other callers are unchanged. There is no `movableContent`, and the off-screen tree keeps the default that does nothing.
3. Probes: listed above, all removed.
4. Breaks, each run on the trigger and click tests and then undone:

| Break | What failed |
|---|---|
| no sending loop | 6 tests |
| a coroutine for each tap | 40 taps: `Sent 40 taps` |
| `Channel.UNLIMITED` | 40 taps: `Sent 40 taps` |
| capacity 1 | order test |
| no state check | problem screen test |
| no `clear()` | ended conversation test |
| `LocalRemoteClick` given `{}` | both screen tests |

5. One commit, so the head is the only one to check.
6. One line commit message, no trailer. No `!!`, wildcard import, `synchronized` or `java.util.concurrent` in the change. Comments are KDoc.
7. Searched `specs/`, `docs/` and `README.md` for `Trigger`, click and `endingOf`. Nothing else is made wrong.

## Commands on `954c51b8`

`mirror.init.gradle` is an init script outside the repository that points Maven Central at its Google mirror.

| Command | Exit |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, an artifact download from Maven Central failed |
| the same with `--init-script mirror.init.gradle` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (expected as root) |
| `./gradlew --init-script mirror.init.gradle :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :consumer:compileAndroidDeviceTest` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

Skipped: anything that needs a device.

## Open questions

1. Should waiting taps be dropped on a retry in the same conversation (finding 1)? Choice taken: not blocking, because the item brief decides where the queue is emptied.
