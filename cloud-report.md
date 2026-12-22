# Run report: 466 lookahead layers

The review bot's claim is true and is fixed. A screen that only a lookahead pass placed created 10 layers. It now creates none.

## Commits

Work branch `crew/466-lookahead-layers`, on top of `df70ed4c`:

- `580f543` `fixup! perf(consumer): draw scroll rows in layers from a pool`: the check, the KDoc and two tests.
- `986e945` `fixup! docs(spec): design pooled layers for scroll rows`: the design sentence.

The last code commit is `580f543`. The branch tip is `986e945`. Nothing is folded on the branch.

## What changed

- `placeNear` takes the path with no layers when `layers == null || band.measure.isLookingAhead`. A lookahead pass places each near child at its own x and y and does not touch the pool.
- A scroll with row layers and no lookahead runs the same code as before, except for one check of `isLookingAhead` in each placement pass. A scroll with no layers does not reach the check.
- One sentence in the KDoc of `placeNear` and one in `T151-pooled-row-layers.md`.
- `docs/limitations.md` is unchanged. Its text on the 480 layers is still true.

## Red output

Test 1, `given a screen placed only by a lookahead pass, when shown, then no layer is made`, before the fix:

```
java.lang.AssertionError:
assertEquals(expected = 0, actual = counts.created)
 expected:<0> but was:<10>
```

## Breaks

Each break was undone after its run.

Test 1: removed `|| band.measure.isLookingAhead`. It failed with `expected:<0> but was:<10>`.

Test 2, `given a screen in a lookahead scope, when a row is inserted above, then rows keep their layers`: it passes on the old code, so it is kept as a guard. The break made the lookahead pass call `beginPass()` and `takeBackFromLeftRows()`, which gives every layer back. It failed with `expected:<[row-20]> but was:<[row-20, row-0, row-1, ... row-18]>`.

Test 2 observes drawing: a row is drawn again only if its layer changed. It covers a screen placed in both passes.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :consumer:jvmTest --tests '*RowLayerPoolTest'`, with test 1 and no fix | 1 |
| `./gradlew :consumer:jvmTest --tests '*RowLayer*' --tests '*Lookahead*' --tests '*Scroll*'` | 0 |
| `./gradlew :consumer:jvmTest --tests '*RowLayerPoolTest'`, with each break | 1 |
| `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest --configuration-cache --continue`, on the folded `perf(consumer)` commit | 0 |
| the same, on `986e945` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache`, on `986e945` | 1 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The one failure of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which is expected when the run is root.

Maven Central answered 429 to the first Gradle runs. They passed that point after waiting and running again.

The folded commit was built in a throwaway worktree, with `git rebase -i --autosquash` and no conflict. The folded tree was the same as the branch tip.

## Skipped

Everything that needs a device or an emulator. The change was not looked at on a running app.

## Open questions

The brief asked for one fixup of `1d0fe730`. The design file does not exist at that commit, because `a117da6` creates it, so one commit failed to fold with a modify/delete conflict. Choice taken: two fixups, one for each target. To do that, this run replaced its own first push (`dd69857`) with a force push of the work branch.
