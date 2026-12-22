Crew role: worker · Dispatched by: engineering-manager · Item: #346, pull request #519, bot comment

# Goal and why

A contract test checks that a panel that grows from an effect is never drawn in its old box. A review bot found that the test would miss a flash of one frame. Make the test look at every drawn frame, so that it fails if the panel is ever drawn with the new content at the old height.

# Size and reason

Small. One test file and its fixture.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Fetch `test/346/slot-component-growth` and make your branch `crew/519-drawn-frames` from its head `9ec60287`. Force pushes are blocked: arrange the commit locally and push once.

# Facts

The files are in `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/`: `ConfirmedShowContractTest.kt`, `ProducerScreen.kt` and `RecordingConnection.kt`. Read all three first. The commit `9ec60287` added the test with the growing panel.

The claim of the bot, which I checked by reading: `renderUntil` throws away each image until the new revision is acknowledged, the bounds are read three frames later, and `shownScreens()` leaves out the revisions with `shown=false`. So if the panel is drawn at the old height for one frame, and the app still refuses that revision, every assertion passes.

# What to do

1. Record what the panel draws: a `Modifier.drawBehind` in the panel of the fixture that appends the tick it shows and the height it is drawn with. Keep the list in the test, not in shared state between tests.
2. Hold the corrected document of the producer back until the test has rendered at least one frame while the revision with the old height is pending. `RecordingConnection` stands between the two sides. Add the hold there, or in the test, whichever is smaller. No sleeps and no fixed number of milliseconds.
3. Assert that no recorded draw shows the new tick at the old height. Assert too that the test did render a frame during the hold, so that the check is never empty.
4. Keep the checks of the final geometry on both sides.

Fold the change into `9ec60287`, so that the branch has one commit on top of `485b2bce`, with the subject `test(contract-tests): draw a slot component that grows from an effect`. The whole commit stays under 350 changed lines.

# The break

Show that the new assertion can fail. In `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasureCollector.kt` make `isConfirmed()` return `flushPendingOnStart`, so that every pending document is shown at once. The new assertion must fail with a draw of the new tick at the old height. Keep the output, then undo the break with the reverse edit. If another assertion fails first, run the new one alone and show that too.

# Commands

- `./gradlew :contract-tests:jvmTest --tests '*ConfirmedShow*'`
- `./gradlew :contract-tests:jvmTest :contract-tests:detekt` on the commit.
- `ConfirmedShowContractTest` in 20 separate JVMs, three at a time, with the count of failures.
- The full check of the common rules, once.

# Done

- The new assertion is green on the commit and red with the break.
- 0 failures in the 20 runs.
- The diff holds only files of `contract-tests`.

# What could go stale

`git grep -n "renderUntil\|shownScreens\|RecordingConnection" -- contract-tests`: other tests use these helpers. They must keep their behaviour.

# Out of scope

Production code, the other contract tests, and the documents. Another run changes `consumer` at the same time.

# When stuck

If the hold makes the producer or the app stop for good, push what works and describe the exchange of messages in the report. Do not loosen the assertion.

# Report

The list of the common rules, and the list of recorded draws of one green run and of the run with the break. Report branch: `crew/report-519-drawn-frames`.
