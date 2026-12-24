# Run report: number, flag and list parameters in bridges (#52, #40)

## Result

Done. A created bridge now takes `Long`, `Double`, `Boolean` and lists of `String`, `Long`, `Double` and `Boolean`, each required, required and nullable, or optional. Text can now also be required and nullable. Choices and lists of choices keep the old error. Nothing under `core/`, `consumer/`, `producer/` or `compiler/consumer/` changed.

Branch `feat/52/scalar-and-list-kinds`, from `fb75ea90`. 17 files, 638 lines added, 103 removed.

- `6102d52` feat(compiler-plugin): create number and flag parameters in bridges
- `5b7b142` feat(compiler-plugin): create list parameters in bridges (last code commit)
- `80cde36` docs(spec): record the bridge kinds that are built

## Commands

| Command | Where | Exit |
|---|---|---|
| `./gradlew :compiler-plugin:test` | base, before any change | 1 first (Maven Central downloads failed), 0 with the mirror |
| `./gradlew :compiler-plugin:test :compiler-plugin:detekt` | `6102d52` | 0 |
| `./gradlew :compiler-plugin:test :compiler-plugin:detekt` | `5b7b142` | 0 |
| `./gradlew :contract-tests:jvmTest :gradle-plugin:functionalTest --tests '*NamedBridge*'` | `80cde36` | 1: contract tests passed, 11 of 11 functional tests failed on downloads (429) |
| `./gradlew :gradle-plugin:functionalTest --tests '*NamedBridge*'` | `80cde36`, retry | 1, same cause |
| the same, with the mirror in the TestKit home | `80cde36` | 0 |
| `./gradlew build -x functionalTest --continue` | `80cde36` | 1: only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" failed (runs as root) |
| `python3 .ai/scripts/check-links.py` | docs change | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | docs change | 0 |

All Gradle commands ran with `--configuration-cache`. The mirror was an init script outside the repository (the user Gradle home, and the TestKit home under `build/`). No commit holds it.

## Red first

Slice 2 tests against `fb75ea90`: 7 of 7 failed. The runtime tests failed with `expected: <OK> but was: <COMPILATION_ERROR>`, from messages such as "its parameter 'title' of kind Text, required, nullable, is not supported yet". The wrong type, missing and misnamed tests failed because the error at the caller was the refusal and not the type or parameter error.

Slice 3 tests against `6102d52`: 9 failed.

- every kind required, null sent as nothing, nullable with a value, optional left out, optional passed, empty and long lists: `expected: <OK> but was: <COMPILATION_ERROR>`
- wrong type, missing and misnamed: the refusal showed in place of the expected error
- 118 required `List<String>`: `NoSuchElementException: Collection contains no element matching the predicate` (no bridge was created)

The 118 optional `Long` run test and the 119 `Long` test were green at once, because slice 2 had built that kind. Their breaks are below. The choice row is old behaviour, so it could not be red first.

## Breaks

Each break was undone with the reverse edit.

| Break | Failed, with |
|---|---|
| `Whole` creates `DecimalNumber` | every kind required: `count, WholeNumber(value=42)` expected, `DecimalNumber(value=42.0)` found. Also the nullable, optional and 118 value tests |
| `wholeListValue` replaced by `decimalListValue` | every kind required, empty and long lists, nullable and optional passed: list contents differ |
| required nullable `null` left out | null sent as nothing: four `None` entries expected, `[]` found |
| optional `null` sent as `None` | optional left out: `[]` expected, four `None` entries found |
| non-null branch drops the value | nullable and optional passed, 118 `Long`: values expected, `None` or nothing found |
| empty lists filtered out (in `ConsumerComponent`, temporary) | empty and long lists: `names, ListValue(items=[])` missing |
| `Whole` declared as `Any` | wrong type: `expected: <COMPILATION_ERROR> but was: <OK>` |
| every parameter has a default | missing and misnamed: `expected: <COMPILATION_ERROR> but was: <OK>` |
| `Choice` and `ListOf` accepted as text | 14 refusal tests, among them `tone`, `tones`, `nullableTone` and the real uses of a refused component |
| `MAX_PARAMETERS = 119` | both 119 tests: `expected: <COMPILATION_ERROR> but was: <OK>` |
| `MAX_PARAMETERS = 117` | 118 `Long` run test and all 118 load tests, `optional whole` and `required list of text` among them |
| `IMPLICIT_NOTNULL` removed | nothing failed, see below |

The breaks ran on the slice 2 tests before `6102d52` and again on the wider tests before `5b7b142`.

## Tests that moved to `Choice`

- `BridgeCatalogRefusalTest`: the refused `count`, `ratio` and `enabled` parameters are gone (now supported). `nullableTitle` became `nullableTone`, and `tags` became `tones` (list of choice).
- `NamedBridgeCreationTest`: the unsupported component's `count` is now a `Choice`, so its catalogs declare the `Tone` list.
- `BridgeCompositionRunner`: the scene helpers moved to the new `HoleCallScene.fixture.kt`, so the new runner can share them.

## Skipped

- Device and emulator checks: there is none.
- `scaleTest` and the recheck of the limits: slice 7. The new shapes were added to the 118 parameter test only, not to the 150 function scale shapes. Class file size for the new kinds was not measured.
- The design file: none of its slices is marked as built, so I did not mark slices 2 and 3.

## Noticed

- Removing `IMPLICIT_NOTNULL` leaves every test green. I think the JVM backend unboxes from the parameter type anyway, but I did not check the bytecode. I kept it, as the design and the brief ask for it.
- `DataValue.DecimalNumber` refuses `NaN` and infinity, so such a `Double` fails the composition. I wrote this in `docs/limitations.md`.
- `docs/limitations.md` never said that only text can be placed. I added one bullet on parameter kinds, because the documentation rule asks for current limits to be listed.
- The built code uses `Map` in `ConsumerComponent`, and the design's `ImmutableMap` text is not built yet.

## Open questions

`contracts/producer-api.md` and R21 say bridge list parameters are `ImmutableList` (ADR 0033, #294). The brief and the design table say `List`, and R21 slice B is not built. I took `List`, which changes less, and added one sentence to the contract: until #294 changes the bridges, created list parameters are `List`. Should #294 slice B make this change, as R21 plans?
