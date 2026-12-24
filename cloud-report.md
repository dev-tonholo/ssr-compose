# #387, sending a trigger

DONE

Last code commit: `954c51b8 feat(consumer): send a trigger when a remote click is tapped` (signed, `G`), on `feat/387/send-trigger`, on top of `fde11232`. Nothing was pushed and no report branch was made. Nobody tapped on a device or an emulator.

## What I did

- `ConsumerSession.trigger(action)` accepts a tap only while the state is `Showing`.
- `onAccepted()` first empties the waiting taps, then starts one sending loop.
- Waiting taps sit in a channel of 32 (`WAITING_TAPS_LIMIT`). The newest tap is lost when it is full.
- `ScreenReports.onRemoteClick` is given `session::trigger`, and `ShownScreen` provides `LocalRemoteClick` around `DrawnDocument`.
- `contracts/messages.md`: the `Trigger` row and the `click` paragraph now say the consumer sends it for a remote click and the producer does not act on it yet.

## Differences from the brief

Detekt forced these (`:consumer:detekt` failed on the first try; that log was overwritten by the next run, so there is no file for it).

| Detekt finding | What I did |
|---|---|
| `ConsumerSession` 12 functions, limit 11 | moved `endingOf` out of the class, as a private extension of `SessionDocuments` |
| `Conversation` 13 functions, limit 11 | the channel, `clear()` and the loop are in a new `internal/session/WaitingTaps.kt` |
| `TimedSsrScreen` 61 lines, limit 60 | extracted `rememberScreenReports` |
| one KDoc line too long | rewrapped |

Because `endingOf` moved, I also changed one line in `design/T125-app-components.md` that named `ConsumerSession.endingOf`. That folder belongs to the system-architect.

The sending loop runs in `decodingContext`, like the sender, so the main thread is not woken after each tap leaves. The brief does not say where it runs, and no test fails without this.

Skipped: the KDoc of `LocalRemoteClick`, because another worker owns `internal/document/`. Its text is still true.

Left alone, still true on this base: `consumer-api.md`, `producer-api.md`, `README.md`, `docs/limitations.md`. T068 and T126 are not ticked.

## Red before the code

Run against a `trigger` that did nothing: `lbuild.sh :consumer:jvmTest --tests '*ConsumerSessionTriggerTest' --tests '*SsrScreenRemoteClickTest'`, exit 1, `8 tests completed, 6 failed`. Result files are in `.crew-out/red-xml/`.

| Test | Failure |
|---|---|
| shown screen, action triggered | expected `[Trigger(a1, [])]` but was `[]` |
| newer pending screen, shown one tapped | expected `[Trigger(a1, [])]` but was `[]` |
| two taps, first slow | expected `[a1, a2, a3]` but was `[]` |
| stuck send, 40 taps | `Sent 0 taps` |
| screen with a remote click, user taps | expected `[Trigger(c1, [])]` but was `[]` |
| remote click in a slot, user taps | expected `[Trigger(c1, [])]` but was `[]` |

The problem-screen test and the ended-conversation test passed against the empty `trigger`, since they expect nothing to be sent. Their only red evidence is breaks 4 and 5.

## Breaks

Each was applied to the committed code, run, undone, and `git diff` was empty after each. Logs are `.crew-out/break-*.log`, the script is `.crew-out/breaks.py`. Each run exited 1. They ran before the last amend, which only changed the body of `clear()`.

| Break | Failed | Assertion |
|---|---|---|
| 1, no sending loop | 6 tests | expected the triggers, was `[]` |
| 2a, a coroutine for each tap, through the shared sender | only the 40-taps test | `Sent 40 taps`. The order test stayed green |
| 2b, a coroutine for each tap that sends on the connection itself | order test and 40-taps test | expected `[a1, a2, a3]` but was `[a2, a3, a1]` |
| 3, `Channel.UNLIMITED` | 40-taps test | `Sent 40 taps` |
| 3b, extra, drop the oldest | 40-taps test | the first taps were expected, later ones were sent |
| 4, no state check | problem-screen test | expected `[]` but was `[Trigger(a1, [])]` |
| 4b, extra, refuse taps while a screen is pending | pending test | expected `[Trigger(a1, [])]` but was `[]` |
| 5, do not empty the channel | ended-conversation test | expected `[]` but was `[Trigger(a2, [])]` |
| 6, no `LocalRemoteClick` | both screen tests | expected `[Trigger(c1, [])]` but was `[]` |

Two tests are beyond the table: the pending one covers "a tap while a newer document is pending still counts", and the slot one covers "slot content gets it too".

## Commands on the last commit, `954c51b8`

| Command | Exit | Output |
|---|---|---|
| `lbuild.sh :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :consumer:compileAndroidDeviceTest --rerun-tasks` | 0 | `.crew-out/final.log` |
| `lbuild.sh build -x functionalTest --continue --configuration-cache` | 0 | `.crew-out/full.log` |
| `python3 .ai/scripts/check-links.py` | 0 | `.crew-out/links.log` |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | `.crew-out/sync.log` |

No test failed. The new tests are 6 session tests (JVM and Android host) and 2 screen tests (JVM).

Warnings in `final.log` are all in files I did not change (`ComposeDeviceValues.kt` deprecation, unused return values and opt-in notes in tests). An earlier version of `clear()` added one (`Expression is unused`); it is fixed in this commit. `full.log` was mostly up to date from the cache.

## Self-review (section 2 of `reviewer.md`)

Checked: each decision in the brief against a test or the diff, scope (the differences above), module boundaries (only `consumer/` and `specs/`), no second copy of `Trigger` or `ActionId`, test names and Arrange/Act/Assert, comments (KDoc only), one Conventional Commit with no body or trailer, docs, and size (about 330 lines added, mostly tests).

## Not ruled out

- A tap that is still waiting when the screen turns into a problem, followed by a retry on the same connection, is sent afterwards. The taps are emptied only when the app is introduced again, as the brief says.
- Tap order with real threads. The tests use test dispatchers.
- Slot content that moves from the pending tree into the shown one.
- The off-screen tree has no provider and so uses the default that does nothing. No test taps it, since a user cannot.

## Open questions

1. The table's break for the order test, "start a coroutine for each tap", does not turn that test red while the coroutine still uses `MessageSender`, which keeps order by itself. It is the 40-taps test that catches it. Choice taken: keep the order test, which catches a send that goes around the sender (2b), and leave `MessageSender` alone.
2. Should waiting taps also be dropped when the screen turns into a problem? Choice taken: no, the brief does not ask for it.

## What slowed me down or went wrong

The detekt function and length limits forced a small restructure, and `ActionId` is a value class, so it cannot be a `vararg` in a test helper.
