Crew role: worker · Dispatched by: engineering-manager · Item: 451

# Goal and why

Two device tests of `consumer` fail on a Pixel 7 Pro and pass on other phones (#451 and #452). Find out if the library or the test is wrong, and make the tests say the same on each phone.

This work is done. This file is the item brief for its reviewer.

# What was found

#451, `ScrollAccessibilityTest`: the phone has a density of 2.975. The visible area is 298 px high and the content ends at a scroll of 59,202 px. Row 994 then has `y = -59` and a height of 60, so 1 px of it is on the screen. The service is right to get this row. The test expected exactly five rows, which is true only when a row has a whole number of pixels.

#452, `ScreenProblemMessageTest`: `getBoundsInRoot` turns pixels into dp, so 320 dp comes back as 319.99997 dp.

# What was changed

- `ScrollAccessibilityTest` shows its document at a fixed density of 2, so five rows fill the screen on each phone. A new test shows the cut row at 2.975 and expects six rows.
- `ScreenProblemMessageTest` compares the two sizes with the helper `assertDpEquals` that the other device tests use.

# Out of scope

Everything outside these two test files. #440 (a page scroll skips rows) is another item.

# What was run on real phones

| Phone | Before | After |
|---|---|---|
| Pixel 7 Pro | 1 failure in each of the two classes | all 103 device tests of `consumer` pass |
| Galaxy S8 | both classes pass | all 103 device tests of `consumer` pass |
| Moto G6 | not run | `ScrollAccessibilityTest`, 6 tests, all pass |

`:consumer:detektDeviceTestAndroid` reports two findings in `SsrScreenTest.kt`. They are on `main` too and are not part of this item.
