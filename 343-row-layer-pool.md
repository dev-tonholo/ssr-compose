Crew role: worker · Dispatched by: engineering-manager · Item: #343 (T151: scroll rows draw in a pool of layers)

# Goal and why

When one row of a long list changes, the app draws every row near the viewport again. A layer for each row saved 4.8 ms per update on the slow reference phone, and SC-017 needs that time. But Compose keeps the layer of every row that ever was on screen, so memory grew by up to 9.5 MB and the change could not land. Give the rows layers from a pool, so a row that enters takes the layer of a row that left.

# Size

Complex: small in lines, but it sits in the hottest path of the app and rests on how Compose treats layers inside.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code.

# Base

Branch `perf/343/short-loop`, commit `3a6fc9f2` (T152, not merged yet). Your branch: `crew/343-row-layer-pool`, made from that commit. Do not start from `perf/343/row-layers`: that is the version that failed.

# The design

In the branch `crew/cloud-briefs`: `343/design.md`. Read all of it before you write code. The owner approved it, with the four points under "Decided on 2026-12-21". Build "Slice 1: the pool", exactly as "Interfaces", "Data flow", "Constraints and numbers" and "Invariants" say. The validation checklist in section 9 is what an architect will check your work against, points 1 to 12.

Ready to use, in the same folder:

- `343/RowLayersTest.kt.txt`: tests 1 to 3 of the slice. The file goes to `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/RowLayersTest.kt`. It was written for the version that failed. What it checks stays as it is.
- `343/ScrolledRowsScene.diff`: the two helpers `pixels()` and `drawNextFrame()` for `ScrolledRowsScene.kt` in the same folder. Take only these.

# Facts

- Tests 1 to 10 are in the table of slice 1, each with the break that must make it fail. Test 1 is red before the code. The others can be green before it, so the break is their proof. Run every break, also for tests 1 to 3, and keep the red output.
- Test 7 decides whether the design holds: a scrolled list that a problem hides and that shows again. If it is red with the design as written, stop, change nothing more and report it. That is a question for the architect.
- `drawBlockParentLayer`, `MeasurePassDelegate` and the line numbers in the design come from the sources of Compose UI 1.13.0. Check that the build uses that version. If not, read the same places again before you trust them.
- The placement pass may allocate one `NearBand` and nothing else, whatever the number of rows. Look at the compiled code or at an allocation count for a pass over 1,000 rows, and say in the report how you know.
- A list can have 10,000 rows. Nothing in the pass may be slower than one walk over the near rows, twice.

# Commits

1. The tests that pass before the change, with the scene helpers: `test(consumer): keep row overflow and place after a move`
2. The pool with its tests: `perf(consumer): draw scroll rows in layers from a pool`
3. The documents: `docs(spec): design pooled layers for scroll rows`

Each one builds, passes detekt and its tests alone. The third one lands "Text to land" from the design, word for word, without the quote marks at the start of the lines. Keep the box of T151 in `tasks.md` empty: a phone run must pass first.

# Commands

- `./gradlew :consumer:jvmTest` while you build, and three times in a row on the last code commit
- `./gradlew :consumer:check :contract-tests:check`
- The full check of the common rules, once, on the last commit

# What could go stale

`docs/limitations.md` and `specs/001-consumer-catalog-bridge/contracts/consumer-api.md` stay as they are on your base. Search `childModifier`, `graphicsLayer` and `drawBlockParentLayer` in `specs/`, `docs/` and `consumer/` at the end: only the new text and the new code may mention them.

# Out of scope

Slice 2 (tests on a phone), the measurements on the phone, a scroll inside a scroll, a scroll in a slot, any public API, a report to the Compose project.

# When stuck

If a break does not make its test fail, the test is wrong or the break is: find out which one, and do not go on with a test that cannot fail. If a rule of the design cannot be kept, stop and report the rule and what you saw.
