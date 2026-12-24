# Run report: 46-placed-component-test

The device test builds but DID NOT RUN. This machine has no phone and no emulator.

## What was done

- Branch `test/46/component-at-its-box`, from b9eaa4677082ce5a68320fbf16d16bafac973672.
- One commit, also the last code commit: `e76a08f4b7b9f8373983b7ea4880e76f64f4591a test(consumer): check that app components sit at their boxes on a phone`.
- New class `consumer/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreenPlacementTest.kt` with one test, `given_two_placed_components__when_shown__then_each_app_composable_draws_its_value_at_its_box`.
- Ticked T042 in `specs/001-consumer-catalog-bridge/tasks.md`.

## Commands

The Gradle commands used an init script outside the repository that puts the Google mirror of Maven Central first.

| Command | Exit |
|---|---|
| `./gradlew :consumer:compileAndroidDeviceTest :consumer:detekt --configuration-cache`, without the init script | 1 (plugin artifacts did not resolve) |
| Same, mirror only added after the other repositories | 1 (plugin jars did not resolve) |
| Same, mirror first, test inside `SsrScreenTest` | 1 (detekt `TooManyFunctions`: 12 functions, maximum 11) |
| Same, mirror first, test in `SsrScreenPlacementTest` | 0 |
| `./gradlew :consumer:assembleAndroidDeviceTest --configuration-cache` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Red output and break

There is no red output, because no device test can run here. The break below was not run either. It is for the engineering manager to run.

In `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/PlacedNodes.kt:269-270`, replace

```kotlin
                    x = geometry.boxes.x[index].dp.roundToPx(),
                    y = geometry.boxes.y[index].dp.roundToPx(),
```

with

```kotlin
                    x = 0,
                    y = 0,
```

Expected failure: the `secondBounds.left` assertion (expected 40, actual 0). Undo with the reverse edit.

## Skipped

- Running the test and the break: no device.
- Full build: the brief says it is not needed.

## Noticed and not changed

`git grep -n "T042" -- specs docs .ai` also finds:

- `.ai/skills/speckit-converge/SKILL.md:220`, an example in a template.
- `specs/001-consumer-catalog-bridge/design/R20-server-rendered-content.md:276`.
- `specs/001-consumer-catalog-bridge/tasks.md:208` (T054), which names `SsrScreenTest.kt` of T042.

The T042 line still names `SsrScreenTest.kt` and a longer test name that does not exist.

## Open questions

- The brief puts the test in `SsrScreenTest.kt`, but detekt does not allow a 12th function there. Choice: a new class, `SsrScreenPlacementTest.kt`, with no `@Suppress` and no change to other tests.
- For the same reason, the new text in the T042 line differs from the exact text of the brief: it names `SsrScreenPlacementTest.kt` for the boxes.
