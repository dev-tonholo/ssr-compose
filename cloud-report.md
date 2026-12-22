# Repair of the contract documents, item #194

All eight findings held against the code. Each is fixed in the commit of its document.

## Commits

Branch `docs/194/contract-text`, base `32636dd5`, last commit `a5353e32` (was `26f6adcc`). Same six messages.

- `18c1a6a` docs(spec): correct the producer contract to match the code
- `487d9fe` docs(spec): correct the consumer contract to match the code
- `0ab8555` docs(spec): mark the unbuilt parts of the messages contract
- `6a37374` docs(spec): mark the unbuilt parts of the font bundle contract (no change)
- `c3196f2` docs: correct the limitations to match the code
- `a5353e3` docs(spec): mark the quickstart steps that are not built yet

## Findings

1. The sentence on text with no family now comes before the T128 note. `DocumentFonts.kt` maps a null name to the bundled Roboto.
2. `sceneTaskLimit` is marked as not built. `ProducerLimits.kt` has no such property.
3. The sentence now says the bridge function exists when the slot passes one text. `toBridgeParameter()` returns null for other shapes.
4. The notes name T069, T079, T093, T094 and T097, T125 slice 11 part B. I checked each in `tasks.md`.
5. The note now says that the sample screen is not built. I removed T075 from it: it builds the consumer checker and renderer, not the sample screen. T079 builds the screens and T080 runs the step.
6. Added a T067 note. `ScreenReader.kt` sends `callbacks = emptyMap()`.
7. Added a T065, T066 note before the two example screens.
8. "Last reviewed" is 2026-12-21.

## Commands

- `git commit --fixup=<sha>`, five times, then `GIT_SEQUENCE_EDITOR=true git rebase -q -i --autosquash 32636dd5`: exit 0
- `python3 .ai/scripts/check-links.py`: exit 0 (284 links, 0 broken)
- `python3 .ai/scripts/sync-agents.py --check`: exit 0
- `git range-diff 32636dd5..26f6adcc 32636dd5..a5353e32`: exit 0, shows only the changes above
- `git diff --stat 32636dd5`: exit 0, the same six Markdown files
- `git push --force-with-lease ... origin docs/194/contract-text`: exit 0

One stray `cat` redirect to an unset variable printed an error before the edit script. It changed nothing.

## Skipped

No Gradle build and no tests: the change is sentences in Markdown, and the brief says nothing is built. No new tests, so there is no red output.

## Noticed and not changed

The two example screens also pass `count = state.count`, a number. Created bridges do not take numbers yet. The paragraph "App components through the bridge" in the same file already says that only text values are built.

## Open questions

None.
