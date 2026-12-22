Crew role: worker · Dispatched by: engineering-manager · Item: #346, the pull requests #511, #517, #518 and #519, repair of the review bots' findings

# Goal and why

Review bots read the new version of the #346 stack and found eight points. Two are possible faults of the library, three are tests that can pass without proving anything, one can crash a test, and two are contract texts that say less than the code does. The owner wants to merge the whole stack at once, so all of them are repaired in one go.

# Size

Medium: two small changes of the library, five tests, two texts. Under 300 changed lines.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you touch rule 3f or 13.

# Base

Branch `test/346/slot-component-growth`, commit `3b7c275e96a9cd91ec951c8afccba44855a7f4f6`. Your branch: `crew/346-stack-bots`. The commits of the stack that you repair, with their pull requests:

| Commit | Pull request | Subject |
|---|---|---|
| `fb6ed00e` | #511 | refactor(consumer): give the pending screen a slot of its own |
| `58690fc5` | #511 | refactor(consumer): publish a pending document after the session is ready for it |
| `9040eb85` | #517 | refactor(consumer): record the states written while a block runs |
| `e09630be` | #517 | fix(consumer): measure a held document also without a measure pass |
| `af0bab10` | #517 | fix(consumer): drop the sizes of a held document measured before a state write |
| `aa07fc1c` | #518 | perf(consumer): measure and decide on a pending document when it arrives |
| `bdb715ac` | #519 | test(contract-tests): draw a slot component that grows from an effect |
| `578a007b` | #519 | test(consumer): measure a held document on a device while its parent is hidden |
| `3b7c275e` | #519 | test(consumer): report no size from before a write during an arrival |

Each repair is a commit with the message `fixup! <the full subject of the commit it repairs>` (`git commit --fixup=<sha>`). This is the one exception to the Conventional Commit rule. Do not fold them. A repair that touches lines which look different in the commit it repairs still goes to that commit: check at the end that folding works (see Commands).

# Facts

The design is `specs/001-consumer-catalog-bridge/design/R20-measuring-on-arrival.md`. The code is in `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/`: `PendingHost.kt`, `PendingMeasure.kt`, and `PendingScreen.kt`. The tests are `PendingHostTest`, `PendingMeasureTest`, `SsrScreenNotMeasuredTest` and `MeasureOnArrivalTest` in `consumer/src/jvmTest`.

# What to do

Prove each fault with a red test before you change code. If a claim is wrong, change nothing for it and show in the report the test that proves it wrong.

1. For `fb6ed00e`. Claim: a parent hides `SsrScreen` after a layout measured a pending document. Then the caller changes `screen` while it stays hidden, so `PendingHost` gets a new `PendingMeasure`. Compose keeps the active slot on the same layout node when the `SubcomposeLayoutState` changes, `release()` disposes only a slot that no layout took over, and so the old component stays composed and its effects go on. The existing test "given a held document and no measure pass" does not cover a slot that a layout already uses. Suggested fix: `key(measure) { ... }` around the content of `PendingHost`. Check that the fix keeps the state of a component when one held document replaces another inside the same `PendingMeasure`.
2. For `af0bab10`. Claim: a rejected document leaves its slot behind, the host is hidden, and another pending document arrives with a new card that grows in `onSizeChanged`. `composeHeld` takes the branch for a kept slot. `host.measureAll` records the old height, `sizesReady` becomes true as soon as it returns, and the old height is reported and can even confirm the document. For a first document the same case is covered by `statesWrittenWhile` and `dropSizesOlderThan`. Wanted: a kept slot under a host that no layout measures gets the same check, one more measure at most, and the component's state is kept. A document that a layout already measured (`host.measuredByLayout === target`) keeps today's path. A component that writes state on every measure must not go round for ever.
3. For `af0bab10`, text. `contracts/messages.md` of that commit does not say yet that a size from before a write is dropped, while the code does it from that commit on. Rule 3f gets, right after the sentence that starts "The consumer decides once per pending document", this sentence: `A size measured off screen before the consumer saw a component write Compose state is neither used for that decision nor reported: the consumer measures again, and decides at the start of the frame after that measurement.` In rule 13, the point that starts "It is done with a pending `Screen` it does not show" keeps its words, and gets at the end: `A measurement that rule 3f drops does not count here.` In `aa07fc1c` rule 3f has a sentence with the same meaning already. Keep one of them there, so that the rule at the head says it once.
4. For `aa07fc1c`, text. Rule 3f says that the consumer holds a measurement "for every app component the document shows ... each taken for exactly what the document shows". For a component that is already on the screen and that the document does not change, the consumer uses its last layout, and the owner accepted that. Add to rule 3f: `For an app component that is already on the screen and that the document does not change, the measurement of its last layout counts. When such a component changed its own size after that layout, the document is confirmed first, and the new size is reported for the shown document afterwards.` Check that `R20-measuring-on-arrival.md` and `docs/limitations.md` say the same.
5. For `aa07fc1c`, test in `MeasureOnArrivalTest`: "given a held document, when the screen closes, then its components are disposed and nothing is sent". It ignores the result of `awaitWithoutFrames { life.created > 0 }`, and `assertEquals(created, disposed)` holds for 0 and 0. Require the wait to succeed, and that the component is composed and not disposed right before `open = false`. Look for the same weakness in the other tests of that class and of `PendingMeasureTest`: a wait whose result is ignored, or an equality that holds for nothing. Repair the ones you find in the commit that wrote them, and list them.
6. For `bdb715ac`: `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ProducerScreen.kt` calls `serverSide(server)` inside `launch(context = Dispatchers.Default)`. `ConfirmedShowContractTest` fills a `lateinit` recorder there, so its first look at the recorder can come before that coroutine starts. Build the wrapped connection before the `launch`.
7. For `3b7c275e`: the test "given a frame drawn during an arrival, when the component then grows, then no old size is reported" passes when nothing is reported at all. Check that the queued frame was drawn while `follow` was running, keep the scene open, draw frames until the grown size is reported, and then check that no size with the old height came before it. If another test of `PendingMeasureTest` closes the scene in the same way and asserts an empty list, repair it too.

# Proof

For each new or changed test: the red output, the break that makes it fail, and the assertion that failed. For 1 the break is to remove the `key`. For 2 it is to open the gate right after the first `measureAll`. For 7 it is `sizesReady.value = false` removed from `measureOnArrival`.

# Commands

- `./gradlew :consumer:jvmTest --tests '*MeasureOnArrival*' --tests '*Pending*' --tests '*NotMeasured*' --tests '*StateWrites*' :contract-tests:jvmTest`
- At the end, in a throwaway worktree: `git rebase -i --autosquash f5af05a9fcd2b8c50247b6551729b00bd8afce7f` with `GIT_SEQUENCE_EDITOR=true`. It must apply. Its last tree must be equal to your head.
- On each of the nine folded commits: `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest :contract-tests:detekt --configuration-cache --continue`
- Give the added plus removed lines of each folded commit. The four pull requests must each stay at 1,200 or less: #511 is at 666, #517 at 1,041, #518 at 1,198 and #519 at 464. If #518 goes over, say so and say what could move to #519. Do not move it yourself.
- `./gradlew :consumer:compileAndroidDeviceTest`, once, and the full check of the common rules, once, on your head

If Maven Central answers 429, wait two minutes and run the same command again.

# What could go stale

The KDoc of `PendingMeasure` and `PendingHost`, `R20-measuring-on-arrival.md`, ADR 0039 and the section "App components that change their own size" of `docs/limitations.md`.

# Out of scope

The number of effect turns, the producer, the device tests, a run on a phone, the pull requests #483, #516 and #503.

# When stuck

If a test that counts frames changes, stop and report which one and by how many frames. If the fix of 2 makes a visible host measure a document twice, stop and report.
