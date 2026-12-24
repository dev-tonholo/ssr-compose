# Run report: 79-104-device-tests

## Result

Both device tests are written and the device test program builds. No test ran on a phone or an emulator, so none of them has been seen to pass or to fail.

Two of the three breaks in the brief will probably not make their test fail. Use the edits under "Breaks to run".

- Base: caad0ae11 (`test/78/state-change-in-slot`)
- Branch: `test/79/device-tests`, last code commit 7cd55ef
- 8000d49 `test(consumer): draw a slot inside a slot on a phone`
- 7cd55ef `test(consumer): report a device change on a phone`

`FakeConnection` now keeps `introducedDevice`. That was smaller than a second change back to the first theme.

## Commands

Every Gradle command ran with `-I <init script>`. The script lives outside the repository and points Maven Central at its Google mirror. Without it the build fails while resolving `build-logic` (exit 1).

| Command | Exit |
|---|---|
| `./gradlew :consumer:compileAndroidDeviceTest :consumer:detekt` on the base | 0 |
| the same before commit 8000d49 | 0 |
| the same before commit 7cd55ef | 0 |
| `./gradlew :consumer:assembleAndroidDeviceTest` on 7cd55ef | 0 |
| `./gradlew :consumer:jvmTest --tests '*ConsumerSession*'` | 0 |
| the same without `distinctUntilChanged()` | 1 |
| the same without `dropWhile` | 1 |
| `./gradlew :consumer:jvmTest --tests '*.SlotRenderingTest'` with the slot at x = 8 dp | 1 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The full build was not run, as the brief says. All temporary edits of product code were undone with the reverse edit, and `git status` was clean after them.

## Red output

The new device tests have no red output, because there is no device. The desktop tests stand in for the edits.

Without `distinctUntilChanged()`, 1 of 194 tests failed:

```
ConsumerSessionTest[jvm] > given a window that hides and returns, when it returns, then the producer is told once[jvm] FAILED
    java.lang.AssertionError at ConsumerSessionTest.kt:688
```

Without `dropWhile`, many failed, for example:

```
ConsumerSessionTest[jvm] > given an accepted app, when the window size drops to zero, then the producer is not told[jvm] FAILED
    java.lang.AssertionError at ConsumerSessionTest.kt:456
```

With the slot content at x = 8 dp:

```
SlotRenderingTest[jvm] > given a component with a slot inside a slot, when shown, then the inner text is inside both[jvm] FAILED
    java.lang.AssertionError at SlotRenderingTest.kt:102
```

## Breaks to run

Run one at a time on a phone and undo each with the reverse edit. All paths are under `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/`.

### Slot test

In `document/SlotContentBox.kt`, in `measure`, change `placeable.place(x = 0, y = 0)` to `placeable.place(x = 8.dp.roundToPx(), y = 0)`. The left assertion should fail.

The brief's `x = 1` moves the text 2 px over the two slots. `assertDpEquals` allows 1 dp, so on a phone with density 2 or more this is expected to pass.

### Theme change test

In `session/ConsumerSession.kt`, in `followDevice`, delete the line `sender.send(message = ConsumerMessage.DeviceChanged(device = current))`. The test should time out in `waitUntil`.

### Same configuration test

In `session/ConsumerSession.kt`, in `followDevice`, delete the line `.dropWhile { current -> current == device }`. The session then sends the introduced device after `Accepted`, so the list holds two changes. The theme change test should fail too.

Removing `distinctUntilChanged()`, as the brief says, cannot make this test fail:

- `AndroidComposeView.updateConfiguration` returns early for an equal configuration (ui 1.13.0).
- `snapshotFlow` already drops a value equal to the last one (runtime 1.13.0).
- `distinctUntilChanged()` only matters after the window filter drops a value, when a window goes to zero size and comes back. The desktop test above covers that.

So on a phone this test shows that the same configuration sends nothing, but it does not guard that operator.

## Risk on Android 12L and 13

On API 32 and 33, `AndroidComposeView` reads `resources.configuration` again after each global layout (`dispatchConfigurationChangeIfNeeded`). If a layout pass happens after the dispatch, the theme goes back to the real one and a second `DeviceChanged` is sent. Both device change tests could then fail on such a phone without a product bug. I could not check whether a layout pass happens there. The test does not work around it.

## Words of T073 and T096 that are true once both pass

T073: the file `consumer/src/androidDeviceTest/.../consumer/SlotRenderingTest.kt` exists and "nested slots render nested" is tested on a phone. "Still open: verification of all US4 slot cases once T072 and T074 land" does not change.

T096: the file `consumer/src/androidDeviceTest/.../consumer/DeviceChangeTest.kt` exists, and "a configuration change on a device sends one" is true for a theme change handed to the activity's window. "An unchanged value sends nothing" is true for the same configuration. These tests do not cover a change during the introduction.

## What I checked

Test names, the Arrange, Act and Assert parts, line length, no fixed sleep, no setting of the phone changed, no rotation, no product code in the diff, and author and message of each commit.

## Noticed and not changed

- T073 names `commonTest/.../internal/SlotRenderingTest.kt` and T096 names `commonTest/.../internal/DeviceChangeReportingTest.kt`. Neither file exists.

## Open questions

- The brief's third test name makes a line over 120 characters. I used `given_an_accepted_app__when_the_same_configuration_comes_again__then_nothing_is_sent_before_the_next_change`.
- Should the slot test catch a 1 px shift? I kept `assertDpEquals`, as the brief says. Catching it needs an exact check in pixels, rounded per level.
- Should the class be `SlotRenderingDeviceTest`? I kept `SlotRenderingTest`, because the two source sets never compile into one program.
