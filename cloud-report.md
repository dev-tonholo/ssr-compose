PASS

Review of `test/451/whole-rows-on-every-screen`, head `0e243e664198c0ba18dfe406313603c1632c4c7c`, base `fb75ea90` on `main`. No critical, major or medium finding. There is no worker's report (`crew/report-451-whole-rows` is not on origin), so I checked the claims of the item brief.

## Findings

1. Minor. `consumer/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/consumer/problem/ScreenProblemMessageTest.kt:61-62`: a size that is wrong by 1 dp now passes. `ROUNDING_TOLERANCE_IN_DP` is `1f` and the check is `difference <= tolerance`, so 319 dp and 321 dp pass for 320 dp. Before this change they failed. The fault seen on the phone is 0.00003 dp. Proof: a throwaway JVM test with `assertEquals(expected = 320f, actual = 321f, absoluteTolerance = 1f)`, and the same with 319f, passed (exit 0). A real "does not fill the space" fault would be far larger than 1 dp, so this does not block. Fix: in these two lines, use a much smaller tolerance, such as 0.01 dp.

2. Minor. `consumer/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/ScrollAccessibilityTest.kt:79`: the new test covers one cut row, at the top edge, at the end of the list. No device test has a row cut at the bottom edge, or cut rows in the middle of the list. Proof: the probe below shows that the end position at 2.975 has no row that crosses the bottom edge by more than rounding. Fix, if wanted: one more case that scrolls by half a row past row 500. It shows rows 500 to 505, cut at both edges, at density 2 as well.

## Question, not proven

The desktop probe at 2.975, scrolled to row 500 (offset 29750 px, viewport 298 px), places row 499 at y = -59 with 1 px on screen. The item brief says that only one test of this class failed on the Pixel 7 Pro, which is the end test. So the old middle test passed there and the service did not report row 499, or the phone scrolled to another offset. I cannot tell which without a phone. It does not affect the head, because the middle test now runs at density 2. It matters if a service on Android can miss a row that has 1 px on screen. To check: at 2.975 on a phone, scroll to row 500 and print the scroll offset and the rows the service gets.

## The points to look at first

1. The fixed density does not hide a fault that I could find. The probe at 2.975 gave the expected rows at the top, the middle, half a row and the end. The new test is enough for the fault of #451 (a cut row must be reported), with the gap in finding 2.
2. Yes. `DrawnTestDocument` reads `LocalDensity.current` inside the provider, and everything it measures and places is inside it. `ScrollBy` takes px, and the deltas are now computed from the same density. No line in the file still reads the density of the test rule for a distance. `Density(density = ...)` also fixes the font scale at 1, which does not change the fixed row boxes.
3. No. It accepts a difference of exactly 1 dp. See finding 1.
4. `:consumer:compileAndroidDeviceTest :consumer:detekt` passes on both commits. No device test was run.

## Checks

1. Item brief: both changes are there. Only the two named test files changed (37 lines added, 13 removed).
2. Callers: the changed helpers are private to one file. `showThousandRows` replaces every `setContent` in the class, and `scrollByPx` every `scrollByDp`. The forward scroll test at density 2 moves 200 px a step over 40000 px, so it needs about 199 steps of the 600 allowed (by reading).
3. Probes: a temporary `ZzProbeTest` in `consumer/src/jvmTest` drew 1000 rows of 20 dp with `withDesktopScene`. At density 2 it placed on screen rows 0-4, 500-504 and 995-999. At 2.975 at the end it placed rows 994-999, with row 994 at y = -59. It was removed.
4. Break for the new test: in `ScrollWindow.kt` I set `NEAR_VIEWPORTS = 0` and placed only rows that are fully visible. The probe at 2.975 at the end then had rows 995-998 and no row 994, so the expected list of the new test would not match. This is a desktop probe of the placement, not the device test itself. The device test was not seen to fail. The break was undone.
5. Each commit, `07263fec` and `0e243e66`, passes `:consumer:compileAndroidDeviceTest :consumer:detekt`. `:consumer:jvmTest :consumer:testAndroidHostTest` ran on the head only, since neither commit changes their sources.
6. Rules: no new comment, `!!`, wildcard import or concurrency type. Both commit messages are one line with no trailer. Author and committer are the same on both. No merge commit.
7. Documents: I found no text that the change makes wrong. The mentions of #451 and #452 in `specs/001-consumer-catalog-bridge/` record earlier runs.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :consumer:compileAndroidDeviceTest :consumer:detekt` on `07263fec` | 0 |
| the same on `0e243e66` | 0 |
| `./gradlew :consumer:detektDeviceTestAndroid` on the head | 1, only the two `SpreadOperator` findings in `SsrScreenTest.kt` that the item brief names, a file this delivery does not change |
| `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest --continue` on the head | 0 |
| `./gradlew :consumer:jvmTest --tests '*ZzProbeTest'`, with and without the break | 0 (the probe prints, it does not assert rows) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

Every Gradle command ran with an init script outside the repository that points Maven Central to its Google mirror. Without it, dependencies did not resolve (exit 1).

## Skipped

- All device tests: there is no phone or emulator. The phone results in the item brief are not verified.
- The full check: the run brief says not to start it, since only device tests changed.
