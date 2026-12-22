PASS

Review of the near-row search: `06972c5c` in full, and what `c7d7c886` to `285aa3c6` do with the search. No critical, major or medium finding. I found no case where the placed children differ from a plain loop. There is no worker report for this item.

## Findings

1. Minor, `specs/001-consumer-catalog-bridge/research.md:4135`. The line still says the index is "two `FloatArray`s of the child count (16 KB for 2,001 children) and one pass to fill them". `06972c5c` made it an `IntArray` and three `FloatArray`s, filled after a sort. Case: a reader sizes the index for 2,001 children and gets 16 KB where it holds 32 KB, plus the garbage of the sort. Proof: `ScrollIndex.of` in the source. A probe measured 488 KB allocated to build one index of 10,000 children in document order (547 KB shuffled), and 0.2 to 1.8 ms. Fix: "four arrays of the child count (32 KB for 2,001 children), filled after one sort".
2. Minor, `specs/001-consumer-catalog-bridge/research.md:4133`. "It allocates the list of their positions, a few hundred bytes". Measured: 1,208 to 1,239 bytes per search for 91 near rows, because the list starts at 64, grows to 128 and is then copied. It grows with the near rows. Fix: "about 1.2 KB for 90 near rows".
3. Minor, `specs/001-consumer-catalog-bridge/measurements.md:1250`. "runs once per scroll step and never in an update". An update that moves, resizes or adds a row places again and searches once. Proof: a `println` in `childrenBetween` and four updates of a scroll of 100 rows printed no search for a content change, and one each for a move, a resize and an added row. Fix: "and not in an update that changes no box, such as the ones measured here".
4. Nit, `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/ScrollIndex.kt:7`. "never looks at the others": the search does look at some far children on its way down (about log n for each one found, as `research.md` says). Fix: "without looking at most of the others".

## Points to look at first

1. Against a plain loop. In a real desktop scene, comparing labels, their order and their positions in px: 4,340 checks over 140 random scrolls with updates (vertical, horizontal, right to left, densities 0.75, 1, 1.3312, 1.5, 2.625, 2.975 and 3.5, height 0, negative positions, overlaps, a child as long as the content), and 1,300 checks at one-pixel steps: 0 differences. A second probe on the index with the rounding of `NearBand`, at every px within 2 of each edge, at positions from -100,000 to 100,000 dp and 11 densities: 114,194 checks, 0 misses. The scene probes fail when the sort is removed, when `latestEnds` ignores the halves and when `x` is ignored, so they can see a difference.
2. Two documents. I found no way to a position out of range. `PlacedGeometry.hasSameWindowAs` does not compare the index, so an old index can stay when no box changed; it then holds the same numbers in the same order. An index is reused only for the same node instance (`ReconcileResultAssembly.kt:95-96`). With that check removed, the random probe crashed with `ArrayIndexOutOfBoundsException: Index 9 out of bounds for length 9`, and `given a scroll whose children changed...` failed, so the check is needed and tested. With it, updates that add and remove rows, with and without a new content size, did not crash or differ.
3. Order. Positions are sorted, so placement follows the document. The semantics order that the probe compared is Compose's drawing order. Without the sort both probes and two `ScrollIndexTest` tests fail.
4. Cost. JVM, 91 near rows, best of 7 rounds of 100,000:

   | children | document order | search | bytes per search |
   |---|---|---|---|
   | 1,000 | in order | 0.73 µs | 1,208 |
   | 1,000 | reversed | 0.93 µs | 1,208 |
   | 1,000 | shuffled | 1.29 µs | 1,239 |
   | 1,000 | two columns | 0.87 µs | 1,227 |
   | 10,000 | in order | 0.65 µs | 1,208 |
   | 10,000 | reversed | 0.70 µs | 1,208 |
   | 10,000 | shuffled | 1.29 µs | 1,239 |
   | 10,000 | two columns | 0.84 µs | 1,227 |

   The old binary search and its loop took 0.06 µs. So "about 1 µs" against "0.1 µs before" in `measurements.md` is honest. With all 10,000 shuffled children near at once, one search took 114 µs, most of it the sort of the positions; I did not treat this as a problem next to placing 10,000 children. No phone figure was checked.
5. Questions, not findings. Would `MutableIntList` from `androidx.collection` do the work of `FoundChildren`? I did not check that the version here can sort it or that the module may declare it. A sorted list with a running maximum of the ends and one binary search is shorter to read, but a long background child would make it scan every child again, so I would keep the tree.

## Checks

1. The item: the search finds far-apart children in any order, runs once per placement pass, keeps the one px margin, and `childCount` is gone. Nothing outside it changed in `06972c5c`.
2. Callers: `ScrollIndex` has one reader, `NearBand`, and one builder, the reconciler. Empty scroll, 0 and 1 near rows, many near rows and very far positions behave.
3. Proofs are under each finding.
4. Tests of `06972c5c`: each new or rewritten test failed under at least one break, listed below. None copies a constant or list of the source.
5. Each code commit passes alone, see Commands. `566d05e` and `285aa3c6` change only documents.
6. Rules: four one-line commit messages with no body, author and committer the owner. I saw no `!!`, wildcard import or `java.util.concurrent` in the diff of the search; `detekt` passes.
7. Documents: findings 1 to 3. I found no other text that still describes the two sorted arrays or `ordered`.

Breaks, each undone, run against `ScrollIndexTest` (and, for the first nine, `ScrollWindow*Test`). Short names of the failing tests:

| break | failing assertions |
|---|---|
| no sort of the positions | rows out of order (`[0, 2, 4]`), boxes at random places |
| `>= end` to `> end` | ends where the stretch starts or starts where it ends (`[2]` got `[2, 3]`), tall child, before or after |
| `> start` to `>= start` | tall child (`[0, 4]`) |
| latest end of the middle child only | tall child, changed children get a new index, random boxes, 8 `ScrollWindowTest` and `ScrollWindowDensityTest` cases and more |
| the list does not grow | many children in one stretch, 3 density tests |
| always `y` | horizontal scroll (`[1, 2]` got `[]`), right to left and horizontal window tests |
| always reuse the index | changed children get a new index (`expected not same`) |
| never reuse the index | unchanged scroll keeps the same index (`expected same`) |
| no 1 px margin | `a row ending one px past the band start` |
| no stop at `starts[middle] >= end` | a stretch of a column (`[1, 2, 3]`), only the first and the last child, and 5 more |
| no empty-range guard | scroll with no children (`ArrayIndexOutOfBoundsException`), and the rest with `StackOverflowError` |

## Commands

All with `LANG=C.UTF-8 LC_ALL=C.UTF-8`.

| command | on | exit |
|---|---|---|
| `./gradlew :consumer:jvmTest :consumer:detekt --configuration-cache` | `285aa3c6` | 0 |
| `./gradlew :consumer:jvmTest :consumer:detekt --configuration-cache --rerun-tasks` | `06972c5c` | 0 |
| the same | `c7d7c886` | 0 |
| the same | `285aa3c6` | 0 |
| `./gradlew :contract-tests:jvmTest --configuration-cache` | `285aa3c6` | 0 |

Skipped: the full check of `common.md` (the prompt says it is not needed), and everything that needs a phone. All probes and breaks were removed. I pushed this report once, at the end, not after each finding.

## Open questions

None that blocks. The two in point 5 are for the author; I changed nothing.
