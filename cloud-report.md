FAIL
UNFINISHED: the check of each commit is still running.

Checked `crew/check-384` at `0f353b425c5c1f12b7ad035e8730ff706cc4dd4a`. `:consumer` does not compile, and one test in `:producer` fails twice.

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

## Environment

The first try of the build stopped after 18 s: Maven Central answered 404 for Kotlin 2.4.21 artifacts. All Gradle commands in the table ran with an init script outside the repository (`-I`) that adds the Google mirror of Maven Central.

Device tests and `functionalTest` were not run.
