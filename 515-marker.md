Crew role: worker · Dispatched by: engineering-manager · Item: #346, pull request #515

# Goal and why

The contract test `ResizedAfterShowContractTest` holds the producer's scene thread until three messages have arrived, so that the scene takes them together. A bot found a gap: the test counted a message as handled when the session had only received it. The scene could go on before the third message was in the queue, and the test would then pass for the wrong reason.

The branch `crew/515-marker` holds a repair that was written but never compiled or run. Run it, prove it, and repair it if it does not work.

# Size

Small: one test file, no production code.

# Skills

`build-and-verify`.

# Facts and decisions

- Head of `crew/515-marker`: `67126bf9bb61dc0f617cd366b6e499c0428f8816`, one commit on `8cc24efba374f674a23462d8fe6ca5203e241a6f` (`main`).
- `ProducerSession.serve` reads the connection through a rendezvous channel. The session receives a message only after it handled the one before. So the test connection sends a stale `ScreenApplied` (revision 0) after each message, and counts the message only after the session took the stale one. `Measurements.applied` ignores a revision that no frame waits for.
- The scene thread is held inside a `LaunchedEffect` for at most 10 seconds. When the hold runs out, `check` throws in the effect, so the test must fail and not hang.
- The production change of the branch is the condition at the end of `applyOne` in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/ReportApplier.kt`. Do not change it.

# Files to change

Only `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ResizedAfterShowContractTest.kt`, and only when something does not work. Fold the change into the one commit (`git commit --amend --no-edit`), so the branch stays at one commit.

# Commands

1. `./gradlew :producer:test :contract-tests:jvmTest :producer:detekt :contract-tests:detekt --continue` on the head. Expected: 620 producer tests and 12 contract tests, 0 failures.
2. Red proof: put the old condition back in `ReportApplier.applyOne` with `git show origin/main:<path> > <path>`, run `./gradlew :contract-tests:jvmTest --tests '*ResizedAfterShow*'`. Expected: `assertTrue(actual = asksToMeasure)` fails. Undo with `git checkout -- <path>`.
3. 40 runs of `./gradlew :contract-tests:jvmTest --rerun --tests '*ResizedAfterShow*'` on the head, while another process keeps all four cores busy. None may fail.
4. Prove that the marker matters: add a delay of 200 ms at the start of `Measurements.receive`'s caller path (for example `Thread.sleep(200)` as the first line of `Measurements.receive`), and run the test with the old condition of step 2, once with the marker and once without it (take out `emit(value = staleAcknowledgement)`). With the marker the test must stay red. Without it, write down what happens. Undo all of it.
5. Prove the limit: set `LONGEST_HOLD_SECONDS` to 0 and run the test. It must fail with a clear message within a minute, not hang. Write down the message. Undo it.

# Done

A report with the exact result of the five steps. If you changed the file, the new head, and steps 1 to 3 again on it.

# What could go stale

Nothing outside the test file.

# Out of scope

Production code, other tests, the pull request itself, bot comments.

# When stuck

Stop, push what you have, and write the exact error in the report.

# Report

`cloud-report.md` on the branch `crew/report-515-marker`, as `common.md` says.
