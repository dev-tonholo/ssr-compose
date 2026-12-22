PASS

Second review of `fix/35/scroll-offset` at `4a4d732` against base `51f0fcb`. No critical, major or medium finding. One minor finding and two nits. No device or emulator was used.

## Findings

### 1. Minor: no test protects the cross axis of a horizontal scroll

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScrollReading.kt:30`.

The code is right today. A change that takes `y` from the content's box in a horizontal scroll would not be seen.

Proof: with `origin = if (vertical) Offset(x = 0f, y = start.y) else start,` the whole of `./gradlew :producer:test` passes (exit 0, 0 failed). The three "required wider or narrower" tests are all vertical scrolls.

Fix: one test with a horizontal scroll and `requiredHeight(80.dp)` or `requiredHeight(20.dp)` after it, where the content is longer than the viewport. The probe saw y -15 and y 15 for a 50 dp viewport.

### 2. Nit: the limitations text does not name a shared `ScrollState`

`docs/limitations.md:98`.

Two containers that share one `ScrollState` (a header and its rows) move together on the server. On the device each has its own `rememberScrollState()` (`consumer/.../DrawnDocument.kt`, `ScrolledNodes`), so they move apart. This is older than the delivery and the sentence that is there is right. It was not run on a device.

Fix: add "Containers that share one `ScrollState` on the server scroll on their own on the device."

### 3. Nit: bare numbers in the new tests

`producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScrollReadingTest.kt`: `-15f` and `15f` are written in the expected values. The rules ask for no magic numbers. detekt passes. Fix: name them, or write them from the viewport and content sizes.

## The points to look at first

1. `first` did not throw in any case tried, and the positions matched where Compose places the boxes. Cases, vertical and horizontal: no modifier after the scroll, two paddings, `offset` both ways, a `layout` that places at a negative position, one that reports half the height, one that reports zero, an identity `graphicsLayer`, padding with `offset`, `semantics`, `clickable`, `testTag` and `zIndex`, `wrapContentSize(unbounded = true)`, `requiredSize` large, small and zero, `fillMaxSize`, `heightIn`, an intrinsic height, a `LookaheadScope`, padding before the scroll, no children. Also a horizontal scroll in a vertical one with a centered height, a vertical one in a horizontal one, and a scroll in a measured slot of an app component inside a moved scroll. A translating `graphicsLayer` and `animateContentSize` are refused as `GraphicsLayer`. A `layout` that never places its child gives no scroll node at all, through the unchanged `isPlaced` check.
2. The box of the content is the right length for the device. With one container per state, no case above showed a length that Compose does not scroll to. At density 2.625 the content is 249 px, which is where the last box and the padding end. The two lengths differ when two containers share a state, and there the box is right. A content placed outside its own box keeps the length of the box, and the server cannot scroll past it either. A content of 200040 dp is refused as `OutOfBounds`. An infinite size was not probed.
3. Right. Both orientations, left to right and right to left, reversed or not, at 0 and 25 px, with a cross size of 20 and 80 in a 50 viewport: the document matched the drawn position each time. Content narrower or wider than the viewport on the scrolling axis of a horizontal right to left scroll matched too.
4. Right. A live screen at density 2.625, both directions, reversed or not, moved one horizontal and one vertical scroll to 1, 17, 100, the end, 3 and 0 px: no new frame. Then rows were added and removed while moved: each new document placed the content from its start.
5. The sentence is right: the device opens at the top or the start side, also right to left with `reverseScrolling`. It would be useful to name the shared state too (finding 2).

## Checks

The item brief is done: both new behaviours, the two test cleanups and the two docs files that could go stale. Nothing outside the scope changed. The added and removed lines of `51f0fcb..4a4d732` are the same as those of `32636dd..6192f61`, so the move onto the new `main` changed nothing.

Callers and readers: only `readScrollIn` calls `contentBox` and `readScroll`. The consumer reads `contentWidth`, `contentHeight` and the child positions as before. The reader no longer reads `ScrollState.maxValue`, and a live screen still renders again after a move and after a content change.

Each suspected fault was probed with temporary tests, which were removed.

Tests were broken one at a time, each undone by writing the file back:

| Break | Failed | Which |
|---|---|---|
| cross axis from the content's box | 3 | the three "required wider or narrower" tests |
| position from the content also when not longer | 2 | the two "stays centered" tests of short content |
| start always the viewport's | 12 | the moved, reversed and right to left tests, and the live screen test |
| children read in the viewport box | 12 | the same set |
| no viewport minimum for the length | 2 | the two tests of short content |
| length from `ScrollState.maxValue` | 2 | the two shared state tests |
| innermost coordinates instead of the scroll's child | 1 | "the padding stays in its content" |
| horizontal cross axis from the content's box | 0 | finding 1 |

Commits: `2ef6273` passes `:producer:test` and `:producer:detekt` alone, and `4a4d732` passes the runs below. Both messages are one line with no trailer, and author and committer are the repository owner.

Rules: no `!!`, wildcard import, `java.util.concurrent` or comment beyond KDoc in the difference.

Documents: a search of `docs/`, `specs/`, `.ai/`, `README.md` and the KDoc in `core` found no sentence that is now wrong. `research.md` was left out, as the first item brief asks.

## Commands on `4a4d732`

| Command | Exit |
|---|---|
| `./gradlew :producer:test --rerun :producer:detekt --rerun :contract-tests:jvmTest --rerun --configuration-cache` | 0 (617 producer tests, 9 contract tests) |
| `./gradlew :producer:test --rerun :producer:detekt --rerun --configuration-cache` on `2ef6273` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (root user) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

A first run of the required command exited 1 because a probe file was added to the tree while it ran, and detekt read it. It is not counted.

## Skipped

- Anything that needs a device or emulator.
- `functionalTest`, as the common rules say.

## Open questions

None.
