# Run report: 52 bridge module option

## Result

The `bridgeModule` option goes from the Gradle plugin to the compiler plugin and is checked. No enum is created.

Branch `feat/52/bridge-module-option`, base `fb75ea90`. Last code commit: `4511d82`.

Commits:

- `feat(catalog-model): name a server module for the compiler plugin`
- `feat(compiler-plugin): read and check the server module name`
- `feat(gradle-plugin): pass the server module name to the compiler` (also holds the texts)

## What was done

- `catalog-model` has `CompilerPluginOptions.BRIDGE_MODULE`, `defaultBridgeModuleName` and `isWindowsDeviceName`. `PartName` uses the last one, so there is one list.
- The compiler plugin reads `bridgeModule`, and makes the default from Kotlin's module name when it is not passed.
- `BridgeLimits` checks the name. Keywords come from `isKotlinIdentifier` in `core`, so no second list was needed. `sharedPackageProblems` also compares each enum package with the bridge packages, ignoring case. `BridgeEnumPackageRule` builds the enum package.
- The Gradle plugin has `producer { moduleName }` and passes `bridgeModule` to every producer compilation.
- `docs/limitations.md` and `contracts/build-tooling.md` state the name rules. `tasks.md` does not name this option as open, so it is unchanged.

## Commands

| Command | Exit code |
|---|---|
| `./gradlew :catalog-model:test :catalog-model:detekt` | 0 |
| `./gradlew :compiler-plugin:test :compiler-plugin:detekt --continue` | 0 |
| `./gradlew :gradle-plugin:test :gradle-plugin:detekt` | 0 |
| `./gradlew :gradle-plugin:functionalTest --tests '*SsrComposeCompileInputs*' --tests '*SsrComposeModuleName*'` | 0 (9 tests) |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" failed, because the run is root |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

Earlier failing runs that were not the red runs of tests:

- `compiler-plugin:detekt` failed once on `ReturnCount`. The function was rewritten.
- `compiler-plugin:test` failed once in `BridgeClassRuleTest`, see below.
- `gradle-plugin:detekt` failed once on `TooManyFunctions`. The two new Gradle tests moved to `SsrComposeModuleNameInputsTest.kt`.
- Maven Central answered 429. The builds used its Google mirror through init scripts in the Gradle user home and in the TestKit home under `gradle-plugin/build`. Neither is in a commit.

The `functionalTest` command was not run exactly as the brief wrote it: the second filter is there for the new file.

## Red output

`BridgeModuleNameTest` in `catalog-model`, with the function returning its input:

- every path example failed, for example `expected: <feature_checkout> but was: <:feature:checkout>` and `expected: <root> but was: <:>`
- Turkish locale: `expected: <billing> but was: <:BILLING>`

`BridgeModuleOptionTest` in `compiler-plugin`, before the option existed:

- the refused names and both overlap tests with the option failed with `Unsupported plugin option: ...:bridgeModule=...`
- the 64 character name: `expected: <OK> but was: <COMPILATION_ERROR>`
- no option and bad default, and no option with overlap: `expected: <COMPILATION_ERROR> but was: <OK>`

`SsrComposeModuleNameInputsTest` in `gradle-plugin`, with the option not passed:

- set name: `expected: <[[server], [server]]> but was: <[[], []]>`
- default: `expected: <[[root], [root]]> but was: <[[], []]>`

The first red run of the set name test failed in the test helper, not in an assertion. The helper was fixed and the test was run again without the option, which gave the line above.

## Breaks

Each break was undone after its run.

| Break | What failed |
|---|---|
| Replace each character on its own | `:my--app`: `expected: <my_app> but was: <my__app>` |
| Lowercase with the default locale | `expected: <billing> but was: <b_ll_ng>` |
| Skip the name check | all six refused names and the bad default: `expected: <COMPILATION_ERROR> but was: <OK>` |
| Compare only bridge packages | both overlap tests and the no option test: `expected: <COMPILATION_ERROR>` |
| Compare the enum package without folding case | the case test only: `expected: <COMPILATION_ERROR>` |
| Refuse 64 characters | the 64 character test: `COMPILATION_ERROR` instead of `OK` |
| Fail without the option | no option tests: the message was `The module name '' cannot be used`, so `app.v2.my_server` and `2024` were missing |
| Use Kotlin's module name style | set name: `but was: <[[fixture_main], [fixture_test]]>` |
| Use the folder's name | default: `but was: <[[first], [second]]>` |

The "Kotlin's module name" break built the name as `<project>_<compilation>`. It did not read Kotlin's own value.

## Changed outside the new behaviour

- `BridgeClassRuleTest` now passes `bridgeModule`. It compiles with a module name of 200 characters, whose default is over the limit. Its assertions are unchanged.
- `FixtureProject.readCompilerSetup` can read another compile task. For `compileTestKotlin` the print task runs `jar` first.

## Skipped

- Device and emulator checks: there is none.
- The rest of `functionalTest`, and `scaleTest`.

## Noticed and not changed

- `BridgeLimits` still has its own upper case list of Windows device names for bridge packages. It could use `isWindowsDeviceName`.
- A `moduleName` with a comma is likely to fail as a bad plugin option before the name check can explain it. This was not run.
- The name is checked only in a module that holds a catalog.

## Open questions

- Plain `kotlinc` with no `bridgeModule`, a held catalog and a Kotlin module name that gives a bad default (over 64 characters, or starting with a digit) now fails, though no enum uses the name yet. Choice taken: fail, as the design says.
