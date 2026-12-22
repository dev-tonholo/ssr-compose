Crew role: worker · Dispatched by: engineering-manager · Item: #346, the stack of four pull requests, repair after the review

# Goal and why

When a changed screen arrives, the app measures it at once and shows it in the next frame if every app component fits its box. Before it decides, it gives the effects of those components two turns to run. A review found that common code needs more turns: a component whose size comes from `combine` or `flatMapLatest` is shown in its old box until the server answers, although every value was there at once. Before this stack the app kept the old screen in that case. The owner wants the best experience for the person who uses the app, so give the effects more turns.

# Size and reason

Small. One constant, a few tests, and five sentences in documents. The care is in the proof and in the time it costs.

# Skills

`build-and-verify` before the first Gradle command. `system-architecture` before you touch the texts about the confirm rule.

# Base

Branch `crew/346-stack-review`, commit `0cd96999e0133d10b84af3141823293c6366e555`. Your branch: `crew/346-effect-turns`.

The engineering manager folds your commits into the commits they repair. So make one commit for each finding, with the subject `fixup! <subject of the commit it repairs>`. The commits of the stack:

| Commit | Subject |
|---|---|
| `c925b7fe` | fix(consumer): drop the sizes of a held document measured before a state write |
| `615c2922` | perf(consumer): measure and decide on a pending document when it arrives |

# Facts and decisions

- The review: `git fetch origin crew/report-346-stack-review`, then `git show FETCH_HEAD:cloud-report.md`. Read findings 1 to 4 and the open question.
- The code is `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PendingMeasure.kt`. `EFFECT_TURNS` is at line 29 and its loop at line 150.
- What the review counted on a first in, first out queue, which is how `AndroidUiDispatcher` works. The write is seen in this turn: an effect 1, one `launch` 2, two `launch` 3, `combine` 3, `flatMapLatest` 3, `channelFlow` 4.
- Decision 1: `EFFECT_TURNS` becomes 8. The first turn starts the effects, and each later turn runs one more handoff from coroutine to coroutine, so seven handoffs in a row are covered. A turn with nothing to run should cost almost nothing. The comment above the constant says that in one sentence.
- Decision 2: a longer chain stays a limit, and the documents say so.
- Decision 3: do not write a loop that goes on until nothing runs. There is no sure sign for that, and an effect that never stops would hold the main thread.
- The turns are taken inside `statesWrittenWhile`, so a write in any of them sends the document to the next frame. That stays.

# What to do

1. Finding 1, in a commit for `615c2922`. First the tests, red with 2 turns, in `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/MeasureOnArrivalTest.kt`, with the helper `assertWaitsForGrownCard` that is there. Then the constant.
2. Count the turns for chains that apps use, with a throwaway probe, and give the table in the report: `combine` of two `flatMapLatest`, `combine` collected through `collectAsState`, `flatMapLatest` inside `channelFlow`, `produceState` around `combine`, `snapshotFlow` with `combine`, a `Mutex` with a `coroutineScope` and a `launch` inside (this is what `collectAsStateWithLifecycle` does), and `flowOn` with the same dispatcher. If one of them needs more than 8, stop there, keep 8 and say it.
3. Measure what the turns cost with a throwaway probe on the JVM: the time of 2 and of 8 `yield()` calls on the test's dispatcher with nothing else to run, median of 1,000. Give both numbers.
4. Finding 2, in a commit for `c925b7fe`: one test in `consumer/src/jvmTest/.../internal/screen/PendingHostTest.kt` or next to the tests of that commit, on a path that is not the arrival. A hidden host, a `ScreenUnavailable`, then a pending card whose effect writes only a colour. It expects the size and no `shown = false`. It must fail when `sizesReady.value = false` is removed from `dropSizesOlderThan`. It must pass on `c925b7fe` alone too, with its own code: check that commit out and run it there.
5. Finding 3. The two lines that close the gate at `:93` and `:106` protect against an order of coroutines that `Dispatchers.Main` does not have. Try once, for at most an hour, to show each with a dispatcher of the test that runs its newest task first. If a test fails without the line, keep the test, in a commit for the commit that brings the line. If none does, change nothing and say what you tried. Leave the early return at `:157` and `forgetSizes()` as they are.
6. The texts below, in the commit for `615c2922`.

# Exact text

`specs/001-consumer-catalog-bridge/design/R20-measuring-on-arrival.md`:

- old: `Two `yield()` calls then run the effects the components started, and the work those effects hand to another coroutine, up to their first wait.`
  new: `Eight `yield()` calls then run the effects the components started, and the work those effects hand from coroutine to coroutine, up to their first wait or their seventh handoff in a row. A `launch` is one handoff. `combine` and `flatMapLatest` take two, and `channelFlow` takes three.`
- old: `If it changed after that layout, the revision can be confirmed first, and the new size is reported for the shown document one frame later.`
  new: `If it changed after that layout, the revision can be confirmed first, and the new size is reported for the shown document when the host is measured again, for a visible host one frame later.`
- old: `The handle is disposed on null and on close.`
  new: `The handle is disposed on null, on close and when an arrival confirms the document.`
- old: `The two calls took 1.2 to 1.8 ms in a debug build.`
  new: `The two calls took 1.2 to 1.8 ms in a debug build. The six further calls came later and were counted on the JVM only.`
- in "Rejected", old: `calling it once (a component whose effect launches another coroutine first shows in its old box),`
  new: `calling it once (a component whose effect launches another coroutine first shows in its old box), calling it twice (a component whose size comes from `combine` or `flatMapLatest` shows in its old box), going on until nothing runs (an effect that never stops would hold the main thread),`

`specs/001-consumer-catalog-bridge/contracts/messages.md`, rule 3f:

- old: `It then lets the effects those app components started run, each up to its first wait.`
  new: `It then lets the effects those app components started run, each up to its first wait, or up to a fixed number of handoffs from coroutine to coroutine.`
- old: `A size measured before the consumer saw a component write Compose state is neither used for that decision nor reported.`
  new: `A size measured off screen before the consumer saw a component write Compose state is neither used for that decision nor reported.`

`docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md`:

- old: `It lets the effects of the measured components run up to their first wait, and shows`
  new: `It lets the effects of the measured components run up to their first wait, or up to seven handoffs from coroutine to coroutine, and shows`

`docs/limitations.md`, "App components that change their own size":

- old: `only after its effects have waited for something, such as a frame, a delay or a network answer, the update`
  new: `only after its effects have waited for something, such as a frame, a delay or a network answer, or have passed the value through more than seven coroutines in a row, the update`

`specs/001-consumer-catalog-bridge/research.md`, "Measuring a pending document when it arrives (#346)":

- old: `Deciding with no or one `yield()`,`
  new: `Deciding with two `yield()` calls or fewer,`

If your probe gives other numbers of handoffs than the text, correct the text and say so.

# Proof

| Test | Break |
|---|---|
| given a component that combines two flows, when its first size fits, then the old screen stays | `EFFECT_TURNS = 2` |
| given a component that switches to another flow, when its first size fits, then the old screen stays | `EFFECT_TURNS = 2` |
| given a component whose value passes seven coroutines, when its first size fits, then the old screen stays | `EFFECT_TURNS = 7` |
| given a hidden host and dropped sizes, when a colour changes, then the size is reported and no `shown = false` | remove the line in `dropSizesOlderThan` |

The existing tests that count frames stay green. A document that is confirmed on arrival is still shown before any frame is drawn.

Size limits, added plus removed lines against the parent: `615c2922` may reach 1,200 and is at 1,165 now. If your commit takes it over, put the two flow tests into one test with a list of components.

# Commands

- `./gradlew :consumer:jvmTest --tests '*MeasureOnArrival*' --tests '*PendingHost*' --tests '*PendingMeasure*' --tests '*NotMeasured*' --tests '*StateWrites*' :contract-tests:jvmTest`
- `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest :contract-tests:detekt`, on each commit
- `./gradlew :consumer:compileAndroidDeviceTest`, once
- `python3 .ai/scripts/check-links.py` and the full check of the common rules, once

# Out of scope

The open question of the review about notifications, the device tests, a run on a phone, the other two pull requests of the stack, folding the commits.

# When stuck

If a test that counts frames changes with 8 turns, stop and report which one and by how many frames. If the seven coroutine test passes with 7 turns, count again and say which number is right.
