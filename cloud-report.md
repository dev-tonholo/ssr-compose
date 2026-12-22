# #346 stack bots: repair report

## Result

All seven repairs are done on `crew/346-stack-bots`. Every claim was right. Nothing was folded.

- Base: `3b7c275e96a9cd91ec951c8afccba44855a7f4f6`. Last code commit: `538dded`.
- The autosquash onto `f5af05a9` applies, and its last tree equals the head.
- #518 is at 1,233 lines, 33 over the limit. See open question 1.

## Commits

13 `fixup!` commits, by the commit they repair:

| Repairs | Fixups |
|---|---|
| `fb6ed00e` (#511) | `41f3f4a` |
| `af0bab10` (#517) | `02b1357` `7969d8b` `5cac212` `c123a90` `df9dc24` `538dded` |
| `aa07fc1c` (#518) | `e211a64` `a054209` `09482fe` `4776248` |
| `bdb715ac` (#519) | `9ce6d1f` |
| `3b7c275e` (#519) | `aa1083c` |

Some fixups do not build alone. `c123a90` reads a field with the type it has at `af0bab10`, and `4776248` adapts it to the head. Only the nine folded commits were checked one by one.

## What changed

1. `PendingHost` is wrapped in `key(measure)`. The body moved to `KeyedPendingHost`, so that the fold has no conflict. The test that keeps state across a replaced document still passes. New test file `SsrScreenReplacedWhileHiddenTest`, and `GoneHost` is now internal.
2. A kept slot now gets the written-state check and one more measure at most. This needed two things the brief did not name:
   - A slot that a layout took over has a handle that counts no placeables, so the old condition skipped the check in the most likely case.
   - Measuring such a slot again marks the document as measured by a layout, so the mark is cleared before the second measure.
   New test file `SsrScreenKeptSlotTest`, because `SsrScreenNotMeasuredTest` went over detekt's class size limit. `dropSizesOlderThan` is replaced at the head by `forgetSizesOlderThan`, to stay at 11 functions.
3. and 4. The contract texts are in. See open question 2 for where. R20 and `docs/limitations.md` now say the same, and R20 also says that a kept slot is checked.
5. Weak tests repaired, all written by `aa07fc1c`:
   - `MeasureOnArrivalTest`: "a held document, when the screen closes" (the one named), "no off-screen component is left" (ignored wait), "its component composed once" (ignored wait, and one composition holds even with no answer).
   - `PendingMeasureTest`: "a component with an unreadable value" (empty list holds if nothing composed), "a live screen one frame behind" (holds if the document was dropped).
6. The wrapped connection is built before the `launch`.
7. The test now checks that the frame was drawn during `follow`, keeps the scene open until the grown size arrives, and checks that nothing came before it. The same weakness was in "a document replaced while its effects run" and "a screen closed while the effects run": their empty `reported` list could only fill in a frame. `Arrival.run` now draws frames after `follow` (in the `aa07fc1c` fixup).

`ADR 0039` and the KDoc of the class `PendingMeasure` were read and needed no change. No test that counts frames changed. The visible host still measures a document once.

## Red output and breaks

| Test | Break or missing fix | Failed assertion |
|---|---|---|
| replaced while hidden | before the fix, and again with `key(measure)` replaced by `run` | `expected:<[1, 1]> but was:<[1, 0]>` on `livesAfter` |
| new card grows as measured | before the fix, and gate opened after the first `measureAll` | sizes `expected 60.0 but was 40.0` |
| new card grows, slot a layout used | handle asked for placeables | `expected 60.0 but was 40.0` |
| new card grows, slot a layout used | `measuredByLayout = null` removed | `expected [60.0] but was []` |
| card writes at every measure | before the fix, and gate opened | `expected:<2> but was:<1>` on `passes` |
| screen closes | `canMeasure` returns false | `assertTrue(composed)` was false |
| no off-screen component left | `canMeasure` returns false | `assertTrue(reported)` was false |
| composed once | a held "no" is not published | `assertTrue(answered)` was false |
| unreadable value | `canMeasure` returns false | composed `expected:<1> but was:<0>` |
| live screen a frame behind | the held branch drops the document | `assertNotNull(held)` |
| replaced while effects run | a replaced document is held | `reported` `expected:<[]> but was:<[Measurement 40.0]>` |
| screen closed while effects run | `release` does not dispose | `reported` `expected:<[]> but was:<[Measurement 40.0]>` |
| frame drawn during arrival | `sizesReady.value = false` removed from `measureOnArrival` | list before the grown size `expected:<[]> but was:<[Measurement 40.0]>` |
| slot component that grows (contract) | producer start delayed by 2 s, before the fix | `UninitializedPropertyAccessException: recording` |

The contract test passes with the same delay after the fix. The two rows about a slot a layout used are now one test that runs both kinds of kept slot. The first version of the fix for 2 failed it, and that is how the second gap was found.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :consumer:jvmTest :consumer:detekt --configuration-cache --continue` on the head | 0 |
| `./gradlew :contract-tests:jvmTest :contract-tests:detekt --configuration-cache --continue` | 0 |
| On each of the nine folded commits: `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest :contract-tests:detekt --configuration-cache --continue` | 0, nine times |
| `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash f5af05a9` in a throwaway worktree | 0, same tree |
| `./gradlew :consumer:compileAndroidDeviceTest --configuration-cache` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only the expected test |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The one failure is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (61 tests, 1 failed in that module).

The full check took several tries. Maven Central answered 429 for one jar. The configuration cache then replayed that failed download, so `.gradle/configuration-cache` was deleted. Two Gradle builds also overlapped once by mistake, which damaged the test results of `:producer-text-layoutlib`. The results above come from a later run with nothing else running.

## Folded sizes

| Commit | Lines | Pull request | Total |
|---|---|---|---|
| give the pending screen a slot of its own | 689 | #511 | 789 |
| publish a pending document after the session is ready | 100 | | |
| record the states written while a block runs | 149 | #517 | 1,198 |
| measure a held document also without a measure pass | 422 | | |
| drop the sizes measured before a state write | 641 | | |
| measure and decide when it arrives | 1,233 | #518 | 1,233 |
| draw a slot component that grows | 252 | #519 | 481 |
| measure a held document on a device | 189 | | |
| report no size from before a write | 40 | | |

Pull request totals are the diff of the whole range, so they can differ from the sum of the commits.

## Skipped

Device tests and a run on a phone: there is no device. The device test sources only compile.

## Open questions

1. #518 is over by 33 lines. It could move the test "given a later measure that waits, when the document is replaced, then the new one is measured once", with its helpers `CountedBox` and `OnlyWhile`, from `PendingMeasureTest` to #519. Choice: not moved.
2. The texts of 3 could not go where the brief put them. Rule 3f and the point of rule 13 are one line each, and `aa07fc1c` rewrites both, so an edit there in `af0bab10` cannot fold. Choice: `af0bab10` adds each text as its own point under the same rule. The `aa07fc1c` fixup removes its own duplicate sentence from 3f. The rule 13 text became "For a pending `Screen` that the consumer does not show, a measurement that rule 3f drops does not count.", since "here" had no referent in a separate point.
