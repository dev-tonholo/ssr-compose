PASS

Review of `feat/382/find-changes`, head `0a8b0a9a802bb2e760f1a5bec17c80e757c329e5`, base `73fcb7ee8375d8736f62eff2c09f5846ecc26c83`. No critical, major or medium finding. I found no wrong patch.

## Findings

Minor: `PlainPatch.withPatch` accepts entries that the design refuses, so test 1 can hide a fault.
`producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/testing/PlainPatch.kt:17`.
It looks entries up from the base tree and ignores every entry it never asks for. That covers a `nodes` entry for an id that the base does not have, and a `lists` entry for a slot that went away or for an unknown parent. A `nodes` entry of another kind is also accepted when the new kind is `Text`.
Proof: I made `changesBetween` add a `lists` entry for each removed slot with nodes, and in a second run a `nodes` entry for id -5. All 11 tests passed both times.
The code on this head has no such fault (see the strict check below). `IndexedDocument.patched` from `core` will replace this file and should refuse these.
Fix, if the file stays until slice 5: fail when an entry of `nodes` or `lists` was not used, or when a `nodes` entry has another kind.

Minor: the 10,000 rows test does not fail for a search per child in a copy of the list.
`producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/DocumentDiffTest.kt`, `given 10,000 rows, ...`.
It counts reads of the input lists only.
Proof: in `middleMatches` I replaced the map with `val copy = new.toList()` and `copy.subList(..).indexOfFirst` for each old child, which is quadratic. All 11 tests passed.
The code on this head uses a map. Fix: none that is cheap with read counting. A counter for comparisons inside the pairing would be needed.

Nit: no test fails when the walk goes on after the limit.
`DocumentDiff.kt`, `DocumentWalk.writeSubtree`. With a visitor that always goes on, all 11 tests passed. The answer is still null, so only the cost changes.

## For the join with `core` (not a finding here)

A node can be inserted whose id was in a slot or a variant that the `nodes` entry takes away. No splice removes it, because `lists` has no entry for a removed list. Example: variants `[[5],[6],[box 7]]` become `[[5],[box 7]]`. The patch is `nodes=[switcher]` and, in variant 1, remove 6 and insert 7. `patched` must count the nodes of a dropped slot or variant as removed, or it refuses this patch for a repeated id.

Two swapped slots and nothing else give a patch with the component in `nodes`. The design says that nothing is sent then. Slice 5 has to keep that in the session.

## The points asked for

1. Design. Each sentence of "What counts as one change" and of "Slice 4" that belongs to this pure function is done. The one that is not the function's job is "As today, nothing is sent when only the order changed" (see above).
2. Trying to break it. I wrote throwaway tests with `PlainPatch.kt` and a strict check of my own: the refusals of the design, inserted ids new or removed by the patch, no id twice, the half limit, equal result and equal slot order. The named cases all passed: another parent, into its former child, out of a removed subtree, kind change with the children kept elsewhere or inside the new node, a slot that goes while another gets its nodes, two swapped slots with a moved child, a switcher that loses its middle variant (with `selected` after it too), a root with a new size, and -0.0 and 0.0 on nodes and on the root. 200,000 random pairs over 13 shared ids, with moves, kind changes and slot changes, all gave a patch and all passed. A tree 50,000 boxes deep did not overflow.
3. `PlainPatch.kt` is more lenient than the design. See the first finding.
4. Cost, median of 21 runs for 1,000, 10,000 and 100,000 rows. Reversed: 89, 903 and 19,792 us. Every second row leaves: 136, 1,459 and 26,375 us. Random order: 142, 1,764 and 43,577 us. From 1,000 to 10,000 this is about 10 to 12 times. No finding.
5. Limit. The walk stops at the first node over the limit, inside an inserted subtree and between the pairs of a long list. It does read the whole new tree first to count it, pairs a whole child list before it looks at the limit, and puts a long child list of an inserted node on its stack at once. All of that is linear or k log k. On 20,000 random pairs the answer was null exactly when the written nodes, counted apart, were more than half.
6. Tests. Each break of the table turned its named test red:

| Break | Red tests |
|---|---|
| 1, common end not kept | 1, 8 |
| 2, `semantics` not compared, for `Box` and for `Text` | 2 |
| 3, pair by position | 4 |
| 4, greedy pairing | 4 |
| 5, whole middle sent | 4, 5 |
| 6, moved nodes written | 3, 4, 6, 8 |
| 7, no limit | 7, 10,000 rows |
| 8, no `key` | 8 |
| 9, slots as a map | 1, 9 |
| 10, start matched by id alone | 1, 10 |

Break 3 turned test 4 red and not test 3, the one the table names for it. My version of the break pairs only the middle by position, and the common end still pairs the rows of test 3. Not a finding: the worker reports test 3 red with their version.
For break 1, when the code only stops skipping the common end, all tests pass. The result is still right, so this is not a finding.
Matching by id alone in the middle or at the end turns tests 1 and 10 red. Ignoring the slot sizes turns test 1 red.
I found no expected value taken from `changesBetween`.

## The checks of the brief

1. Item brief: done. Four new files, 795 lines, nothing outside the scope.
2. Callers: nothing calls `changesBetween` yet.
3. Probes: above. All were removed.
4. New tests: above.
5. Commits: there is one. Its tests and `:producer:detekt` pass.
6. Rules: the commit message is one line with no trailer. No finding on names, comments, `!!` or imports.
7. Documents: nothing is made wrong. `tasks.md` is unchanged and T143 stays open.

## Commands

All Gradle runs used `export LANG=C.UTF-8 LC_ALL=C.UTF-8` and `-I` with a mirror init script outside the repository.

| Command | Exit |
|---|---|
| `./gradlew :producer:test --tests '*DocumentDiffTest' :producer:detekt --continue`, no init script and two wrong scripts | 1, dependency resolution or script error |
| The same with the working script | 0 |
| Probe `./gradlew :producer:test --tests '*ZzProbeTest'` | 1, my generator built an invalid switcher; the other three probes passed |
| Probe `./gradlew :producer:test --tests '*ZzProbeTest.fuzz'`, generator fixed | 0 |
| Probe `./gradlew :producer:test --tests '*ZzBoundTest'` | 0 |
| `./gradlew :producer:test --tests '*DocumentDiffTest'` for each break | 1 where a test is named red above, 0 where all passed |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Skipped

The full check, because the brief says not to run it again. Its two known failures are `LayoutlibRuntimeUnpackTest` and `PublicSignatureMarkerTest`. Anything that needs a device.
