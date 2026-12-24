# #90 (T083): several catalog and contract versions

## Done

- Added `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/MultiVersionTest.kt` with the four tests of the brief.
- Ticked T083 in `tasks.md` and noted that localized reasons are put off (R22 decision 6).
- No production code changed.
- Branch `test/90/several-versions`, base fb75ea90, one commit and last code commit: `test(producer): serve several catalog and contract versions at once`.

## Commands

`I` below is `-I <temporary init script>`, see "Environment". All ran with `LANG=C.UTF-8 LC_ALL=C.UTF-8`.

| Command | Exit |
|---|---|
| `./gradlew :producer:test --tests "*MultiVersionTest"` without `I` | 1, dependency downloads failed |
| `./gradlew I :producer:test --tests "*MultiVersionTest"` | 0 |
| the same with each of the four breaks | 1 each |
| `./gradlew I detekt :producer:test --tests "*MultiVersionTest"` | 0 |
| `./gradlew I build -x functionalTest --continue --configuration-cache` | 1, only the known failure below |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The only failing test of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (62 tests in that module, 1 failed). It fails because the run is root.

## Red output

The code already existed, so there is no red run before an implementation. Each test was shown to fail with a break. Each break failed only its own test (4 tests, 1 failure), and was undone with the reverse edit.

1. `ScreenRegistry.screen` returns the screen of the last registered version. Line 53: `Expected value to be of type ProducerMessage$Screen, actual ProducerMessage$ScreenUnavailable`.
2. `ScreenRegistry.screen` falls back to any version that has the name. Line 92, waiting for the event: `TurbineAssertionError: No value produced in 3s`.
3. `Admission.decodeAndValidate` uses `codecs.values.first()`. Line 126, opening a screen on a refused session: `TurbineAssertionError: No value produced in 3s`. It stops there, before the assertion on the answers.
4. `ScreenOpening.kt` keeps the first `Consumer` in a top level `var`. Line 174: expected `[3.4.0 pt-BR]`, actual `[1.2.0 en-US]`.

## Environment

The plugin portal redirects to Maven Central, which answered HTTP 429. Retries did not get through. Gradle then ran with an init script outside the repository that adds Google's copy of Maven Central (`https://maven-central.storage-download.googleapis.com/maven2/`). No repository file changed for this.

## Skipped

- Device checks: there is no device, and the change is test only.
- Localized reasons, `DeviceChanged` and a second real codec: out of scope.

## Noticed, not changed

- The T083 line also asks that what one session introduced never appears in another. The fourth test checks app version and device language, not every field.

## Open questions

- None.
