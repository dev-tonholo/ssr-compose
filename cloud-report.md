PASS

- d70e03987af3c35008f43dc7ac46ae5710a89dbd (`test/78/state-change-in-slot`): PASS
- cd20b48d4d7780ef479ebfb0710949b1bca08145 (`test/104/device-change-on-a-phone`): PASS

No critical, major or medium finding. No device test ran in this review, because this machine has no phone.

## Findings

### 1. Minor: T073 points at the wrong files (d70e039)

`specs/001-consumer-catalog-bridge/tasks.md:258`. The task is now marked done. It names `consumer/src/commonTest/.../internal/SlotRenderingTest.kt`, which does not exist. It also says that `SlotBindingTest.kt` and `SsrScreenSlotTest.kt` "hold the other cases". Neither file has a test for a slot the screen did not give. A reader who looks there for the fallback case finds nothing.

Proof: `git ls-tree -r --name-only d70e039 -- consumer/src` and the test names in both files.

Fix: name `jvmTest/.../consumer/SlotRenderingTest.kt` in place of the common path, and add `ComponentBindingsTest.kt` and `SlotContentBoxTest.kt` to the last sentence.

### 2. Minor: the same configuration test cannot fail for the reason in its name (cd20b48)

`consumer/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/consumer/DeviceChangeTest.kt:43`. `AndroidComposeView.updateConfiguration` returns early when the new configuration equals the old one (checked in the ui-android 1.13.0 sources). So the two repeated dispatches never reach the session. The known break (no `dropWhile`) also turns the theme test red, so this test adds no guard of its own. I found no single edit of product code that fails only this test. The behaviour "an unchanged value sends nothing" is guarded by `DeviceChangeReportingTest`. T096 stays true.

Fix: none needed. Drop the test if one test per behaviour is preferred.

### 3. Question, not proven: both device change tests on Android 12L and 13 (cd20b48)

`DeviceChangeTest.kt:77`. On API 32 and 33, `AndroidComposeView.onGlobalLayout` calls `updateConfiguration(resources.configuration)`. I read that in the sources. If any global layout runs after the dispatch, the theme goes back to the real one and a second `DeviceChanged` is sent. The tests would then fail, or be flaky, with no product bug. The known runs were on Android 9 and on a Pixel 7 Pro, and I do not know the Android version of the Pixel. I could not show whether a layout pass happens there.

Suggested action: run the two tests once on API 32 or 33.

### Nits

- `testing/FakeConnection.kt:31` (cd20b48): there is no blank line between `introducedDevice` and `revisions`.
- `tasks.md:266` (T078) still says that the remaining consumer tests are tracked in T073, which is now done.

## Cases of T073 and T096, with the test that holds each

Paths are under `consumer/src/`.

| Case | File | Test |
|---|---|---|
| T073 draws the slot at the producer's boxes | `commonTest/.../internal/document/SlotContentBoxTest.kt` | `given a slot's nodes, when measured, then each is fixed to the producer's box and placed there` |
| same, on a device | `androidDeviceTest/.../SsrScreenSlotTest.kt` | `given_a_slot_node_away_from_the_slot_corner__when_shown__then_it_is_drawn_at_the_producers_box` |
| T073 reports the slot's space | `SlotContentBoxTest.kt` | `given a slot with content, when measured, then it reports its space and places content at origin` |
| T073 nested slots render nested | `androidDeviceTest/.../SlotRenderingTest.kt` | `given_a_component_with_a_slot_inside_a_slot__when_shown__then_the_inner_text_is_inside_both` |
| T073 a slot not given falls back to the default | `commonTest/.../ComponentBindingsTest.kt` | `given an absent slot, when it is read, then strict slot fails and slotOrNull gives null` |
| T096 each change sends one after `Accepted` | `commonTest/.../internal/session/ConsumerSessionTest.kt` | `given an accepted app, when a device value changes, then the producer is told` |
| same, two changes in turn | `commonTest/.../internal/DeviceChangeReportingTest.kt` | `given an accepted app, when two values change in turn, then each is sent in order` |
| T096 a change during the introduction is sent once accepted | `ConsumerSessionTest.kt` | `given changes while connecting, when accepted, then the newest values are sent` |
| T096 an unchanged value sends nothing | `DeviceChangeReportingTest.kt` | `given an accepted app, when the same device comes before a change, then only the change is sent` |
| T096 a configuration change on a device sends one | `androidDeviceTest/.../DeviceChangeTest.kt` | `given_an_accepted_app__when_the_theme_of_the_window_changes__then_one_device_change_is_sent` |

For the fallback case, the library's part is that `slotOrNull` gives null. The default itself is in the app's own code.

## The checks

1. Item brief: both tests and both commit subjects are there, and no product code changed. The third test name differs from the brief to stay within the line limit. The break with `distinctUntilChanged()` in the brief cannot work, as the worker said. The `tasks.md` lines were added after the worker's commits, and the test code is the same as on the worker's last commit.
2. Wrong passes and slow phones: the slot test is not affected by theme, font size or language. The test APK does not set `supportsRtl`, so a right to left language keeps the layout left to right. The theme test handles a light and a dark phone. The session compares each device with the introduced one, so a change made before the collector starts is not lost. Both waits have a 5 second limit and no fixed sleep.
3. `FakeConnection`: the change is needed for the smaller of the two options in the brief. The property is `@Volatile`, is written before the answer is delivered, and is read after the screen was opened. Only `DeviceChangeTest` reads it.
4. Test rules: names, the three parts, named arguments and line length are right. The two comments in the slot test are formulas.
5. Each commit alone: see the commands below. Detekt reads every source set, `androidDeviceTest` included.
6. Commits: one line each, no trailer.
7. Documents: see finding 1 and the nits.

Breaks: I ran none, because no device test can run here. I relied on the runs named in my brief.

## Commands

Gradle ran with `-I <init script>`. The script is outside the repository and adds the Google mirror of Maven Central. Without the mirror for the plugin repositories too, the build fails while resolving `build-logic` (exit 1).

| Command | On | Exit |
|---|---|---|
| `./gradlew :consumer:detekt :consumer:assembleAndroidDeviceTest` | d70e039 | 0 |
| `./gradlew :consumer:detekt :consumer:assembleAndroidDeviceTest` | cd20b48 | 0 |
| `python3 .ai/scripts/check-links.py` | d70e039 and cd20b48 | 0 |

Skipped: every device test, and the full build, as my brief says.
