# Run report: 515 marker

## Result

The repaired test did not hold up as delivered. It hung in 1 of 40 loaded runs. It is fixed in the test file only, and all five steps pass on the new head. No production code changed.

The branch has three commits, not one. Auto mode blocked the force push of the amended commit, so the changes are two `fixup!` commits on top. Squash them before merging (`git rebase -i --autosquash origin/main`), then force push.

Last code commit of `crew/515-marker`: `6e149181deb45b4f32da40f0257c032b5d4a8fae`.

- `67126bf9bb61dc0f617cd366b6e499c0428f8816` fix(producer): keep a document confirmed when a newer size follows (as received)
- `82203b31cc3e209c2b9c436ced4a74eee4614c2d` fixup: race on the tick write, and the count of handled messages
- `6e149181deb45b4f32da40f0257c032b5d4a8fae` fixup: clear failure when the hold runs out

This report branch holds copies of the two fixups, because it was first pushed from `67126bf`.

## What was wrong

1. Hang. `SnapshotNotifier` delivers a global state write from `Dispatchers.Default`. Under load the released scene thread could render before it saw `ticks++`. It then sent the new footer height as a shown frame (revision 5). The test waits for a pending frame and never acknowledges 5, so `runTest` timed out with `UncompletedCoroutinesError`. Fix: `Snapshot.withMutableSnapshot { ticks++ }`, which delivers the write on the test thread before the scene is released.
2. The count could be one short. `handledBefore` was read while the session could still be counting the last earlier message. With a temporary 200 ms sleep before the count update, it read 6 when 7 messages had been sent, and the hold ended at 9, after two of the three new messages. Fix: record the revision of each handled message and wait for three that name `confirmed.revision`. No message names it before the hold.
3. Unclear failure. When the hold ran out, `check` threw inside the effect. The producer did not pass that to the test, which failed only after 1 minute with the generic `runTest` timeout. Fix: the effect records whether it was released in time, and `whileHeld` asserts it.

## The five steps

On the head as received (`67126bf`):

- Step 1: exit 0. 620 producer tests and 12 contract tests, 0 failures.
- Step 2: exit 1, `assertTrue(actual = asksToMeasure)` was false, as expected.
- Step 3: 39 of 40 passed. Run 3 exited 1 with `UncompletedCoroutinesError at TestBuilders.kt:353`.
- Steps 4 and 5 were run after the first fix (below).

On the final head (`6e14918`):

- Step 1: the same command ran on `82203b3` with `--rerun-tasks` and again on the content of `6e14918`, exit 0 both times, 620 and 12 tests, 0 failures.
- Step 2: exit 1, `assertTrue(actual = asksToMeasure)` was false.
- Step 3: 40 of 40 passed, with four busy loops running (load average about 4 to 7).
- Step 4, `Thread.sleep(200)` first in `Measurements.receive`, old condition. With the marker: exit 1, `assertTrue(actual = asksToMeasure)` was false (3 of 3 runs on `82203b3`, 1 run on the final head). Without the marker: exit 1, but on an earlier line, `assertEquals(expected = SMALLER_HEIGHT_DP, actual = next.component(name = FOOTER).height)`, expected 20.0 but was 40.0. So without the marker the scene goes on before the third message and the test never reaches the behaviour it guards. On `82203b3`, without the marker and with the new condition, the same assertion failed.
- Step 5, `LONGEST_HOLD_SECONDS = 0`: on `82203b3` it failed after about 1 minute with `UncompletedCoroutinesError: After waiting for 1m, the test body did not run to completion`. On the content of `6e14918` it failed in 5 seconds (Gradle included) with `AssertionError: The scene was held for too long.`

## Break proof for the race fix

Temporary additions to the test: an apply observer that sleeps 200 ms on `DefaultDispatcher` threads, and `Thread.sleep(50)` after the tick write.

- With `withMutableSnapshot`: 5 of 5 passed.
- With plain `ticks++`: 5 of 5 hung with `UncompletedCoroutinesError`.

Without the 50 ms pause the injection is not reliable: the plain write passed once. All temporary changes were undone.

## Commands

- `./gradlew :producer:test :contract-tests:jvmTest :producer:detekt :contract-tests:detekt --continue` : exit 0. One run during the fix exited 1 on detekt `MaxLineLength` in the new doc comment, fixed before the commit.
- `./gradlew :contract-tests:jvmTest --rerun --tests '*ResizedAfterShow*'` : steps 2 to 5, results above.
- `./gradlew build -x functionalTest --continue --configuration-cache` on `6e14918` : exit 1. The only failure is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which is expected when running as root.
- `python3 .ai/scripts/check-links.py` : exit 0, 286 links, 0 broken.
- `python3 .ai/scripts/sync-agents.py --check` : exit 0.
- `git push --force-with-lease=...` of the amended commit: blocked by auto mode, not run.

## Skipped

Device and emulator checks: the machine has none. The change is in a JVM test.

## Noticed and not changed

- `67126bf` alone has the flaky test, so it should not land without the fixups.
- A screen whose effect throws did not fail `producer.serve` in this test, so a test sees only a timeout. This may be intended. I did not check the producer events.

## Open questions

- The brief asks for one commit, but the force push was blocked. Choice taken: two `fixup!` commits and a normal push.
- The brief says a `check` that throws in the effect makes the test fail. It failed only by the `runTest` timeout. Choice taken: assert in the test.
