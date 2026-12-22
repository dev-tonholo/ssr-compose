# Run report: 346 stack last points

## Result

The three repairs are done and pushed on `crew/346-stack-last-points`. The base is `538dded6547936f8fbb2923de203f01201f8f556`. `crew/346-stack-bots` had no newer commit when checked near the end of the run.

Two pull requests are over 1,200 lines. Both were already over before this run. See "Line counts".

## Commits

| Commit | Subject |
|---|---|
| af3407f | fixup! fix(consumer): drop the sizes of a held document measured before a state write |
| d1d3af7 | fixup! perf(consumer): measure and decide on a pending document when it arrives |
| accd805 | fixup! test(consumer): measure a held document on a device while its parent is hidden |

The last code commit is `accd805`.

- The device test takes both expected sizes from the density of the rule. `wholePixels` is now once in `testing/WholePixels.kt`, used by `HiddenHostDeviceTest` and `ConfirmedShowDeviceTest`.
- Rule 3f, the R20 design note, ADR 0039, the system-architecture skill and `docs/limitations.md` say what the brief asked.
- In the design note, "It is not taken when a component was seen writing state" also had the old meaning, so it is repaired too.
- In the design note, the three sentences about which writes count stand after "waits for the next frame too". Put before it, the "So" of that sentence would have pointed at the wrong thing.
- The sub-point of rule 3f was written by the #517 commit, but "such a write" has its antecedent only in the #518 text. So the #517 fixup says "a write of Compose state that can come from an app component", and the #518 fixup shortens it to "such a write". Every folded commit reads right.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :consumer:compileAndroidDeviceTest :consumer:detekt --configuration-cache` | 0, after many 429 answers from Maven Central, with a wait of two minutes between tries |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py` and `--check` | 0 and 0 |
| `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash f5af05a9fcd2b8c50247b6551729b00bd8afce7f` in a throwaway worktree | 0, and the folded tree equals the head tree |
| `./gradlew :consumer:jvmTest :consumer:detekt :contract-tests:jvmTest --configuration-cache --continue` on folded `97b60c8` (#517 repair) | 0 |
| The same on folded `25b2477` (#518 repair) | 0 |
| The same on folded `2ce998c` (#519 repair) | 0 |
| `./gradlew :consumer:compileAndroidDeviceTest --configuration-cache` on folded `2ce998c` | 0 |

The `git grep` of the brief shows only sentences with the new meaning, and one unrelated test name in `HandledFramesTest.kt`.

## The density check

A throwaway desktop test in the worktree, with a copy of the function, was run with `:consumer:jvmTest --tests` and then removed. Exit 0.

```
density=2.625 100->100.190475 60->60.190475
density=3.0 100->100.0 60->60.0
```

## Skipped

- Nothing ran on a phone or an emulator. The two tests of `HiddenHostDeviceTest` and the test of `ConfirmedShowDeviceTest` were only compiled.
- So there is no red output and no break run for the changed device tests. No new test was added.
- The full check of the common rules was not run, as the brief allows.
- The claim about `Dispatchers.Main` and `AndroidUiDispatcher` was not checked again. The text says how it was shown.

## Line counts

Added plus removed lines per folded commit.

| Pull request | Before this run | Now |
|---|---|---|
| #511 | 689 + 100 = 789 | 789 |
| #517 | 149 + 422 + 641 = 1,212 | 1,212 |
| #518 | 1,233 | 1,235 |
| #519 | 252 + 189 + 40 = 481 | 252 + 206 + 40 = 498 |

The two lines added to #518 come from the sub-point of rule 3f, changed in both #517 and #518. Writing "such a write" straight into the #517 fixup would remove them, but #517 alone would then point at nothing. It would not bring #518 to 1,200. The other sentences replace lines that #518 already changed, so shortening them does not lower the count.

Lines of #518 that could move to #519, not moved: the R20 design note `R20-measuring-on-arrival.md` (23), its section in `research.md` (10) and the change in `R20-one-frame-in-flight.md` (2). That is 35 lines and gives 1,200.

## Noticed and not changed

- #517 is 12 lines over 1,200. The brief speaks only about #518, and this run added no line to #517.

## Open questions

- Are #517 at 1,212 and #518 at 1,235 accepted? Choice taken: moved nothing, as the brief says.
