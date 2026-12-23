Crew role: worker · Dispatched by: engineering-manager · Item: #546 (repair after the review of the first screen fix)

# Goal and why

The review of `16b86dee` found the production change right. Its tests are the problem: hand-built pending documents leave `PendingDocument.changedIds` empty, so they run a rule the app no longer has. Two tests that guard the cost of an update now guard nothing. Repair that and one sentence.

Read the review first: `git show origin/crew/report-546-first-screen-review:cloud-report.md`, findings 1 and 2. The item brief is `546-first-screen.md`, for the background.

# Size

Small: test support, three tests, two default values and one sentence.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `crew/546-first-screen`, commit `16b86dee`. Work on that branch, on top of it.

# The change

1. `PendingDocument.changedIds` has no default value. Both constructors of `ComponentOwners` have no default value for `changedIds`.
2. `pendingFrame` in `consumer/src/sharedTest/kotlin/dev/tonholo/ssrcompose/consumer/testing/AppliedFrames.kt` takes the document on screen, `shown: AppliedDocument? = null`, and passes `applied.componentIdsDifferingFrom(shown = shown)`. No shown document means that every component differs, which is what the app does.
3. Every caller of `pendingFrame` that has a shown document passes it. `FakeScreen.hold` passes the one it shows at that moment. Tests that build a `PendingDocument` or a `ComponentOwners` by hand pass the ids that `componentIdsDifferingFrom` gives for their documents, and not an empty set, unless the test is about the asked ids alone. In that case the argument says so by itself: `changedIds = emptySet()`.
4. The reconciler keeps an unchanged node as the same object only when it gets the held document. `pendingFrame` reconciles with `held = null` today, so every component would differ from the shown one by identity. Give it the shown document as `held`, so that unchanged components stay the same object as in the app.
5. `PendingCompositionTest`:
   - "given two hundred rows, when one asks after a change, then only that row composes": give the two hundred rows a shown document, so that one row really differs. The expected value stays 1.
   - "given unchanged boxes, when device density changes, then no off-screen rows compose": first see whether it is still red after step 4. If it is, say in the report why the rows count as changed there, and state what the app does now in the name and the expected value.
   - "given all asked rows are shown, when pending arrives, then no off-screen rows compose": the second row is new and composes. State the new rule in the name and the expected value.
6. `specs/001-consumer-catalog-bridge/design/R20-working-by-change.md`, near line 82: "No walk of either document" is now only true for the asked ids. Limit the sentence to them. The comparison goes over the draw order in the decoding context, and the main thread goes over the slot content of each off-screen owner.

Change no other production code. If any other test goes red, do not change its expected value. Say which one, with its output, and whether the app or the test is wrong as you see it.

# Proof

Each of the three tests fails with a break. For the first one: make `componentIdsDifferingFrom` return every id of `drawOrder`. Name the break of the other two yourself. Undo them all.

# Commits

One: `test(consumer): build pending documents with the components that changed`. The engineering manager folds it into the commit before it.

# Commands

- `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest` while you build.
- `./gradlew :consumer:compileAndroidDeviceTest`, because device tests use `pendingFrame` too.
- `./gradlew :consumer:check :core:check :contract-tests:check` on the commit.
- `python3 .ai/scripts/check-links.py`.

# Done

- No default for `changedIds` is left, and no test passes an empty set where the app would pass ids.
- The three tests state the rule of the app and each one fails with its break.

# Out of scope

Anything else in the review, `isConfirmed`, the producer, the contract, any public signature, any measurement of time, `tasks.md`.

# Report

As in `common.md`. Also a table: each changed test, what it says now, and the break that makes it fail.
