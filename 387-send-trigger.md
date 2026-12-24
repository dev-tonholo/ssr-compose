Crew role: worker · Dispatched by: engineering-manager · Item: #387 (the consumer part of T126, with the `Trigger` part of T068)

# Goal and why

A tap on a server node with a remote click reaches one composition local, and nobody listens. After this brief the screen's session sends `Trigger` for it. With the producer part this finishes the way of a tap.

# Size and reason

Medium, about 300 changed lines, most of them tests. The order and the bound of what is sent matter.

# Skills

`build-and-verify`. `system-architecture` before you write code.

# Facts and decisions

Base: commit fde11232, the head of `crew/base-387-send` on origin. It is the sending change of #343 with the drawing part of #387 on top. Branch: `feat/387/send-trigger`. It does not need the producer part. The base must hold two things. Check first and stop if one is missing:

- `perf/343/send-off-main`: `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/MessageSender.kt` exists.
- `feat/387/draw-remote-click`: `git grep -n LocalRemoteClick consumer/src/commonMain` finds lines.

Paths below start at `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/`.

- `internal/document/RemoteClick.kt` (name from the drawing brief, the code wins): `internal val LocalRemoteClick = staticCompositionLocalOf<(ActionId) -> Unit> { {} }`.
- `internal/session/MessageSender.kt`: `suspend fun send(message: ConsumerMessage)` returns once the message left. One sender for each conversation, so the order of messages is the order of calls.
- `internal/session/ConsumerSession.kt`: `retries` and `unreadableReports` are channels of the session (line 102 on `main`). `onAccepted()` starts each sending loop with `scope.launchSending { ... }`. UI calls such as `reportHandled` are `@MainThread` and do not suspend.
- `SsrScreen.kt`: `ScreenReports` carries the callbacks to the session. `TimedSsrScreen` builds it once for each session. `ShownScreen` calls `DrawnDocument` for the shown document. The off-screen tree (`PendingHost`) is never touched by the user.
- `core/.../message/ConsumerMessage.kt:47`: `Trigger(action: ActionId, arguments: List<DataValue>)`.

Decisions:

- `ConsumerSession.trigger(action: ActionId)`, `@MainThread`. It accepts a tap only when `state.value` is `SessionState.Showing`. A tap while a newer document is pending still counts: the user sees the shown one.
- Waiting taps sit in a `Channel<ActionId>(capacity = 32)`. A send that is slow must not collect taps without a bound. When it is full, `trySend` fails and the newest tap is lost. 32 is a named constant.
- `onAccepted()` first empties the channel, so that no tap of an ended conversation is sent in a new one, then starts one loop that does `sender.send(ConsumerMessage.Trigger(action = taps.receive(), arguments = emptyList()))`.
- `ScreenReports` gets `val onRemoteClick: (ActionId) -> Unit = {}`, given `session::trigger`. `ShownScreen` provides `LocalRemoteClick` with it around `DrawnDocument`. Slot content gets it too, because composition locals reach it.
- Nothing is shown or greyed out while a tap is on its way. No retry. No change to `ReportQueue`: a tap is not a report and has no pacing.
- `placed.callback` is not part of this brief.

# Files to change

- change `internal/session/ConsumerSession.kt`
- change `SsrScreen.kt`
- change `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/` (add `ConsumerSessionTriggerTest.kt`)
- add `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreenRemoteClickTest.kt`
- the texts under "What could go stale"

# Exact text or example

Session tests use `acceptedHarness()` and `deliverScreen` (`commonTest/.../session/Harness.kt`), and `connection.messagesAfterIntroduction()` (`FakeConnection.kt`). To hold a send, use `connection.beforeSend`, as `ConsumerSessionMainThreadTest.kt` does.

The screen test uses `runSsrScreen(connection)` and `awaitText` (`jvmTest/.../testing/DesktopSsrScreen.kt`), delivers an accepted answer and a `Screen` whose `Box` has `Click.Remote(action = ActionId("c1"))`, taps the middle of the box with `scene.sendPointerEvent` (press, then release), and looks for `Trigger(ActionId("c1"), emptyList())` among the sent messages.

# Commands

```
./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt
./gradlew :consumer:compileAndroidDeviceTest
./gradlew build -x functionalTest --continue --configuration-cache
python3 .ai/scripts/check-links.py
python3 .ai/scripts/sync-agents.py --check
```

# Done

| Test | Break that must make it fail |
|---|---|
| given a shown screen, when an action is triggered, then a Trigger with no arguments is sent | do not start the sending loop |
| given two taps, when the first is slow to leave, then they leave in order | start a coroutine for each tap |
| given a send that is stuck, when 40 taps arrive, then at most 33 are sent | use `Channel.UNLIMITED` |
| given a screen that shows a problem, when an action is triggered, then nothing is sent | leave out the state check |
| given a tap waiting when the conversation ends, when the app is introduced again, then it is not sent | do not empty the channel |
| given a shown screen with a remote click, when the user taps it, then the Trigger is sent | do not provide `LocalRemoteClick` |

One commit: `feat(consumer): send a trigger when a remote click is tapped`. The full check passes, except the one test `common.md` names. You have no device, so say that nobody tapped on one.

# What could go stale

- `specs/001-consumer-catalog-bridge/contracts/messages.md`: the `Trigger` row (line 17) and line 61 say what is built. Look at what the producer of your base does and write only that. If it ignores `Trigger`, write that the consumer sends it and the producer does not act on it yet.
- KDoc of `ConsumerSession` and of `LocalRemoteClick`.
- `consumer-api.md`, if it says that a tap on server content does nothing.
- Do not tick T068 or T126.

# Out of scope

The producer, `ReportQueue.kt`, `MessageSender.kt`, `DrawnDocument.kt`, `Click.Local`, `Switched`, `PlacedComponentScope.kt`.

# When stuck

If a test that counts recompositions or layouts under `consumer/src/jvmTest` fails, report it and do not change its numbers.

# Report

As `common.md` says, on `crew/report-387-send-trigger`.
