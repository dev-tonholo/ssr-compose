PASS

Report `full-check-386-451`. Both branches fail only the known test, which fails because the run is as root.

| Branch | Commit | Command | Exit code | Tests run | Failed |
| --- | --- | --- | --- | --- | --- |
| crew/check-386 | e06e90d5f3413ef597423f2d6449ccbad43f13e4 | `./gradlew build --continue --configuration-cache --console=plain` | 1 | 3363 (3 more skipped) | 1 (known) |
| crew/check-386 | e06e90d | `./gradlew -p build-logic test --console=plain` | 0 | 7 | 0 |
| crew/check-386 | e06e90d | `python3 .ai/scripts/check-links.py` | 0 | n/a | 0 |
| crew/check-386 | e06e90d | `python3 .ai/scripts/sync-agents.py --check` | 0 | n/a | 0 |
| crew/check-451 | 0d09b55c1296c2e2f8c0f08f443997320e5c9d0c | `./gradlew build --continue --configuration-cache --console=plain` | 1 | 3347 (3 more skipped) | 1 (known) |
| crew/check-451 | 0d09b55 | `./gradlew -p build-logic test --console=plain` | 0 | 7 | 0 |
| crew/check-451 | 0d09b55 | `python3 .ai/scripts/check-links.py` | 0 | n/a | 0 |
| crew/check-451 | 0d09b55 | `python3 .ai/scripts/sync-agents.py --check` | 0 | n/a | 0 |

## Failures

On both branches, `:producer-text-layoutlib:test`, `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache, when unpacked, then the error names the home and property". Message: `Expected an exception of class java.lang.IllegalStateException to be thrown, but was completed successfully with the result: <a temporary folder>`. It is the known failure, so it was not run again alone.

## How the numbers were read

- Test counts come from the JUnit XML files of the last run. Old result folders were deleted between the two branches.
- On `crew/check-386`, the counted run is the fourth attempt on the same commit. Tasks that had passed in the third attempt were up to date and did not run again.
- On `crew/check-451`, the build cache restored the results of `:gradle-plugin:functionalTest`, `:gradle-plugin:test`, `:tooling:test`, `:compiler-plugin:test`, the `:catalog-model` tests and the `:core`, `:core-testing`, `:consumer` and `:contract-tests` tests. Those did not run again on this commit. The `:producer` and `:producer-text-layoutlib` tests ran.
- `crew/check-451` has 16 fewer tests than `crew/check-386`. Its tree has fewer load tests in `:producer`.

## Environment

- The first attempt on `crew/check-386` had exit code 1 before any task, because plugin dependencies did not resolve from the Gradle plugin portal. An init script outside the repository then pointed Maven Central at its Google mirror.
- The second attempt had the same failure, because the script did not yet cover the plugin repositories of `build-logic`. The script was extended.
- The third attempt had exit code 1: the 62 functional tests of the Gradle plugin could not resolve dependencies, plus the known failure.
- The init script was then copied into the TestKit home. In the fourth attempt all 62 functional tests passed.
- No device test ran.
