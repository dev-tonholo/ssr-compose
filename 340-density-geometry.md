Crew role: worker · Dispatched by: engineering-manager · Item: #340 (one comment on pull request #495)

# Goal and why

Pull request #495 lets an open screen take a new size and a new pixel density while it keeps its state. A review bot found a fault: the sizes that the device reported are kept in pixels of the old density. After a change from density 1 to 2, a component that the device measured at 120 dp is laid out at 120 pixels, so the first document says 60 dp. The content of its slots is laid out in the old pixel space too. That document is pending, so the device corrects it, but the first estimate is wrong and costs a round trip more than needed. Give the first document after a density change the same sizes in dp as before.

# Size

Small to medium: one rule in the producer's live screen and its tests. It is on the path of every report, so be careful with what else uses these sizes.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you decide where the conversion belongs.

# Base

Branch `feat/340/scene-resize`, head `531569ad`, two commits on `main` at `51f0fcba`: `7a781535` (the scene host) and `531569ad` (the live screen). Your branch: `crew/340-density-geometry`, made from `531569ad`. Fold your work into `531569ad` with `git commit --fixup=531569ad` and `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 51f0fcba`. It ends with the same two commits and messages, and each one builds.

# Facts

Paths start at `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/`.

- `LiveScreen.kt`, `sendChanges`: the line `if (setup.density != scene.density) measuringContext.incrementAndGet()` marks every report as stale, right before `scene.applyIfNew(setup = setup)`. Nothing touches the sizes already kept.
- `hole/ComponentHole.kt`: `measurement` holds the size and the slot spaces in pixels. `hole/HoleMeasurePolicy.kt` lays the component out from it, held to the constraints of its place, and measures each slot's content in its slot space.
- The reader writes the slot spaces into the document from the same value. Find where with `git grep -n "\.measurement" -- producer/src/main`.
- `measuring/HoleMeasurements.kt`: `toHoleMeasurementOrNull` turns the reported dp into pixels with the density of that moment. It gives null when Compose cannot hold the size.
- `measuring/ComponentRecords.kt` and `ComponentRecord`: one record for each shown component, with its hole. `cacheConfirmedMeasurement` keeps sizes that were confirmed. The measuring context is part of the input that the cache compares. Check if a cached size from the old density can come back after the change, also when the density goes back to the first value.
- A change of only the font scale keeps the pixels of a dp, so it must not convert anything.
- A size in dp is a `Float`. Pixels are whole numbers, so a conversion from pixels to pixels can be off by one after several changes. If you can keep the reported dp and convert from it each time, that is better than scaling pixels.

# What to build

When the pixel density changes, every kept size and slot space is converted to the new density before the scene is laid out again. A size that Compose cannot hold at the new density is dropped, as if the component had not been measured. The document that follows is still pending, and every component still reports again.

Choose the place with the least new state. Say in the report which options you looked at and why you took this one.

# Tests first

In `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/LiveScreenResizeTest.kt`, near `given a measured component under its own limits, when the density changes, then it is measured anew`:

1. A component reported at 120 dp at density 1: after the change to density 2 the first document holds it at 120 dp, pending.
2. The same for its slot space, and for where the content of the slot is placed.
3. Density 1 to 2.625 and back to 1: the size in dp is the reported one, not one that was rounded twice.
4. A size that fits at density 1 and that Compose cannot hold at the new one: the component is laid out as if it was never measured, and nothing fails.
5. A change of only the font scale keeps the pixels as they are.
6. A component that was hidden in a branch of the screen and comes back after the density change does not bring a size of the old density. Leave this one out if the code cannot keep such a size, and say why.

Write each one, see it fail, then write the code. Then break the code once for each and see that test fail.

# Commands

- While you work: `./gradlew :producer:test --tests '*LiveScreenResizeTest' --tests '*LiveScreen*' --tests '*ReportApplier*' --tests '*ComponentRecord*'`
- On each of the two commits: `./gradlew :producer:test :producer:detekt :contract-tests:jvmTest`
- The full check of the common rules on the last commit.

# Done

- Two commits with the old messages, each green alone.
- All five or six tests, each with its red run and its break.
- `git diff --shortstat 51f0fcba..HEAD` is below 1,200 lines.

# What could go stale

`git grep -n "pixels of\|old density\|in pixels" -- producer/src/main specs/001-consumer-catalog-bridge docs`: every hit must be true after your change, or be listed in the report. If `contracts/messages.md` or `research.md` says something about the first document after a density change, make it right in the same commit.

# Out of scope

The message that carries a density change from the app, `consumer`, pull request #496 (`feat/340/viewport-route`), a new public API.

# When stuck

If a conversion needs the reported dp and no class keeps them without a large change, stop, take the conversion from pixels, and show the size of the error in test 3.

# Report

The list of the common rules, and one paragraph with the answer for the bot: what was wrong, what changed, and which test shows it.
