# Run report: 384-session-switched

Result: done. The producer now selects the variant the device switched to, lays the screen out and sends it.

## What was done

- Branch `feat/384/session-switched`, from `5c00de5be`. Both required files were there.
- `a169426` feat(producer): hold a switch for the scene thread
- `fbcb0d9` feat(producer): select the variant the device switched to (last code commit)
- 578 added and 20 removed lines in 17 files.
- New: `Switches.kt`, `QueuedSwitches.kt`, `SelectSwitches.kt`, and `SwitchableScreen.kt`, a small interface like `AcknowledgementTarget` so that `Switches` can be tested with a fake.
- `requestMeasure` moved out of `LiveScreen` to keep the class at the function limit.
- `QueuedSwitches` uses a `MutableStateFlow` with a persistent map, not a lock.
- `T127` is not ticked. No public API was added.

## Gradle downloads

Maven Central answered 404 with `retry-after: 72798` for many files, so Gradle could not resolve its plugins. Every Gradle command below ran with `--init-script <file outside the repo>`, which adds Google's public mirror of Maven Central (`maven-central.storage-download.googleapis.com/maven2`). Nothing about it is committed.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :producer:test --tests "*Switch*" --tests "*MeasuringEventQueueTest"` without the mirror | 1, downloads failed |
| the same with the mirror, against empty stubs (red) | 1 |
| `./gradlew :producer:test --tests "*Switch*"`, final commit | 0 |
| `./gradlew :producer:test :producer:detekt :contract-tests:jvmTest`, on the first commit alone and on the last | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache`, last commit | 1, only the allowed failure |
| `SwitchesTest` and `ProducerSessionSwitcherTest` 50 times with `--rerun` | 0 failures of 50 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The one failure of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", because the run is root.

## Red output

First half, against a `QueuedSwitches` that did nothing:

```
LiveScreenSwitchTest > given a switch and a trigger queued together, when they run, then the click sees the switched layout() FAILED
MeasuringEventQueueTest > given a queued switch, when the context changes, then it is still there() FAILED
MeasuringEventQueueTest > given two switches of one switcher, when taken, then only the latest variant of each is there() FAILED
36 tests completed, 3 failed
```

`LiveScreenSwitchTest` was later folded into `LiveScreenTriggerTest`. Its first test also had a bug of its own (it divided by a wrong density), which was fixed before the breaks. The scene range test passed against the stub, so its break below is its proof.

Second half, against a `Switches` that did nothing:

```
ProducerSessionSwitcherTest > given a sent switcher, when Switched arrives, then the next screen selects it and moves what follows() FAILED
ProducerSessionSwitcherTest > given a variant out of range, when Switched arrives, then it is refused and nothing is sent() FAILED
ProducerSessionSwitcherTest > given an unknown switcher, when Switched arrives, then it is reported and nothing is sent() FAILED
ProducerSessionSwitcherTest > given another screen was opened, when a switch for the old one arrives, then it is reported() FAILED
ProducerSessionSwitcherTest > given the limit is used up, when two switches arrive, then the last applies in the next window() FAILED
ProducerSessionSwitcherTest > given a frame in flight, when Switched arrives, then the screen after the acknowledgement selects it() FAILED
SwitchesTest > given a held value, when the next frame has no such switcher, then it is forgotten() FAILED
SwitchesTest > given switchers inside a box and a variant, when one is switched, then it is applied() FAILED
SwitchesTest > given a held value, when the screen is cleared, then it is never applied() FAILED
SwitchesTest > given held switches of two switchers, when the window starts, then both apply for one unit() FAILED
SwitchesTest > given a held value, when a newer one of the same switcher passes, then the old one never applies() FAILED
SwitchesTest > given a held value, when the next frame has fewer variants, then it is forgotten() FAILED
35 tests completed, 12 failed
```

The test for "no unit left" passed against the stub, so its break below is its proof.

## Breaks, on the final code

Each break was made alone and then undone.

```
=== BREAK: ignore Switched | EXIT 1
  FAIL given a sent switcher, when Switched arrives, then the next screen selects it and moves what follows :: app.cash.turbine.TurbineAssertionError: No value produced in 3s
  FAIL given a variant out of range, when Switched arrives, then it is refused and nothing is sent :: app.cash.turbine.TurbineAssertionError: No value produced in 3s
  FAIL given an unknown switcher, when Switched arrives, then it is reported and nothing is sent :: app.cash.turbine.TurbineAssertionError: No value produced in 3s
  FAIL given another screen was opened, when a switch for the old one arrives, then it is reported :: app.cash.turbine.TurbineAssertionError: No value produced in 3s
  FAIL given the limit is used up, when two switches arrive, then the last applies in the next window :: app.cash.turbine.TurbineAssertionError: No value produced in 3s
  FAIL given a frame in flight, when Switched arrives, then the screen after the acknowledgement selects it :: app.cash.turbine.TurbineAssertionError: No value produced in 3s
=== BREAK: no id check | EXIT 1
  FAIL given an unknown switcher, when Switched arrives, then it is reported and nothing is sent :: org.opentest4j.AssertionFailedError: assertEquals(expected = ProducerEvent.MessageRefused(screen = HOME, reason = reason), actual = actual) | | | | | "home" | M
  FAIL given another screen was opened, when a switch for the old one arrives, then it is reported :: org.opentest4j.AssertionFailedError: assertEquals( expected = ProducerEvent.MessageRefused( | MessageRefused(screen=details, reason=a switch for a switcher th
=== BREAK: no variant check | EXIT 1
  FAIL given a variant out of range, when Switched arrives, then it is refused and nothing is sent :: app.cash.turbine.TurbineAssertionError: No value produced in 3s
=== BREAK: drop over the limit | EXIT 1
  FAIL given the limit is used up, when two switches arrive, then the last applies in the next window :: app.cash.turbine.TurbineAssertionError: No value produced in 3s
  FAIL given held switches of two switchers, when the window starts, then both apply for one unit :: org.opentest4j.AssertionFailedError: assertEquals(expected = listOf(FIRST to 1, FIRST to 2, SECOND to 1), actual = screen.selected) | | | | | | | | | | 7 | 7 |
=== BREAK: one held value in all | EXIT 1
  FAIL given held switches of two switchers, when the window starts, then both apply for one unit :: org.opentest4j.AssertionFailedError: assertEquals(expected = listOf(FIRST to 1, FIRST to 2, SECOND to 1), actual = screen.selected) | | | | | | | | | | 7 | 7 |
=== BREAK: keep the held value on pass | EXIT 1
  FAIL given a held value, when a newer one of the same switcher passes, then the old one never applies :: org.opentest4j.AssertionFailedError: assertEquals(expected = listOf(FIRST to 1, FIRST to 0), actual = screen.selected) | | | | | | | | 7 | 7 (7, 0) | [(7
=== BREAK: never prune | EXIT 1
  FAIL given a held value, when the next frame has no such switcher, then it is forgotten :: org.opentest4j.AssertionFailedError: assertEquals(expected = listOf(FIRST to 1), actual = screen.selected) | | | | | | 7 (7, 1) | [(7, 1), (9, 1)] [(7, 1)]  ==> expect
=== BREAK: prune by id only | EXIT 0
  no test failed []
=== BREAK: clear keeps held | EXIT 1
  FAIL given a held value, when the screen is cleared, then it is never applied :: org.opentest4j.AssertionFailedError: assertEquals(expected = listOf(FIRST to 1), actual = screen.selected) | | | | | | 7 (7, 1) | [(7, 1), (7, 2)] [(7, 1)]  ==> expected
=== BREAK: open does not clear | EXIT 1
  FAIL given another screen was opened, when a switch for the old one arrives, then it is reported :: app.cash.turbine.TurbineAssertionError: No value produced in 3s
=== BREAK: only when window has room | EXIT 1
  FAIL given a frame in flight, when Switched arrives, then the screen after the acknowledgement selects it :: app.cash.turbine.TurbineAssertionError: No value produced in 3s
=== BREAK: selects another variant | EXIT 1
  FAIL given a sent switcher, when Switched arrives, then the next screen selects it and moves what follows :: org.opentest4j.AssertionFailedError: assertEquals(expected = 1 to TALL_DP.toFloat(), actual = client.awaitScreen().selectedAndTextTop()) | | | | | | 
  FAIL given the limit is used up, when two switches arrive, then the last applies in the next window :: org.opentest4j.AssertionFailedError: assertEquals(expected = 0 to SHORT_DP.toFloat(), actual = client.awaitScreen().selectedAndTextTop()) | | | | | | | 20 
  FAIL given a frame in flight, when Switched arrives, then the screen after the acknowledgement selects it :: org.opentest4j.AssertionFailedError: assertEquals(expected = 1 to TALL_DP.toFloat(), actual = client.awaitScreen().selectedAndTextTop()) | | | | | | 
=== BREAK: report with no screen | EXIT 0
  no test failed []
=== BREAK: report with no unit | EXIT 1
  FAIL given no unit left, when a switch for an unknown switcher arrives, then nothing is reported :: org.opentest4j.AssertionFailedError: assertEquals(expected = emptyList(), actual = events.replayCache) | | | [] | [MessageRefused(screen=home, reason=a switch
=== BREAK: no walk into variants | EXIT 1
  FAIL given a switcher inside a variant, when one is switched, then it is applied :: org.opentest4j.AssertionFailedError: assertEquals(expected = listOf(SECOND to 2), actual = screen.selected) | | | | | | 9 (9, 2) | [] [(9, 2)]  ==> expected: <[(9, 2)]> 
=== BREAK: switches after triggers | EXIT 1
  FAIL given a switch and a trigger queued together, when they run, then the click sees the switched layout :: org.opentest4j.AssertionFailedError: assertEquals(expected = TALL_DP.toFloat(), actual = seen) | | | 60 60.0 20.0 ==> expected: <60.0> but was: <20.0
=== BREAK: no range check on the scene thread | EXIT 1
  FAIL given a variant the switcher does not have, when selected, then the screen is left as it is :: app.cash.turbine.TurbineAssertionError: Expected no events but found Item(Sent(revision=2, document=ScreenDocument(root=Box(id=26, x=0.0, y=0.0, width=400.0, 
=== BREAK: context change clears switches | EXIT 1
  FAIL given a queued switch, when the context changes, then it is still there :: org.opentest4j.AssertionFailedError: assertEquals(expected = mapOf(COMPONENT_A to 1), actual = queue.switches.take()) | | | | | | {1=1} 1 (1, 1) | | {} |  dev.tonholo.ssrcompose.
```

The two "no test failed" lines are expected: their tests were removed for size (see below). Both failed their break before removal.

"Given a new screen, when a value of the old one is due" is covered by two tests: `SwitchesTest` for a cleared screen, and the session test "given another screen was opened" for the call on open. A held value of an old screen cannot reach a new node, since node ids are not reused, so the visible difference on open is the report.

## Tests removed to stay under 600 lines

The first version was 677 added lines. These four were removed, none of them a row of the brief's table. Put them back if the size limit matters less than the cover.

- The variant already shown is switched to: nothing is sent.
- No open screen: nothing is reported. `ProducerSessionTest` still sends a `Switched` with no screen.
- Two queued switches of one switcher: only the latest is taken.
- A held value is forgotten when the next frame has fewer variants.

## Security rules (`.ai/rules/security.md`)

| Rule | This change |
|---|---|
| 1, encrypted in transit | Not touched. No connection change. |
| 2, end-to-end encryption | Not touched. |
| 3, consumer validates documents | Not touched. No consumer change. |
| 4, consumer rejects unknown versions | Not touched. No new message or version. |
| 5, sessions are separate | `Switches` and the queue belong to one conversation and one screen. |
| 6, unknown action IDs | Not changed. For switches, an unknown id is ignored and reported and never ends the session. |
| 7, values from a consumer are untrusted | Switcher and variant are checked against the latest frame, and the range again on the scene thread. Held and queued values are bounded by the switchers of a frame. Reports take a unit of the limit. |
| 8, no logging of bytes or input | Nothing is logged. The report texts are constants and carry no value from the consumer. |
| 9, no secrets | None added. |
| 10, no personal names | None added. |

## Skipped

- No device or emulator. Nothing renders on a device in this change, and the consumer does not send `Switched` yet.

## Noticed and not changed

- A new test checks that a held value applies in the next window, but no test checks that it applies before a message that is ready at the same time. That order comes from the timer clause standing before `incoming` in `Conversation.handleNext`, as for measurements and fonts.
- Held switches share the limit with triggers and font changes. A message handled just as a window starts, before the timer is registered, can take the unit first, and the held values then wait one more window.
- Switches taken together are written in one snapshot with no `yield` between them. There are at most as many as the switchers of a screen.

## Open questions

- Is the line limit for added lines or for added plus removed? Choice taken: both are under 600 (598 in all).
- A report for a switch that arrives after an `OpenScreen` names the new screen. Choice taken: keep it, since the old screen is closed by then.
