Crew role: worker · Dispatched by: engineering-manager · Item: 46

# One test on a phone: the app's component sits at its box (#46)

## Goal and why

T042 (#46) misses one test on a phone: a server document with a placed component is shown through `SsrScreen`, and the app's composable is drawn at the box the server gave it, with the server's values. The code exists and works. You have no phone: you compile the test, and the engineering manager runs it on two phones.

## Size and reason

Small, about 40 changed lines: one test in an existing class and one line in `tasks.md`. No product code.

## Skills

`build-and-verify` before the first Gradle command. Follow `common.md` for clean code and commits.

## Facts and decisions

- Base commit: b9eaa4677082ce5a68320fbf16d16bafac973672 (main). Your branch: `test/46/component-at-its-box`.
- Add the test to `consumer/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreenTest.kt`. Test names there have underscores, not spaces, because old Android versions refuse spaces.
- What is there already, use it:
  - `greeting(title, id)` in `testing/ScreenRobot.kt` makes a `DocumentNode.Component` named `Greeting`. Its text is `PAY_NOW` by default. The robot's binding draws that text with `BasicText`, with no padding. Give the node its place with `copy(x = .., y = .., width = .., height = ..)`.
  - `documentOf(vararg children)` in `consumer/src/sharedTest/kotlin/dev/tonholo/ssrcompose/consumer/testing/DocumentBuilders.kt`.
  - `robot.Screen(connection = { connection })` shows `SsrScreen`, and `robot.waitForText(text)` waits.
  - `assertDpEquals(expected, actual)` in `testing/DpAssertions.kt`, and `getUnclippedBoundsInRoot()`.
- `BoundComponentTest.given_a_bound_component__when_drawn__then_its_binding_draws_its_values_inside_its_box` in `internal/document/` checks the same below `SsrScreen`. The new test goes through `SsrScreen` with a `FakeConnection`, as an app does. Read it for the shape, and use the same kind of constants.
- Two components, not one: the first at the top left, the second with an x and a y of its own. A test with one component at the corner would pass when the place is ignored, and one component alone would pass when all are drawn at the same place.
- `BasicText` can be smaller than its box, so check `left` and `top` of both texts, and that `right` and `bottom` do not pass the box.

## Files to change

- `consumer/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreenTest.kt`
- `specs/001-consumer-catalog-bridge/tasks.md`: the line of T042 only.

## Exact text

Test name: `given_two_placed_components__when_shown__then_each_app_composable_draws_its_value_at_its_box`.

In `tasks.md`, line of T042: change `- [ ] T042` to `- [x] T042`, and replace

`Built: `SsrScreenTest.kt` (text boxes, drawn values and placement counts) and `SsrScreenProblemTest.kt` (problem messages and retry). Still open: a single test checking that the app composable sits at its box.`

with

`Built: `SsrScreenTest.kt` (text boxes, app composables at their boxes, drawn values and placement counts) and `SsrScreenProblemTest.kt` (problem messages and retry).`

## Commands

- `./gradlew :consumer:compileAndroidDeviceTest :consumer:detekt --configuration-cache`: exit 0. If the task name is not found, `./gradlew :consumer:tasks --all | grep -i devicetest` shows it.
- `./gradlew :consumer:assembleAndroidDeviceTest --configuration-cache`: exit 0.
- `python3 .ai/scripts/check-links.py`: exit 0.
- Not needed: the full build. No product code changes.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. The build plugins need it too.

## Done

- One commit, `test(consumer): check that app components sit at their boxes on a phone`.
- The device test program builds. The report says clearly that the test did not run.
- The report gives one break in the product code that must make the test fail on a phone, as the exact edit with `path:line`: the place where a component is put at `x` and `y`. The engineering manager runs it.

## What could go stale

`git grep -n "T042" -- specs docs .ai` : change nothing but the line above, and list the other hits in the report.

## Out of scope

Product code, other tests, other tasks, the emulator name in the T042 line.

## When stuck

Take the choice that changes less and write the question in the report, as `common.md` says.

## Report

As `common.md` says, with name `46-placed-component-test`: the commit, commands with exit codes, the break as an edit, open questions.
