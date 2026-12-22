Crew role: worker · Dispatched by: engineering-manager · Item: #343, pull request #466, repair of a review bot's finding

# Goal and why

The app draws each scroll row near the viewport in a graphics layer from a pool. A review bot says that a lookahead pass, in which Compose only plans a target layout and draws nothing, also takes layers from that pool. An app that prepares an animation could then create up to 480 layers for a screen that is never placed for real, and the pool keeps them until the scroll leaves.

# Size

Small: a few lines in one function and one or two tests, under 120 changed lines.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `perf/343/row-layers`, commit `df70ed4c` (`git fetch origin perf/343/row-layers`). Your branch: `crew/466-lookahead-layers`. The commit you repair is `1d0fe730` "perf(consumer): draw scroll rows in layers from a pool", so your commit has the message `fixup! perf(consumer): draw scroll rows in layers from a pool` (`git commit --fixup=1d0fe730`). Do not fold it.

# Facts

- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/ScrollWindow.kt`, `placeNear`: with `layers` it runs `beginPass`, `keep`, `takeBackFromLeftRows` and `layerOf` in each placement pass. `NearBand` holds the `MeasureScope` as `measure`, and `MeasureScope.isLookingAhead` tells a lookahead pass. `PlacedNodes.kt:245` calls it.
- `ScreenSpaceModifier.kt:49` already leaves a lookahead pass alone in the same way.
- `SsrScreenViewportLookaheadTest` shows how a test puts the screen into a `LookaheadScope`. `RowLayerPoolTest` shows how a test counts the layers.
- The design is `specs/001-consumer-catalog-bridge/design/T151-pooled-row-layers.md`.

# What to do

1. Prove the claim first, red: the screen is inside a `LookaheadScope`, its parent places it in the lookahead pass only, and layers are created. If no layer is created, stop, change nothing, and show the test in the report.
2. In a lookahead pass, place each near child at its own x and y with no layer and do not touch the pool.
3. A second test: a screen that is placed in both passes. A row keeps its own layer from one frame to the next, and a lookahead pass between two real ones takes no layer from a row and gives none back. If today's code already passes it, keep the test and name the break that makes it fail.
4. One sentence in the design file, where it describes the placement pass: `A lookahead pass places the rows without layers and leaves the pool as it is.`

# Proof

The red output of test 1, and for each test the break that makes it fail.

# Commands

- `./gradlew :consumer:jvmTest --tests '*RowLayer*' --tests '*Lookahead*' --tests '*Scroll*'`
- `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest --configuration-cache --continue`, on your commit folded into `1d0fe730` in a throwaway worktree, and on your head
- The full check of the common rules, once

If Maven Central answers 429, wait two minutes and run the same command again.

# Done

The branch is pushed, a scroll with no lookahead runs the same code as before except for one check of `isLookingAhead`, and the report says so. A phone measures this code right now, so nothing else on the path of a normal placement may change.

# What could go stale

`docs/limitations.md` where it describes layers of scroll rows, and the KDoc of `placeNear`.

# Out of scope

The search for near rows, the size of the pool, `measurements.md`.

# When stuck

If the lookahead pass needs the layers for a reason you find in the code or in Compose, stop and report it.
