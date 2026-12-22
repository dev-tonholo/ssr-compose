CHANGES REQUESTED

Review of `test/35/drawn-screen`, head `b6e7072`, base `32636dd5`. One medium finding, in the fix of the flaky test. The 18 new tests pass, and every break named in the item brief is caught.

## Findings

### 1. Medium: a controlled test that times out now leaves `Dispatchers.Main` set, and the next test hangs

`consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/ViewportScreenUnderTest.kt:277-280`

The `finally` block calls `sceneJob?.join()` and then `Dispatchers.resetMain()`. When `runTest` hits its 1 minute limit it cancels the test. `join()` then throws `CancellationException`, so `resetMain()` never runs. The main dispatcher stays on a test dispatcher that nothing drives. The next `runScene` or `runSsrScreen` hangs, with no time limit. On CI this ends at the 45 minute job limit and hides which test failed. The base does not do this.

Two ways to get there, each shown with a throwaway test:

| Case | Head `b6e7072` | Base helper |
|---|---|---|
| the test block never returns (`awaitCancellation()`) | fails after 60 s, Main still set | fails after 60 s, Main reset |
| an effect in `withContext(NonCancellable)` awaits something that never completes | fails after 60 s, Main still set | passes in 0.6 s, Main reset |
| a timed out test, then `runScene(content = {}) {}` | `runScene` never returns (stopped by `timeout 180`, exit 124) | not run |

Fix:

```kotlin
} finally {
    try {
        sceneJob?.join()
    } finally {
        Dispatchers.resetMain()
    }
}
```

I tried it. Both timeout cases reset Main, and `runScene` returns after a timed out test. The second case still fails after 60 s, which is reasonable: the effect did not end.

So the answer to "can the join wait forever" is: not past the `runTest` limit for a suspended effect, but the way it gives up is the fault above. An effect that loops over `delay` in `NonCancellable` hangs past 170 s, on the base too, so this branch did not cause that. A block that throws, content that throws and an effect that throws all reported their own error at once and reset Main.

### 2. Minor: the border test does not check where the border ends

`consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/DrawnBoxDecorationTest.kt:45-57`

The name says "up to the border width". The test reads only pixels inside the border. With `width = (border.width * 2).dp` in `Decorated.kt`, all 33 `Drawn*Test` and `DesktopSsrScreenProblemTest` tests passed. Fix: also assert that the pixel at `BOX_START + BORDER_WIDTH` has the background color.

### 3. Minor: `runSsrScreen` can return while the scene still has coroutines

`consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/testing/DesktopSsrScreen.kt:31`

The scene's recomposer makes its own `Job()` with no parent, so `runBlocking` does not wait for it. Shown in a real test: with 4 busy loops, `runSsrScreen` returned with the job still active in 2 of 35 calls. In a later run of 8 loaded suites, `DesktopSsrScreenTest`, "a second one arrives", did it once, and the job ended 0.6 ms later. With no load, 5 runs showed none. `runScene` showed none in real tests (0 of 65 calls in each batch), but a probe effect with a 500 ms `NonCancellable` delay was still running when `runScene` returned. So the worker's "no late coroutine" does not hold under load. I did not see it cause a failure. Fix: join the same job in both helpers, inside the `runBlocking`, after the scene is closed.

### 4. Nit: the KDoc says more than the code does

`ViewportScreenUnderTest.kt:258` says it returns after every coroutine of the scene has ended. Compose's `GlobalSnapshotManager` registration makes its own scope with its own `Job()` (read in the bytecode of `ui-desktop` 1.13.0), outside the joined job. It runs on the scene's dispatcher, not on Main, and `close` cancels it, so I expect no harm.

## The points to look at first

### 1. Line height

The worker is right. At density 1, baseline to baseline in px for four lines. The consumer and a plain `TextMeasurer` with the Roboto Regular file gave the same numbers in every row.

| Size / line height | Drawn and plain | Plain with `LineHeightStyle(Center, Trim.None)` |
|---|---|---|
| 14 / 20 | 21, 21, 20.85 | 20, 20, 20 |
| 14 / 60 | 62, 62, 61.40 | 60, 60, 60 |
| 14 / 150 | 154, 154, 153.63 | 150, 150, 150 |
| 20 / 60 | 61, 61, 60.85 | 60, 60, 60 |
| 20 / 150 | 153, 153, 152.96 | 150, 150, 150 |
| 100 / 60 | 60, 60, 60.11 | 60, 60, 60.5 |
| 100 / 150 | 150, 150, 149.89 | 150, 150, 150 |

The consumer sets no line height style, no trim and no platform style (both are null in the drawn layout input), so it adds nothing to the number. But a line height style does change it: `Center` with `Trim.None` gives what the document asks. `Proportional` with `Trim.Both` gives the same as none. That is main code, out of this item's scope. It is worth an issue. Android was not checked.

### 2. The join

See finding 1. The job is the right one for composition: a `LaunchedEffect` and a `rememberCoroutineScope` had the same root, depth 3. The one exception is finding 4. The fix is needed: with the base order, the scene job was still active at `resetMain` in 28 of 28 controlled scenes in one run.

### 3. `runScene` and `runSsrScreen`

See finding 3.

### 4. Pixel tests

I drew the same cases with 24 rasterizer settings (smoothing none, anti alias, subpixel; hinting none, slight, normal, full; subpixel positioning on and off) and with the default.

| Value | Measured | Limit in the test |
|---|---|---|
| ink color | 51, 102, 204 exactly | 2 steps of 255 |
| capital height | 71 or 72 px | 70 to 73 |
| center of centered text | 200.0 | 200 plus or minus 3 |
| right edge of end aligned text | 399 | 400 plus or minus 3 |
| italic lean | 12 px | at least 8 |
| regular and bold stem | 9 and 15 px | bold at least 11.7 |

The box tests read pixels well inside, on solid border, or about 40 px from a corner's center with radius 30. I see no risk on Linux. This was all on Linux's rasterizer, so it is not a proof for a Mac. The default font test compares two widths from the same rasterizer, one as `ceil(lineWidth)` and one as `size.width`. They agree here.

### 5. Tests that repeat a base test

No new test repeats a test that the checks run. These pairs overlap:

| New test | Base test | Difference |
|---|---|---|
| `DrawnBoxDecorationTest` background and border | `DocumentDecorationTest`, "the border edges the filled box" | device only |
| `DrawnSemanticsTest` description, heading, role | `DocumentSemanticsTest`, its first three tests | device only |
| `DrawnTextFaceTest` no family | `DocumentTextTest`, "bundled roboto at its weight" | device only |
| `DrawnTextFaceTest` no family | `DesktopBundledFontsTest`, "matches its Roboto file" | that one draws no document |
| unmeasurable document | `SsrScreenSizeTest`, "the answer is unreadable" | device only |
| unmeasurable document | `MeasurableDocumentTest` | unit test, no screen |
| retry button | `ConsumerSessionTest`, "the same connection asks again" | no button |
| retry button | `SsrScreenTest`, retry after a refusal | device only, other path |

### 6. Names

They say what is checked, apart from finding 2.

## The checks of the brief

1. Every line of the item brief is done or explained. Only `consumer/src/jvmTest` changed.
2. Callers of the changed helpers: `runControlledScene` gives finding 1. `runSsrScreen` got a `density` parameter with the old default, so old callers do not change.
3. Each finding above has its proof, apart from finding 4, which comes from reading bytecode.
4. I ran the breaks again, one at a time: color, size, `maxLines`, overflow to clip and to ellipsis, alignment, line height, italic, weight, family, background, border, corners, rectangular border on rounded corners, description, heading, role, retry, unmeasurable. Each failed the test named for it. Only the doubled border width survived. `size` and `family` also fail other tests that depend on them.
5. `./gradlew :consumer:jvmTest :consumer:detekt` exited 0 on each of `cea9e15`, `a885fbc`, `8727113`, `f93bd03`, `f67214b`, `818d8dc`, `663b1d9`, `947fbb6`, `b6e7072`.
6. Commit messages are one line with no trailer. I found no `!!`, `synchronized` or `java.util.concurrent` in the added lines.
7. I searched `specs/`, `docs/` and the README for text these tests make wrong and saw none.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :consumer:check` on the head | 0 |
| `./gradlew :consumer:jvmTest --rerun`, three times on the head | 0, 0, 0 |
| the same with temporary logging, 5 idle, 5 loaded, then 8 loaded runs | 0 each |
| `./gradlew :consumer:jvmTest :consumer:detekt`, each commit | 0 each |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew :consumer:detektJvmTestSourceSet :consumer:detektTestJvm --continue` | 1 |

The last one is not part of `check`. The only line it reports in the files of this branch that I filtered for is `InjectDispatcher` in `ViewportScreenUnderTest.kt:298`, on a line the branch did not change.

## Skipped

- Device tests: no phone and no emulator.
- The full repository check: only test code changed.
- A Mac run: none here.

All probes, breaks and logging were undone before this report.

## Open questions

- Should the desktop line height be fixed in `DocumentText`? Choice taken: not part of this review's verdict.
