Crew role: worker · Dispatched by: engineering-manager · Item: #384 (the consumer session half of T127)

# Goal and why

The consumer can draw a chosen variant, but nothing in an app gives it a place to keep the choice, and the server never hears. After this brief `SsrScreen` keeps the choices of each conversation and sends `Switched`, and the last choice of each switcher always reaches the server.

# Size and reason

Medium, about 300 changed lines, most of them tests.

# Skills

`build-and-verify`. `system-architecture` before you write code.

# Facts and decisions

Base: commit 4c5e71ee, the head of `crew/base-384-send` on origin. It is the sending change of #343 (the coming `main`) with the drawing of remote clicks, the trigger sending and the drawing of switchers on top, all from other branches. Your work is the one commit after it. Branch: `feat/384/send-switched`. It must hold both, check first and stop if one is missing:

- the drawing: `git grep -n "class SwitcherChoices" consumer/src/commonMain`
- the trigger sending: `git grep -n "fun trigger" consumer/src/commonMain`

Paths below start at `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/`.

- `internal/document/SwitcherChoices.kt` (names from the drawing brief, the code wins): `variantOf(node)`, `choose(switcher, variant)`, `keepOnly(switchers)`, `LocalSwitcherChoices`, `LocalSwitched: (switcher: Int, variant: Int) -> Unit`.
- `internal/session/ConsumerSession.kt`: `trigger(action)` and its channel show how a tap reaches the sending loop. Each loop is started in `onAccepted()` with `scope.launchSending`, and sends with `sender.send(message)`, which returns once the message left.
- `internal/session/WaitingTaps.kt` holds the taps that wait to leave (`add`, `clear`, `sendWith`). Write `PendingSwitches` in the same shape, so that `ConsumerSession` only gets one field, one public function and one loop. `ConsumerSession` is at the detekt limit for functions, so a helper goes into its own file and not into the class.
- `internal/document/SwitcherRaising.kt` walks the document in composition to see if it holds a switcher. The document is reconciled off the main thread and its results are kept in `AppliedDocument`. If you put the switcher ids there, leave `SwitcherRaising.kt` as it is: a review of that file is running.
- `internal/session/SessionDocuments.kt`: `replace(next)` publishes each new shown document or problem, and `confirm(revision)` promotes a pending one.
- `SsrScreen.kt`: `ScreenReports` carries callbacks; `ShownScreen` provides `LocalRemoteClick` around `DrawnDocument`.
- Rule 4a of `contracts/messages.md`: the producer "always ends on the variant the device shows". So the consumer may merge two choices of one switcher, but must never lose the last one.

Decisions:

- The session owns one `SwitcherChoices` and provides it with `LocalSwitcherChoices` and `LocalSwitched` around `DrawnDocument` in `ShownScreen`.
- A choice not yet sent waits in an ordered map from switcher id to variant, with a conflated channel to wake the loop. A newer choice of the same switcher replaces the waiting one. No limit on the map is needed beyond the switchers of the shown document. Never use a bounded channel that drops.
- A choice made while the state is not `Showing` is ignored.
- `onAccepted()` clears the choices and the waiting map: a new conversation is a new screen on the server, and its ids may repeat old ones.
- When a document becomes the shown one, by `replace` or `confirm`, `keepOnly` its switcher ids, and drop waiting choices of others. A pending document drops nothing. Find switcher ids at every depth with an explicit stack, and only if the document before or after holds a switcher. Put them in `AppliedDocument` if that avoids a second walk.
- A problem on screen leaves the choices. The next shown document prunes them.
- The order between `Switched` and `Trigger` is not defined. Do not add one.

# Files to change

- change `internal/session/ConsumerSession.kt`, `SsrScreen.kt`, `internal/session/SessionDocuments.kt`
- add `internal/session/PendingSwitches.kt`
- add `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSessionSwitchTest.kt`
- add `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreenSwitcherTest.kt`
- the texts under "What could go stale"

# Exact text or example

Session tests use `acceptedHarness()`, `deliverScreen`, `connection.messagesAfterIntroduction()` and `connection.beforeSend` (to hold a send). The screen test uses `runSsrScreen` and `awaitText` (`jvmTest/.../testing/DesktopSsrScreen.kt`): deliver a screen with a switcher whose two variants are texts with `Click.Local`, tap, see the other text at once, then see `Switched(switcher, 1)` among the sent messages. Then deliver a new revision that still says `selected = 0` and see that the second text stays.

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
| given a shown switcher, when a variant is chosen, then `Switched` is sent | do not start the loop |
| given a stuck send, when one switcher changes twice, then the last value is sent after it | keep the first waiting value |
| given a stuck send, when 100 switchers change, then all 100 are sent | a channel of 32 that drops |
| given a screen with a problem, when a choice is made, then nothing is sent | no state check |
| given a choice, when the app is introduced again, then the new screen shows its own `selected` | do not clear on accept |
| given a choice, when a shown document no longer has the switcher, then it is forgotten | never prune |
| given a choice, when a pending document lacks the switcher, then the shown one keeps the choice | prune on a pending document |
| given `SsrScreen`, when a local click is tapped, then the variant shows and `Switched` is sent | do not provide the choices |

One commit: `feat(consumer): send the variant the user switched to`.

# What could go stale

`contracts/messages.md` line 18 and line 61: the consumer switches and sends now; say what the producer of your base does. KDoc of `ConsumerSession`. Do not tick T127.

# Out of scope

The producer, `DrawnDocument.kt`, `PlacedNodes.kt`, `ReportQueue.kt`, `MessageSender.kt`, saving choices across a process death.

The device tests in `consumer/src/androidDeviceTest` cannot run here. Search them for an expectation your change makes false, and name it in the report.

# When stuck

If a recomposition count test fails, report it and do not change its numbers.

# Report

As `common.md` says, on `crew/report-384-send-switched`.
