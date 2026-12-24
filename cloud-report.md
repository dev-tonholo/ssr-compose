# Item #82: name every required slot

Verdict: DONE

## What was done

A compile error now names every required slot that receives arguments, in parameter order. With one slot the text is unchanged. A new test pins that a required slot for producer content can be filled.

Branch `fix/82/name-every-required-slot`, from `fb75ea90`. Last code commit `2c7fb14`.

- `cdf2550` test(compiler-plugin): place a slot that accepts only producer content
- `2c7fb14` fix(compiler-plugin): name every required slot that receives arguments (with `research.md` and `producer-api.md`)

## Commands

`T` is `./gradlew :compiler-plugin:test --tests '*UnplaceableMessageTest' --tests '*BridgeSlotsTest' --configuration-cache`. `M` is `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache`.

| Command | Exit |
|---|---|
| `./gradlew :compiler-plugin:test --tests '*BridgeSlotsTest' --configuration-cache`, first runs, dependencies did not resolve | 1 |
| Same command, with the mirror below and `--refresh-dependencies`, on unchanged product code | 0 |
| Same command without the refresh, with the break | 1 |
| `M` before commit 1 | 0 |
| `T`, red, before the fix | 1 |
| `T` after the fix | 0 |
| `./gradlew :compiler-plugin:test --tests '*UnplaceableMessageTest' --configuration-cache`, with the break | 1 |
| `M` before commit 2 | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `2c7fb14` | 1 |

The full build has one failure, the expected one for root: `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". `UnplaceableComponentTest` and `UnplaceableBridgeRunTimeTest` are unchanged and ran in `M` and in the full build.

## Red output and breaks

`given several required slots with arguments, when described, then the error names each of them`, before the fix, `UnplaceableMessageTest.kt:24`:

```
expected: The composable 'Sheet' cannot be placed from the server: its required slots 'header', 'body' and 'footer' receive arguments, ...
actual:   The composable 'Sheet' cannot be placed from the server: its required slot 'header' receives arguments, ...
```

`given two required slots with arguments, when described, then the error joins them with and`, before the fix, failed the same way at `UnplaceableMessageTest.kt:43`.

Break for both, `.take(n = 1)` after the filter: the same two assertions failed (lines 24 and 43).

`given a required slot for producer content, when a screen fills it, then it compiles` passed before any product change. Break, `accepts == SlotAccepts.Producer -> null` in `BridgeParameterMapping.kt`: `BridgeSlotsTest.kt:46`, `expected: <OK> but was: <COMPILATION_ERROR>`. The break was undone.

## Skipped

Device and emulator checks: none on this machine, and no rendering changed.

## Noticed, not changed

- On this machine `repo.maven.apache.org` answered 404 at random for files that exist (3 of 20 requests for one jar), so Gradle could not resolve the build. A Gradle init script in the Gradle user home, outside the repository, put Google's mirror of Maven Central first for all Gradle runs that passed. The repository is unchanged.

## Open questions

- The brief's table has no row for two slots. I added a second test for the `and` form, since the brief gives that text. Drop it if one test is enough.
