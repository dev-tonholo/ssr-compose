# Run report: 466-522-bot-points

Both points are repaired on `crew/466-522-bot-points`, base `2a328b3a`, last code commit `807b033`. The full check is not complete: `:contract-tests:testAndroidHostTest` did not run, because Maven Central refused one jar it needs.

## Commits

| Commit | Fixup of | What |
|---|---|---|
| `16e379e` | `a479d2c0` | the two tests build `components` and `reports` once; the moved row test has no own `ScrollIndexes` |
| `a8f9dce` | `8425fa17` | the same for the one test that `8425fa17` adds to `RowLayersTest` |
| `53fd0bd` | `8425fa17` | three baseline tests in `RowLayerPoolTest` |
| `cdcb602` | `8425fa17` | the repair in `placeNear`, its KDoc, and the final form of test 3 |
| `807b033` | `c36f23da` | one sentence in the design file |

`53fd0bd` alone has a red test. It was committed before the repair existed. It passes once the fixups are folded.

## Folding conflicts

The brief asked for a repair of `a479d2c0` that folds without a conflict. That is not possible: `8425fa17` changes the same lines the repair has to change (`components = counting(...)`, next to `reports = ...`). `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 9aaa610a` stops twice, both times in `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/RowLayersTest.kt`. No other file conflicts.

1. At `16e379e`: take the `a479d2c0` version of the file and, in both tests, add `val components = counting(draws = mutableListOf())` and `val reports = ScreenReports()` to Arrange, pass `components` and `reports` to `ScreenContent`, and remove `val indexes = ScrollIndexes()` and the `indexes.update(...)` line. `counting(...)` takes its list by position there or by name, either works.
2. At `8425fa17`: take the file from `16e379e` (`git show 16e379e:<path>`).

Folded this way, the rebase finishes and `git diff 807b033 <folded head>` is empty. I used `counting(draws = mutableListOf())` in step 1.

The folded commits, local to this run and not pushed: `4e7279a`, `b7ab491`, `e168e5c`, `5fd63e6`, `17c6ff0`.

## Changed lines

- #522, `9aaa610a..b7ab491`: 8 files, 467 insertions, 99 deletions.
- #466, `b7ab491..17c6ff0`: 12 files, 958 insertions, 33 deletions.
- This run, `2a328b3a..807b033`: 4 files, 134 insertions, 13 deletions.

`git range-diff 9aaa610a..2a328b3a 9aaa610a..17c6ff0` (exit 0) shows `14058aa5` and `2a328b3a` unchanged, and in the other three only the changes above.

## Point 1

`./gradlew :consumer:jvmTest --tests '*RowLayersTest' --no-configuration-cache` on `a479d2c0` with the repair: exit 0, 2 tests, 0 failures.

Two breaks on the moved row test, each undone afterwards:

- `PlacedLayout.update` no longer writes a change of places. Exit 1, `RowLayersTest.kt:123`, `expected:<50> but was:<40>` for `text-2`. This fails on the position before it reaches the pixels.
- A stale drawing: inside the scroll, record the content into a graphics layer once and draw that layer from then on. Exit 1, `RowLayersTest.kt:128`, `left behind`. The positions are right here and only the pixel assertion sees it.

No separate break was run for the overflow test, whose assertions did not change. The test of `8425fa17` in this file turned red under the break of point 2, test 2 (`expected:<[]> but was:<[row-1, ..., row-19]>`).

## Point 2

The build uses Compose UI 1.13.0, not 1.13.0-alpha03. In its `ui` sources, `layout/Placeable.kt` returns null coordinates exactly when `isPlacingForAlignment` is true, and then calls `onCoordinatesUsed()`. This matches the brief.

Plain placement is not free in the alignment pass, so rows keep their layers there.

- With the host of the brief (it asks from the first frame), inserting a row ran no alignment pass at all. The query was answered from lines Compose already had. A temporary print showed one alignment pass, at first show, with no row holding a layer. So test 3 written that way passed with plain placement and could not fail.
- When the host starts to ask in the same frame in which a row is inserted, the alignment pass runs with 20 rows that hold layers. With plain placement all of them were drawn again. Test 3 uses this case.

Red output:

- test 1 before the repair: `assertEquals(expected = 0, actual = counts.created)`, actual 10, `RowLayerPoolTest.kt:310`.
- test 3 with plain placement for all rows in the alignment pass: `expected:<[row-20]> but was:<[row-20, row-0, row-1, ..., row-18]>`, `RowLayerPoolTest.kt:372`.
- test 2 passes before the repair, as a guard should. Break `val drawn = false`: `no layer was made without the query`, `RowLayerPoolTest.kt:339`. Eight other layer tests failed with it.

Break of test 1 on the final code, `val drawn = true`: only test 1 failed, `RowLayerPoolTest.kt:310`.

With the repair, `./gradlew :consumer:jvmTest --tests '*RowLayer*'`: exit 0, 15 tests, 0 failures.

## Checks

| Command | On | Result |
|---|---|---|
| `./gradlew :consumer:check :contract-tests:jvmTest --configuration-cache --continue` | `4e7279a` | exit 0 |
| same | `b7ab491` | exit 0 |
| same | `e168e5c` | exit 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | `807b033` | exit 1, two tasks failed, below |
| `python3 .ai/scripts/check-links.py` | `cdcb602` plus the design sentence | exit 0 |
| `python3 .ai/scripts/sync-agents.py --check` | `807b033` | exit 0 |

The two failures of the full check:

- `:producer-text-layoutlib:test`: 61 tests, 1 failed, `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". This is the known failure when running as root.
- `:contract-tests:testAndroidHostTest`: not run. `guava-33.3.1-android.jar` answered HTTP 429 for more than two hours. Someone should run this task before the fixups are merged.

All other tasks of the build succeeded, detekt included.

## The machine

- Maven Central answered HTTP 429 for most of the run. Gradle was retried until the dependencies arrived, which took hours. Two background loops were stopped at the two hour limit.
- I tried to add a mirror of Maven Central through a local Gradle init script. Auto mode blocked it, and no mirror was used.
- A command of mine with an unset variable left an empty file `x` at the root of the file system, outside the repository. A safety check refused its removal, so it is still there.
- Skipped: everything that needs a phone or an emulator.

## Noticed, not changed

- The case in which plain placement would cost, a host that starts to ask for a baseline while the scroll is already shown, is narrower than the brief suggests. A host that asks from the start did not run the alignment pass again in the one change measured here.

## Open questions

- The fold conflicts, although the brief wanted none. I chose clean test code and recorded the resolution above, instead of keeping the old lines through a trick in the test.
