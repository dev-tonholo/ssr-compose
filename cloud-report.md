FAIL
Checked `crew/check-384` at `0f353b425c5c1f12b7ad035e8730ff706cc4dd4a`. `:consumer` does not compile from 49870f4 on, and one test in `:producer` fails twice.

| Branch | Commit | Command | Exit code | Tests ran / failed |
| --- | --- | --- | --- | --- |
| crew/check-384 | 0f353b4 | `./gradlew build -x functionalTest --continue --configuration-cache --console=plain` | 1 | 2108 / 2 (3 skipped) |
| crew/check-384 | 0f353b4 | `./gradlew -p build-logic test --console=plain` | 0 | 7 / 0 |
| crew/check-384 | 0f353b4 | `python3 .ai/scripts/check-links.py` | 0 | 292 links, 0 broken |
| crew/check-384 | 0f353b4 | `python3 .ai/scripts/sync-agents.py --check` | 0 | none |
| crew/check-384 | 0f353b4 | `./gradlew :producer:test --tests '*.DeviceChangeTest'` (run again alone) | 1 | 10 / 1 |

## Failures

`:consumer:compileKotlinJvm` and `:consumer:compileAndroidMain` fail. The tests that need them did not run, so the test count is not the full suite.

```
e: consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/AppliedDocument.kt:22:9 Conflicting declarations:
val switcherIds: Set<Int>
e: consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/AppliedDocument.kt:28:9 Conflicting declarations:
val switcherIds: Set<Int>
e: consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/AppliedDocument.kt:54:27 Overload resolution ambiguity between candidates:
val switcherIds: Set<Int>
val switcherIds: Set<Int>
e: consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/SessionDocuments.kt:67:61 Overload resolution ambiguity between candidates:
val switcherIds: Set<Int>
val switcherIds: Set<Int>
e: consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/SessionDocuments.kt:117:53 Overload resolution ambiguity between candidates:
val switcherIds: Set<Int>
val switcherIds: Set<Int>
```

`DeviceChangeTest`, "given a tap that ran, when the theme changes and it is tapped again, then each tap sees its own theme". Failed again when run alone (`DeviceChangeTest.kt:229`).

```
AssertionFailedError: expected: <[Light, Dark]> but was: <[Light, Light]>
```

`LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache, when unpacked, then the error names the home and property". This is the known failure when run as root.

```
Expected an exception of class java.lang.IllegalStateException to be thrown, but was completed successfully
```

## Each commit alone

For each commit of `git rev-list --reverse 1acaf2c3e..0f353b4`: `./gradlew :producer:compileTestKotlin :producer:detekt :consumer:compileTestKotlinJvm :consumer:detekt :contract-tests:compileTestKotlinJvm --configuration-cache --console=plain`.

| Commit | Subject | Exit code |
| --- | --- | --- |
| e59f3de | feat(producer): send the click of a clickable node as a remote click | 0 |
| a0024d6 | feat(producer): run a remote click in a snapshot | 0 |
| dabdcd2 | feat(producer): refuse a node with more than one click modifier | 0 |
| 9fd9267 | feat(producer): queue a trigger for the scene thread | 0 |
| 77a72ce | feat(producer): run a remote click when its trigger arrives | 0 |
| f94c4a4 | feat(consumer): make a server node with a remote click tappable | 0 |
| b5d176e | feat(consumer): send a trigger when a remote click is tapped | 0 |
| 093efc8 | test(producer): keep the order of a tap and a device change | 0 |
| 2b4fd1d | test(contract): tap a remote click on a real pair | 0 |
| 941442c | feat(producer): send a local switcher with every variant laid out | 0 |
| 8907936 | feat(producer): send a switchTo click as a local click | 0 |
| 7220c65 | feat(producer): hold a switch for the scene thread | 0 |
| 205ddfd | feat(producer): select the variant the device switched to | 0 |
| fcaf585 | feat(consumer): index the switchers of a document off the main thread | 0 |
| 231942f | feat(consumer): show the chosen variant of a switcher on a tap | 0 |
| 49870f4 | refactor(consumer): collect the switcher ids while a document is reconciled | 1 |
| 0f353b4 | feat(consumer): send the variant the user switched to | 1 |

49870f4 and 0f353b4 fail with the same `switcherIds` errors: `AppliedDocument` declares it twice.

## Environment

The first try of the build stopped after 18 s: Maven Central answered 404 for Kotlin 2.4.21 artifacts. All Gradle commands in the table ran with an init script outside the repository (`-I`) that adds the Google mirror of Maven Central.

Device tests and `functionalTest` were not run.
