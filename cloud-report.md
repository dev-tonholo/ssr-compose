# Run report for #104 (T096, common tests)

## What was done

- Base: `fb75ea90`. Branch: `test/104/device-change-reporting`.
- Last code commit: `790aaef test(consumer): cover the reporting of device changes`.
- Added `DeviceChangeReportingTest.kt` with four tests, and changed the T096 and T098 lines of `tasks.md`.
- `git diff` against the base holds no production code.

## Commands

`<mirror>` is a temporary Gradle init script kept outside the repository. See "Noticed".

| Command | Exit |
|---|---|
| `./gradlew :consumer:jvmTest --tests "*DeviceChangeReportingTest"`, without the mirror | 1, dependencies not resolved |
| the same with `-I <mirror> --refresh-dependencies` | 0 |
| the same with `--offline`, once per break | 1 each, as expected |
| `./gradlew -I <mirror> detekt --refresh-dependencies` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew -I <mirror> build -x functionalTest --continue --configuration-cache` on `790aaef` | 1. 62 tests in `:producer-text-layoutlib:test`, 1 failed: `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache", the known failure as root. No other failure |

## Red output

The production code already existed, so each test was shown red by its break. Every break was undone by the reverse edit.

Break 1, `.drop(count = 1)` instead of `.dropWhile`. Failed: "given a change before the answer". `assertEquals(expected = listOf(DeviceChanged(LIGHT)), actual = harness.changesSent())`, actual `[]`.

Break 2, `.dropWhile` removed. Failed: "given an accepted app, when the same device is read again", with `expected = emptyList()` and an actual list holding the introduced device. "two values change in turn" and "introduced values return" also failed on `expected = expected, actual = harness.changesSent()`, because the introduced device was sent first.

Break 3, `.take(count = 1)` added. Failed: "two values change in turn" and "introduced values return". Both got only the first (landscape) change.

Break 4, `.filter { current -> current != device }` instead of `.dropWhile`. Failed: "introduced values return", which got only the landscape change.

## Skipped

- `DeviceChangeTest.kt` on a device: no phone or emulator here, and out of scope.

## Noticed

- Maven Central and the Gradle plugin portal answered some downloads with 404 for files that exist, with different files each try. Gradle then cached the misses. About 12 retries did not get through. The runs passed with an init script that adds Google's Maven Central mirror as a first repository. The script is not in the repository.

## Open questions

- None about the code.
