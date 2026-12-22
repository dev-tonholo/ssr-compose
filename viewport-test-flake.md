Crew role: worker · Dispatched by: engineering-manager · Item: flaky viewport tests of `consumer`

# Goal and why

Some desktop tests of `consumer` fail now and then. A red CI run then costs a rerun, and once a test hung until somebody ended it. Find the cause, prove it, and repair it.

# Size

Medium: the cause is not known. The repair is probably small and in test code.

# Skills

`build-and-verify`.

# Facts

Four sightings in cloud runs, each time under load:

1. `SsrScreenViewportIntrinsicParentsTest`, "given an intrinsic query but no room for the screen, when shown, then it does not connect", and in the same run `SsrScreenViewportLoadingMeasureTest`, "given a measure request, when layouts draw first not loading and then loading, then only loading answers". No messages kept.
2. `SsrScreenViewportIntrinsicParentsTest`, the same test, `IllegalStateException` from `TestMainDispatcher`. The next test of that class then hung until its worker was ended.
3. `SsrScreenViewportTest`, "given a later error with the same reason, when retried, then it opens again", `IllegalStateException` at `TestMainDispatcher.kt:72`. This run was on code whose `consumer` module equals `main`, so `main` has the problem.
4. In 25 and 30 plain reruns on `main` and on a branch it did not happen. Load matters.

- `TestMainDispatcher` belongs to `kotlinx-coroutines-test`. It throws when `Dispatchers.Main` is used by one thread while another one changes it with `setMain` or `resetMain`.
- `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/ViewportScreenUnderTest.kt:262-271` calls `Dispatchers.setMain` and `Dispatchers.resetMain`. Other helpers there and in `testing/DesktopSsrScreen.kt` run a scene on `Dispatchers.Main` or `Dispatchers.Main.immediate`, which is the Swing thread on the desktop.
- These are starting points, not the answer. Prove the cause before you repair it.

# Start

`main` at `8cc24efba374f674a23462d8fe6ca5203e241a6f`. Work branch: `crew/viewport-test-flake`.

# Method

1. Reproduce it first. Keep all four cores busy, run the viewport classes together in a loop, and add a delay between `setMain` and `resetMain`, or around the use of `Dispatchers.Main`, to widen the gap. Keep the full stack trace of both threads.
2. Name the code that touches `Dispatchers.Main` while the other thread changes it. It may be a coroutine that a closed scene left behind, or a global snapshot notification of Compose.
3. Repair the cause. A retry, a longer timeout, `@Ignore` or a catch is not a repair. A test may not depend on the order in which classes run.
4. Say what made the next test hang, and make sure that it can only fail, not hang.

# Files to change

Test code of `consumer`. If the cause is in production code, write the failing test, stop there, and explain it in the report.

# Commands

- `./gradlew :consumer:jvmTest --rerun --tests '*SsrScreenViewport*'` in a loop with load, before and after the repair.
- `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt --continue` on each commit.
- The full check from `common.md`, once.

# Done

- The stack traces that show the cause.
- With your delay in place: it fails on `main` and passes with the repair, at least 10 times each.
- Without the delay and with all cores busy: 60 runs of the viewport classes and 15 runs of the whole `:consumer:jvmTest`, no failure.
- One commit, or a few small ones, titled `test(consumer): ...`, on `crew/viewport-test-flake`. A force push is blocked on this machine, so fold before you push.

# What could go stale

Other users of the helper you change: `grep -rn "setMain\|Dispatchers.Main" consumer/src contract-tests/src`.

# Out of scope

New viewport behaviour, the pending screen, the producer, pull requests and issues.

# When stuck

If you cannot reproduce it in about two hours, push the tools you used to the report branch, and write what you ruled out.

# Report

`cloud-report.md` on `crew/report-viewport-test-flake`, as `common.md` says.
