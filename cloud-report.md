UNFINISHED: `crew/check-451` is not run yet.
Report `full-check-386-451`. Only `crew/check-386` is below.

| Branch | Commit | Command | Exit code | Tests run | Failed |
| --- | --- | --- | --- | --- | --- |
| crew/check-386 | e06e90d5f3413ef597423f2d6449ccbad43f13e4 | `./gradlew build --continue --configuration-cache --console=plain` | 1 | 3363 (3 more skipped) | 1 (known) |
| crew/check-386 | e06e90d | `./gradlew -p build-logic test --console=plain` | 0 | 7 | 0 |
| crew/check-386 | e06e90d | `python3 .ai/scripts/check-links.py` | 0 | n/a | 0 |
| crew/check-386 | e06e90d | `python3 .ai/scripts/sync-agents.py --check` | 0 | n/a | 0 |

## Failures

- `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache, when unpacked, then the error names the home and property" (`:producer-text-layoutlib:test`). Known, because the run is as root. Message: `Expected an exception of class java.lang.IllegalStateException to be thrown, but was completed successfully`.
