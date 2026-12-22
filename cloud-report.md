# Item #484: scroll offset repair

All four points of the brief are done. Branch `crew/us1-scroll-offset-repair`, last code commit `6192f61`, on top of `437eff09`.

The full check fails only on the test that the common rules allow to fail under root.

## What was done

An earlier run stopped at a usage limit and left three commits. Their whole difference was read against the brief.

- The reader code fits the brief. It was not changed.
- Findings 2 and 3 of the review were still open. `6192f61` adds the missing `// Arrange` and removes the parameter of `verticalScrollOfRows`.
- `6192f61` also tidies `ScrollReadingTest.kt`: clearer test names, one constant no longer named for a width where it is a height, and no bare expected lengths.

| Commit | Message |
|---|---|
| `4894330` | `fix(producer): keep content centered across a scroll` |
| `7cd7e68` | `fix(producer): size each scroll by its own content` |
| `eb1b17b` | `test(producer): cover a narrow horizontal scroll` |
| `6192f61` | `test(producer): follow the test layout in the scroll tests` |

The reader no longer reads the `ScrollState`. The content length is the length of the content's own box, never less than the viewport.

## Old and new values

Values are in dp. "Old" is the producer source of `437eff09`, "new" is `6192f61`. "Drawn" is where Compose places the box, from `onGloballyPositioned` in a temporary probe. The document holds positions from the content start, so a moved scroll is drawn higher than it is sent.

| Case | Old sent | New sent | Server draws |
|---|---|---|---|
| `requiredWidth(80.dp)`, scroll 0 | x 0 | x -15 | x -15 |
| `requiredWidth(80.dp)`, moved 100 px | x 0 | x -15 | x -15, moved up 50 |
| `requiredWidth(20.dp)`, scroll 0 | x 0 | x 15 | x 15 |
| `requiredHeight(20.dp)`, vertical scroll | y 0 | y 15 | y 15 |
| `requiredWidth(20.dp)`, horizontal scroll | x 0 | x 15 | x 15 |
| shared state, 3 rows then 6: content height | 240, 240 | 120, 240 | rows end at 120 and 240 |
| shared state, 6 rows then 3: content height | 120, 120 | 240, 120 | rows end at 240 and 120 |

## The "when stuck" condition

The content box length was compared in pixels with viewport plus `maxValue`, one state per case, in a temporary probe. 1,296 cases: both orientations, reversed or not, densities 1, 2.625 and 3, both layout directions, 0, 1 and 3 items, fixed and wrapping size, and nine modifiers after the scroll (padding, fractional padding, required sizes, padding around a required size, `wrapContentSize`, a fractional `size`). No case differed.

## Red output on the `437eff09` sources

The tests of `6192f61` with `producer/src/main` taken from `437eff09`. `./gradlew :producer:test` exit 1, 607 run, 7 failed, all in `ScrollReadingTest`.

| Test | Expected | Was |
|---|---|---|
| given a scroll of content required wider than its viewport | child x -15 | x 0 |
| given a moved scroll of content required wider than its viewport | child x -15 | x 0 |
| given a scroll of content required narrower than its viewport | child x 15 | x 0 |
| given a scroll of content shorter than its viewport | child y 15 | y 0 |
| given a sideways scroll of content narrower than its viewport | child x 15 | x 0 |
| given a short and then a long scroll sharing a state | `[120.0, 240.0]` | `[240.0, 240.0]` |
| given a long and then a short scroll sharing a state | `[240.0, 120.0]` | `[120.0, 120.0]` |

## Breaks

Each break was made in `ScrollReading.kt`, run with `./gradlew :producer:test` (exit 1 each time, 607 run) and undone with the reverse edit.

| Break | Failed | What failed |
|---|---|---|
| cross axis taken from the content's box | 3 | the three "required wider or narrower" tests: x 0 instead of -15, -15 and 15 |
| content's position used also when it is not longer | 2 | both "stays centered" tests for short content: the child is not at 15 |
| start always taken from the viewport | 12 | the moved, reversed and right to left tests of `ScreenReaderTest` (for example `(0.0, 100.0)` expected, `(0.0, 50.0)` was), the live screen scroll test and the moved `requiredWidth` test |
| length without the viewport as a minimum | 2 | both short content tests |
| length from `ScrollState.maxValue` again | 2 | shared state: `[240.0, 240.0]` and `[120.0, 120.0]` |
| length always the viewport | 15 | every test with content longer than its viewport, shared state gives `[50.0, 50.0]` |

## Commands

| Command | Exit |
|---|---|
| `./gradlew :producer:test :producer:detekt --configuration-cache` on `4894330` | 0 |
| the same on `7cd7e68` | 0 |
| the same on `eb1b17b` | 0 |
| the same on the tree of `6192f61` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `6192f61` | 1 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The only failed test of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (root user).

## Skipped

- Anything that needs a device or emulator, so no visual check on a running app.
- `functionalTest`, as the common rules say.

## Noticed and not changed

- `docs/limitations.md` and the KDoc of `readScroll` were checked. Nothing is stale.
- On the device, two containers that share one `ScrollState` on the server now have the right length each. By design of the document they should still scroll on their own there, because nothing sends that they are linked. This was not run on a device, and `docs/limitations.md` does not say it.

## Open questions

- Should `docs/limitations.md` say that scroll containers sharing a `ScrollState` do not move together on the device? Choice taken: not added, because this repair does not change that behavior and the brief only asked to check for stale text.
