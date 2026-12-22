# Run report: 346 effect turns

## Result

All findings are handled. `EFFECT_TURNS` is 8. Finding 2 has a test. Finding 3 has a test for `:106` and none for `:93`.
One limit is broken: with the `:106` test folded in, `615c2922` is 1,222 changed lines, over its 1,200.

Base `0cd96999e0133d10b84af3141823293c6366e555`. Work branch `crew/346-effect-turns`, last code commit `3814aff`.

| Commit | Subject | Content |
|---|---|---|
| `dbfd354` | fixup! perf(consumer): measure and decide on a pending document when it arrives | finding 1: constant, tests, texts |
| `8ba35ee` | fixup! fix(consumer): drop the sizes of a held document measured before a state write | finding 2: one test |
| `3814aff` | fixup! perf(consumer): measure and decide on a pending document when it arrives | finding 3: the `:106` test only, can be dropped on its own |

The stack was folded with autosquash in a throwaway worktree. It applied with no conflict.
Folded `c925b7fe` is 482 lines and folded `615c2922` is 1,222 lines. Both passed the per commit check.

## Changes to the plan

The two flow tests are one test with a list, "given a component that combines or switches flows, when its first size fits, then the old screen stays". As two tests, `615c2922` was 1,210 lines before finding 3. With one test and a shorter comment on the constant it was 1,198.

One exact text was wrong. A plain `channelFlow` takes two handoffs, not three. The R20 sentence now reads: "A `launch` is one handoff. `combine`, `flatMapLatest` and `channelFlow` take two, and a `channelFlow` that collects inside a `launch` takes three." The review's count of 4 turns matches the second form.

All other exact texts are in as written.

## Turns per chain

Each chain ran in a throwaway test through the real arrival path on `Dispatchers.Main` on the JVM, with `EFFECT_TURNS` from 1 to 10. The number is the smallest value at which the old screen stays. Handoffs are turns minus 1.

| Chain | Turns | Handoffs |
|---|---|---|
| write in the effect | 1 | 0 |
| `flowOn` with the effect's own dispatcher | 1 | 0 |
| one `launch` | 2 | 1 |
| `Mutex`, `coroutineScope`, `launch` inside | 2 | 1 |
| `produceState`, `coroutineScope`, `launch`, `Mutex`, `coroutineScope`, collect (the shape of `collectAsStateWithLifecycle`) | 2 | 1 |
| two `launch` | 3 | 2 |
| `combine` | 3 | 2 |
| `flatMapLatest` | 3 | 2 |
| `channelFlow` with `send`, `trySend` or `collect` | 3 | 2 |
| `combine` through `collectAsState` | 3 | 2 |
| `produceState` around `combine` | 3 | 2 |
| `snapshotFlow` with `combine` | 3 | 2 |
| `flowOn(Dispatchers.Main)` | 3 | 2 |
| `channelFlow` with `launch` and collect inside | 4 | 3 |
| `combine` of two `flatMapLatest` | 5 | 4 |
| `flatMapLatest` inside `channelFlow` | 5 | 4 |
| seven `launch` | 8 | 7 |
| eight `launch` | 9 | 8 |

No chain in the brief needs more than 8. `collectAsStateWithLifecycle` itself was not run, only its shape.

## Cost of the turns

Median of 1,000 on `Dispatchers.Main` on the JVM, nothing else to run, 4 cores, three rounds in one run.

| Round | 2 `yield()` | 8 `yield()` |
|---|---|---|
| 1 (cold) | 21.1 us | 37.7 us |
| 2 | 8.4 us | 34.3 us |
| 3 | 9.0 us | 23.5 us |

These are not device numbers.

## Red output

Finding 1, with 2 turns, before the constant changed (`./gradlew :consumer:jvmTest --tests '*MeasureOnArrival*'`, exit 1, 17 tests, 3 failed). The three tests were "combines two flows", "switches to another flow" and "passes seven coroutines". Each failed with:

```
assertTrue(actual = oldShown)
                    |
                    false
```

Finding 2, with `sizesReady.value = false` removed from `dropSizesOlderThan` (`--tests '*NotMeasured*'`, exit 1, 14 tests, 1 failed):

```
assertEquals(expected = emptyList(), actual = answers)
 expected:<[]> but was:<[ScreenApplied(revision=2, shown=false)]>
```

Finding 3, with `sizesReady.value = false` removed from `measureOnArrival` (`--tests '*PendingMeasure*'`, exit 1, 7 tests, 1 failed, 3 runs of 3; 3 green runs of 3 with the line):

```
assertEquals(expected = emptyList(), actual = arrival.reported.filter { it.height == HEIGHT_DP })
 expected:<[]> but was:<[Measurement(id=2, width=100.0, height=40.0, slots={})]>
```

## Breaks

| Test | Break | Result |
|---|---|---|
| combines or switches flows | `EFFECT_TURNS = 2` | failed on `assertTrue(actual = oldShown)` |
| the same, `combine` item removed | `EFFECT_TURNS = 2` | failed on the same assertion, so `flatMapLatest` is covered alone |
| passes seven coroutines | `EFFECT_TURNS = 7` | failed on `assertTrue(actual = oldShown)`; the flow test passed |
| hidden host and dropped sizes | line removed in `dropSizesOlderThan` | failed, see above |
| the same, on `c925b7fe` alone with its own code | line removed | failed with the same `answers` assertion, two older tests failed too |
| frame drawn during an arrival | line removed in `measureOnArrival` | failed, see above |

On `c925b7fe` alone with the new test and the line in place, the per commit check passed. No test that counts frames changed with 8 turns. The test "given a shown screen, when a value changes and no size, then it is shown before any frame is drawn" passes.

## Finding 3, what was tried

First a dispatcher that runs its newest task first replaced the dispatcher in the screen tests and in the scene helpers, and both consumer and contract JVM tests ran with no change, with `:93` set to `true` and with `:106` removed. The same 10 of 573 tests failed in all three runs. Under that order a `yield()` resumes itself at once, so the turns run nothing. The scene also kept its own effects in first in order.

For `:106`, a component effect queues one frame and then writes. The frame runs between two turns, and without the line the old height is reported. This fails on plain `Dispatchers.Main`, so the kept test uses no special dispatcher. It does need a frame to be drawn from a queued task during an arrival. I did not check on a device whether `AndroidUiDispatcher` can do that.

For `:93`, six probes compared the order of reports and answers for documents replaced in a kept slot: a hidden host, a live screen one frame behind, and three documents in a row, each on `Dispatchers.Main` and on the newest first dispatcher. The messages were the same with and without the line. Nothing was changed for `:93`. The early return and `forgetSizes()` are as they were.

## Commands

| Command | Where | Exit |
|---|---|---|
| `./gradlew :consumer:jvmTest --tests '*MeasureOnArrival*' --tests '*PendingHost*' --tests '*PendingMeasure*' --tests '*NotMeasured*' --tests '*StateWrites*' :contract-tests:jvmTest` | finding 1, before commit | 0 |
| `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest :contract-tests:detekt` | `dbfd354`, `8ba35ee`, `3814aff`, folded `c925b7fe` and `615c2922` | 0 each |
| `./gradlew :consumer:compileAndroidDeviceTest` | `3814aff` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | `3814aff` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" |
| `python3 .ai/scripts/check-links.py` | `3814aff` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | `3814aff` | 0 |

## Skipped

Device tests and a run on a phone: there is no device. The six further turns are counted on the JVM only.

## Noticed, not changed

`.ai/skills/system-architecture/SKILL.md` still says the effects run "up to their first wait" and does not name the limit of seven handoffs. It was not in the list of exact texts.

## Open questions

1. `615c2922` with the `:106` test is 1,222 lines, over 1,200. Choice: keep the test, as the brief asks for it, in its own commit `3814aff`. Dropping that commit gives 1,198 and leaves `:106` without a test.
2. The `system-architecture` sentence above. Choice: left as it is.
