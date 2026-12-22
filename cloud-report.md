PASS

Review of `crew/346-stack-review-2`, head `514969b1d1cf41c49452181541a4ea0674ee0c52`, base `2eafc4092b9ceecab296eb30922f2469aea554cc`. Nothing ran on a device. The code and the branch under review are unchanged.

The repair works. All nine commits pass alone. The findings below are minor or nits and do not block.

## Findings

### 1. Minor, not proven on a device: on Android a handoff to `Dispatchers.Main` is not covered by any number of turns

Where: `consumer/.../internal/screen/PendingMeasure.kt:29`, `design/R20-measuring-on-arrival.md:7`, `docs/limitations.md:121`.

Case: a component effect takes its value through `flowOn(Dispatchers.Main)`, `withContext(Dispatchers.Main)`, or a `stateIn` on a `MainScope()`. Every value is ready at once. On Android the effects run on `AndroidUiDispatcher`, which runs its whole queue, all eight turns included, inside one main thread message. `Dispatchers.Main` posts its own `Handler` message, which can only run after that. So the document is shown in the old box.

Proof: `javap` of `AndroidUiDispatcher` in `ui` 1.13.0 shows the drain loop. A probe then ran the screen on a JVM dispatcher that drains its queue in one Swing message. All three chains were shown in the old box at 8 turns, 5 runs of 5. On plain `Dispatchers.Main` all three kept the old screen, 5 of 5. `combine` and a `stateIn` on `Dispatchers.Main.immediate`, which is what `viewModelScope` uses, kept the old screen on both. The emulation is mine, so a device run would settle it.

These chains are uncommon inside a composition, so this does not block. The worker's table row "`flowOn(Dispatchers.Main)` | 3 turns" is true for JVM desktop only.

Suggested fix: say in R20 and `limitations.md` that the handoffs counted are those on the dispatcher the effects run on. I do not suggest a code change.

### 2. Minor: the frame test passes when nothing at all is reported

Where: `consumer/src/jvmTest/.../internal/screen/PendingMeasureTest.kt:159`.

With the code intact, `arrival.reported` is `[]` when the assertion runs (printed in a probe run). So `filter { it.height == HEIGHT_DP }` is empty whether or not the new size is ever reported, and whether or not the frame was drawn. It does fail when the protected line is removed, 3 runs of 3. A change that stops the frame from running during the arrival would leave it green and empty.

Suggested fix: draw frames after `follow` returns and expect the reported heights to be exactly `GROWN_DP`.

### 3. Nit: `limitations.md:121` is off by one

"passed the value through more than seven coroutines in a row" is meant as seven handoffs. The covered case in the test is the effect plus seven launched coroutines, which is eight coroutines. "handed the value from coroutine to coroutine more than seven times" matches the ADR and R20.

### 4. Nit: work on another thread is not named

`flowOn(Dispatchers.IO)`, `withContext(Dispatchers.Default)`, a database or a data store are common ways for a value to be "there" and still arrive late. In a probe, `withContext(Dispatchers.Default)` with a constant needed 4, 4 and 5 turns, so it is caught only when the other thread is fast. "such as a frame, a delay or a network answer" covers it loosely.

## The points to look at first

### 1. Eight turns

Smallest `EFFECT_TURNS` that keeps the old screen, 3 runs each, on JVM `Dispatchers.Main`, through `collectAsState`:

| Chain | Turns |
|---|---|
| plain `StateFlow`, `stateIn` on `Main.immediate` (with or without `combine`, `flatMapLatest`, `mapLatest` before it) | 1 |
| `combine`, `flatMapLatest`, `mapLatest`, `transformLatest`, `buffer`, lazy `stateIn` on the composition scope | 3 |
| `merge`, `flatMapMerge`, `stateIn(WhileSubscribed)` on the composition scope or a `Main` scope | 4 |
| `combine` then `stateIn` on the composition scope | 6 |
| three nested `combine` | 7 |
| `flatMapLatest`, `combine`, `stateIn` on the composition scope | 8 |
| four nested `combine` | 9 |
| `flatMapLatest`, `mapLatest`, `combine`, `stateIn` on the composition scope | 10 |
| two layers of `combine` then `stateIn` on the composition scope | 13 |

The rows above 8 are inside the documented limit, and they need a `stateIn` outside `Main.immediate` or an unusual depth. I did not count them as a finding. The counts in R20 (`combine`, `flatMapLatest` take two handoffs) match.

What the longer arrival can meet, judged from the code and not probed unless it says so:

- A frame or a touch between two turns: not possible on Android, because of the drain above. Possible on JVM desktop. The frame case is the new test. A write by a touch during the turns only turns a yes into a decision one frame later.
- A new document: `follow` is collected in sequence, so it waits for the current arrival, which is a fixed number of turns. `isPending` then releases the old one.
- A cancel: `yield` throws, `finally` releases the slot. The existing test covers it.
- A hidden host: the arrival does not depend on the host. A held document composed by `composeHeld` uses the same turns.
- A new viewport: the collector is made again and `confirms` reads the latest one. Not probed.
- A write in every turn, or many coroutines: the loop is `repeat(8)`, the written list holds at most 4 states, and a dirty tree waits for the next frame.

### 2. The frame test

The case is real on JVM desktop. From the bytecode I do not expect it on Android. With `sizesReady.value = false` removed from `measureOnArrival`, only this test of `*PendingMeasure*` fails, 3 runs of 3. With the line, 3 green runs of 3. See finding 2.

### 3. The test in `10be575f`

Proven on that commit alone. With `sizesReady.value = false` removed from `dropSizesOlderThan`, it fails at `assertEquals(expected = emptyList(), actual = answers)` with `ScreenApplied(revision=2, shown=false)`. Two older tests of the class fail too (14 tests, 3 failed). With the line it passes.

### 4. Documents

R20, rule 3f, ADR 0039, `limitations.md` and the architecture skill agree. Rule 3f says "a fixed number of handoffs" where the others say seven, which is consistent. I found no sentence in `specs/`, `docs/` or `.ai/` that still says two turns or only "first wait". The open items are findings 1 and 3.

### 5. Each commit alone

All nine pass, see below.

## The checks of the brief

1. Item brief: constant, tests, texts and limits are there. One stated correction to a text (`channelFlow` takes two handoffs), which my counts support. Added plus removed lines: `10be575f` 482 and `8719d3e7` 1,198, within 700 and 1,200. The `:106` test is its own commit `514969b1`, so the overrun in the worker's report is gone.
2. Callers and readers: point 1.
3. Proof: findings 1 and 2 and point 3 were run. What was only read is marked.
4. New tests of the repair, each broken by me: the flow test fails with `EFFECT_TURNS = 2`, the seven coroutine test with 2 and with 7, the hidden host test and the frame test as above.
5. Each commit: all pass.
6. Rules: one line commit messages with no trailer, owner as author and committer. I saw nothing against the code rules in the repair.
7. Documents: findings 1, 3 and 4.

The move onto the newer base: `git range-diff` shows commits 1 to 4, 7 and 8 unchanged, the repair's edits in commits 5 and 6, and one new commit.

## Commands

| Command | Where | Exit |
|---|---|---|
| `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest :contract-tests:detekt` | `7a99ab3d`, `a6539a8f`, `132bec6b`, `8aa6c335`, `10be575f`, `8719d3e7`, `3b7ccc7f`, `d362af96`, `514969b1` | 0 each |
| `./gradlew :consumer:compileAndroidDeviceTest` | `514969b1` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | `514969b1` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (the machine runs as root) |
| `python3 .ai/scripts/check-links.py` | `514969b1` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | `514969b1` | 0 |

Device tests were compiled and not run.
