PASS

Review of `fix/35/scroll-offset` at `437eff0` against base `32636dd5`. No critical, major or medium finding. Three minor findings and one older fault that is worth an issue. No device or emulator was used.

## Findings

### 1. Minor: a `required*` size right after the scroll loses its centring

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScrollReading.kt:17` and `ScreenReader.kt:254`.

Compose centres content that reports a size outside its constraints. The offset is part of the position of the content's box, and the children are now measured from that box, so the offset is dropped. The old code kept it.

Case: `Column(Modifier.size(50.dp).verticalScroll(state).requiredWidth(80.dp))` with 40 dp boxes, at scroll 0. The server shows them at x -15. The old reader sends x -15. The head sends x 0.

Proof: a throwaway reader probe at density 2, run on the old reader and on the head.

| Modifier after the scroll, at scroll 0 | old reader | head |
|---|---|---|
| `requiredWidth(80.dp)` | x -15 | x 0 |
| `requiredWidth(20.dp)` | x 15 | x 0 |
| `requiredHeight(20.dp)` | y 15 | y 0 |

It needs a `required*` size (or a custom layout that reports a size outside its constraints) directly after the scroll, so it is rare. Suggested fix, not tried: take the cross axis from the viewport's box, and the scroll axis from the content's box only when the content's box is longer than the viewport's along that axis. Add one test for the `requiredWidth` case.

### 2. Minor: one new test has no `// Arrange`

`producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScreenReaderTest.kt`, "given an app component in a moved scroll". `testing.md` rule 4 asks for three parts in every test.

### 3. Nit: a parameter that never changes

Same file, `verticalScrollOfRows(x: Float)` is always called with `x = 0f`.

## Older fault, worth an issue: two scrolls that share one `ScrollState`

`ScrollReading.kt`, `readScroll`: the content size is the viewport plus `ScrollState.maxValue`, and the container measured last sets `maxValue`. Run with two 50 dp columns, one with 3 rows of 40 dp and one with 6:

| Order | Sent for the 3 rows | Sent for the 6 rows |
|---|---|---|
| short first, long second | content height 240 (should be 120) | 240 |
| long first, short second | 120 | content height 120 (should be 240), rows up to y 200 |

In the first order the device scrolls on into empty space. In the second the device cannot reach the last rows. The old reader sends the same content sizes, so this delivery did not add it. It is worth an issue: sharing one state is a normal way to keep a header and rows in step. The content's box that this change now finds has the right size for each container, so the fix is small: take the content size from it.

## The points to look at first

1. `first` cannot throw in any case tried. In Compose UI 1.13.0 `layoutInfo.coordinates` is the node's inner coordinator, `parentCoordinates` is `wrappedBy`, and a modifier's `coordinates` is the coordinator of its node. `ScrollNode` is a layout modifier, so it has its own coordinator, which always wraps at least the inner one. Probed with no throw: nothing after, padding before, after and both, `clickable` with and without a role, `background` before and after (refused as `ScrollWithDecoration`), plain and merging `semantics`, `offset` before and after, `graphicsLayer` before, after and on a parent (refused, except a layer that changes nothing), a `layout` that never places, `requiredWidth`, `requiredHeight`, `width`, `wrapContentSize`, zero size, no children, a scroll in a component slot, a scroll modifier on a component, right to left.
2. Consistent. A producer-to-device probe compared the consumer's drawing with the same composable drawn by plain Compose: vertical and horizontal, left to right and right to left, reversed or not, started at 0 and 70 px, padding before and after, densities 1, 2.625 and 3. All 48 cases matched at both scroll ends. All 24 unreversed cases also matched at the start. The reversed ones open at the other end, as documented. On the old reader most moved or reversed cases did not match.
3. Right. A scroll nested in a scroll (same and crossed directions, both moved) and a scroll inside a measured component slot in a moved scroll keep their places.
4. No double mistake. The consumer places the children of a scroll with `place`, which does not mirror (`PlacedNodes.kt`, `ScrollWindow.kt`), and `horizontalScroll` mirrors the content as a whole. So the document's x must be the x inside the mirrored content, which the head sends. With the old reader a right to left horizontal scroll opens with no item visible on the device, even from position 0. With the head it matches Compose.
5. Stable. A probe with fractional sizes, paddings and a nested scroll read 320 scroll positions at densities 1, 2.625 and 3, both layout directions, reversed or not. None of the 12 combinations gave a different document.
6. The sentence in `docs/limitations.md` matches the desktop probe: the device opens at the start, which is the right side for a right to left horizontal scroll.
7. See the section above.

## Checks

The item brief is done: the reader, each listed test, the live screen test, the two docs sentences and the commit message. Nothing outside the scope changed.

Callers and readers: only `readScrollIn` calls `contentBox`. The consumer's scroll index and window read the new positions and already handle mirrored rows. The content size is computed as before.

Tests were broken once more, each undone with `git checkout` of the producer sources:

- old `parent = box` in `readScrollIn`: 11 of 39 failed, all 11 new tests.
- `.first()` in `contentBox`: only "the padding stays in its content" failed.
- a box's children placed in the box's parent: only "the text keeps its place in the box" failed.

Commits: one, so it was checked as the head. Its author and committer are the repository owner, and the message is one line with no trailer.

Rules: no `!!`, wildcard import, new comment beyond one KDoc, or `java.util.concurrent` in the difference. detekt ran in the full check.

Documents: a search of `specs/`, `docs/` and `.ai/` for scroll state, scroll position and `reverseScrolling` found no sentence that is now wrong.

The worker's report matches what was run here, including the red count and the right to left fault on the base.

## Commands on `437eff0`

| Command | Exit |
|---|---|
| `./gradlew :producer:test --tests '*ScreenReaderTest' --tests '*LiveScreenTest' --rerun` | 0 (39 tests) |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (root user) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The checkout started at a later `main` commit (`0704249`), not at the head. A first run of the tests and the full check was made there by mistake, is not counted, and was repeated on the head. The probe columns marked "old reader" use the old line `parent = box`. All probes and breaks were removed.

## Skipped

- Anything that needs a device or emulator.
- `functionalTest`, as the common rules say.

## Open questions

None.
