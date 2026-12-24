Crew role: worker · Dispatched by: engineering-manager · Item: 79-104-device-tests

# Two tests that run on a phone: a slot inside a slot (#79) and a device change (#104)

## Goal and why

#79 (T073) and #104 (T096) each miss one test on a phone. The code they check exists and its tests on the desktop pass. Write the two tests. You have no phone: you compile them, and the engineering manager runs them on two phones.

## Size and reason

Small, about 200 changed lines. Two new test files in one source set, no product code.

## Skills

`build-and-verify` before the first Gradle command. Follow `common.md` for clean code and commits.

## Facts and decisions

- Base: the head of `test/78/state-change-in-slot` (caad0ae11), which is main b4d22e86a plus three slot tests. Your branch: `test/79/device-tests`.
- Both files go into `consumer/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/consumer/`. The test names there have underscores, not spaces: `given_..__when_..__then_..`, because old Android versions refuse spaces. Read `SsrScreenSlotTest.kt`, `HiddenHostDeviceTest.kt`, `testing/SlotScreens.kt`, `testing/FakeConnection.kt`, `testing/DpAssertions.kt` and `testing/DocumentTesting.kt` first and use what is there.
- `FakeConnection.sentMessages` holds every message after the introduction. `showSsrScreen` in `testing/SlotScreens.kt` shows a screen. `composeRule` comes from `androidx.compose.ui.test.junit4.v2.createComposeRule`; the test that needs the activity uses `createAndroidComposeRule<ComponentActivity>()` from the same `v2` package.
- The desktop version of the slot test is `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/SlotRenderingTest.kt` on your base. Use the same tree: a `Card` slot inside a `Section` slot, each padding its content.
- `consumer/src/commonMain/.../internal/device/ComposeDeviceValues.kt` reads the device: `isSystemInDarkTheme()`, `LocalDensity`, `LocalWindowInfo`, the language. `ConsumerSession` sends `ConsumerMessage.DeviceChanged` when they change after `Accepted`.
- Never change a setting of the phone and never rotate it: the phones belong to a person. A test hands the change to the window of its own activity: `activity.window.decorView.dispatchConfigurationChanged(configuration)` on the main thread, with a copy of `activity.resources.configuration`. This is the call Android makes for an activity that handles a change itself, and it reaches the Compose view without a new activity.
- In the copy, turn the night bits of `uiMode` to the other value of the two (`Configuration.UI_MODE_NIGHT_YES` and `Configuration.UI_MODE_NIGHT_NO`), because you do not know which one the phone has.

## Files to change

- New `SlotRenderingTest.kt`, class `SlotRenderingDeviceTest` if the desktop class name clashes when both source sets compile into one program.
- New `DeviceChangeTest.kt`.
- Nothing else. The engineering manager updates `tasks.md`.

## The tests

| Test | Expected | Break that must make it fail |
|---|---|---|
| `given_a_component_with_a_slot_inside_a_slot__when_shown__then_the_inner_text_is_inside_both` | the bounds of the inner text are at left 20 dp and top 42 dp, checked with `assertDpEquals` | in `SlotContentBox.kt`, place one pixel to the right |
| `given_an_accepted_app__when_the_theme_of_the_window_changes__then_one_device_change_is_sent` | exactly one `DeviceChanged`, whose device differs from the introduced one in `theme` only | in `ConsumerSession.kt`, do not send `DeviceChanged` |
| `given_an_accepted_app__when_the_window_gets_the_same_configuration_again__then_nothing_is_sent_before_the_next_change` | after the same configuration twice and then a new theme, the messages hold only the one change | in `ConsumerSession.kt`, remove `distinctUntilChanged()` |

`FakeConnection` does not keep the introduction. For the second test compare with the device of a second change back to the first theme, or let `FakeConnection` keep the introduction it decodes, in a property with a KDoc line. Choose the smaller one.

Wait with `waitUntil` for the message, then with `waitForIdle`, then read the list. Never use a fixed sleep.

## Commands

- `./gradlew :consumer:compileAndroidDeviceTest :consumer:detekt` : exit 0 on each commit. If the task name is not found, `./gradlew :consumer:tasks --all | grep -i devicetest` shows it.
- `./gradlew :consumer:assembleAndroidDeviceTest` once on the last commit: exit 0.
- Not needed: the full build. No product code changes.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

- Two commits, `test(consumer): draw a slot inside a slot on a phone` and `test(consumer): report a device change on a phone`.
- The device test program builds. The report says clearly that no test ran, and gives for each break the exact edit, so that the engineering manager can run it.

## What could go stale

Nothing in the documents. Say in the report which words of T073 and T096 in `specs/001-consumer-catalog-bridge/tasks.md` are true once both tests pass.

## Out of scope

Product code, the desktop tests, `tasks.md`, a new activity or manifest, rotation.

## When stuck

If `dispatchConfigurationChanged` cannot reach the composition (read the source of `AndroidComposeView` or the platform code in the artifact), stop and report what you found, with the slot test delivered.

## Report

As `common.md` says, with name `79-104-device-tests`: commits, commands with exit codes, the edits for the breaks, open questions.
