Crew role: worker · Dispatched by: engineering-manager · Item: #452

# Goal and why

`ScreenProblemMessageTest` fails on a Pixel 7 Pro at 476 dpi: it expected 320.0 dp and got 319.99997 dp. The layout is right. The test compares floats exactly.

# Size and reason

Trivial. Two assertions in one file.

# Skills

`build-and-verify`.

# Facts and decisions

Base `main` at `fb75ea90`. Branch `test/452/dp-rounding`.

- `consumer/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/consumer/problem/ScreenProblemMessageTest.kt:60-61`:
  `assertEquals(expected = GIVEN_WIDTH, actual = root.right - root.left)` and the same for `GIVEN_HEIGHT` with `bottom - top`.
- The bounds are pixel values divided by the density (2.975), then subtracted. The float result can be off in its last bit.
- The helper exists: `consumer/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/consumer/testing/DpAssertions.kt:6`, `fun assertDpEquals(expected: Dp, actual: Dp)`, with `ROUNDING_TOLERANCE_IN_DP = 1f` (`testing/ProblemMessageValues.kt:7`). `ScreenProblemMessageLayoutTest.kt` uses it already.
- Lines 62 to 64 use `>=` against 16.dp and 8.dp. The padding is 24 dp and the spacing 16 dp (`consumer/src/commonMain/.../problem/ScreenProblemMessageDefaults.kt:15-16`), so they have room. Leave them.

# Files to change

- `consumer/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/consumer/problem/ScreenProblemMessageTest.kt`

# Tests

No new test.

| Test | Break that must make it fail |
|---|---|
| `given_more_space_than_the_message__when_it_shows__then_it_fills_it_with_text_and_button_apart` | pass `width = GIVEN_WIDTH - 2.dp` to `Modifier.size` in the test |

You have no device, so you cannot run the break or the test. Say so. The person with the Pixel runs both.

# Exact text or example

```kotlin
assertDpEquals(expected = GIVEN_WIDTH, actual = root.right - root.left)
assertDpEquals(expected = GIVEN_HEIGHT, actual = root.bottom - root.top)
```

Add the import `dev.tonholo.ssrcompose.consumer.testing.assertDpEquals`. Keep `assertEquals`, other tests in the file use it.

# Commands

- `./gradlew :consumer:compileAndroidDeviceTest :consumer:detektDeviceTestAndroid`
- the full check of the common rules
- for the person with the phone: `ANDROID_SERIAL=<serial> ./gradlew :consumer:connectedAndroidDeviceTest -Pandroid.testInstrumentationRunnerArguments.class=dev.tonholo.ssrcompose.consumer.problem.ScreenProblemMessageTest`

# Done

It compiles and detekt passes. The report says the device run is still owed.

One commit: `test(consumer): allow rounding in the problem message size`.

# What could go stale

Nothing in the documents. `git grep -n "assertEquals(expected = GIVEN" -- consumer/src` must find nothing.

# Out of scope

Product code, other device tests. The Dialog and Popup failures of #189.

# When stuck

If `assertDpEquals` is not visible from the file, report it.

# Report

Verdict, commit, commands with exit codes, skipped device run.
