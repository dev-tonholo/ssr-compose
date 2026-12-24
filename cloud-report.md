# Run report: #69 describe callbacks

Verdict: DONE.

## What was done

- Base: the last commit of `feat/81/slot-arguments-in-catalog` (`ce2cb4e`). Branch `feat/69/describe-callbacks`. One commit, which is the last code commit: `feat(compiler-plugin): describe callback parameters in the catalog`.
- New `CallbackParameterMapper`. A callback is described with its argument kinds, and its enums reach `choices`.
- `ValueKindMapping` moved from a private nested type to an internal one, so that both mappers can use it.
- The refactor commit was not needed, as the brief says.
- `consumer-api.md` has the new sentence about callbacks. T064 in `tasks.md` has the note and is not ticked.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :compiler-plugin:test --tests '*CallbackKindsTest'` before the change | 1 |
| `./gradlew :compiler-plugin:test :compiler-plugin:detekt` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on the last commit | 1 |

The full check fails in one test only: `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". `common.md` says to ignore it when running as root.

Every Gradle command also had `--configuration-cache` and `--init-script <mirror script>`, a file outside the repository. See "Noticed".

## Red before the change

10 tests, 8 failed.

- none to four arguments, default, byte array, choices: `expected: <OK> but was: <COMPILATION_ERROR>`
- five arguments, returns a value, nullable argument, enum clash: the error line did not contain the new message. It had "its type is not a supported value, choice, list or composable slot".
- function types that must fail, and byte array as a value: passed before the change. Their breaks show they guard it.

## Breaks

Each was applied, run and undone with the reverse edit. The tree was the same before and after.

| Break | Failing assertion |
|---|---|
| map only `Function0` | none to four arguments: `expected: <OK> but was: <COMPILATION_ERROR>` |
| `required = true` | default: parameters equality, `required=true` instead of `false` |
| `ByteArray` case dropped | byte array: `expected: <OK> but was: <COMPILATION_ERROR>` |
| only the first choice kept | choices: `expected: <OK> but was: <INTERNAL_ERROR>` |
| callback choices not checked for a clash | enum clash: `expected: <COMPILATION_ERROR> but was: <OK>` |
| limit raised to 5 | five arguments: `expected: <COMPILATION_ERROR> but was: <INTERNAL_ERROR>` |
| `Unit` check skipped | returns a value: `expected: <COMPILATION_ERROR> but was: <OK>` |
| nullability check dropped | nullable argument: `expected: <COMPILATION_ERROR> but was: <OK>` |
| any function type accepted | function types: none of the five was refused as unsupported |
| `ByteArray` mapped for values too | byte array value: `expected: <COMPILATION_ERROR> but was: <INTERNAL_ERROR>` |

## Searched

No existing compiler test, fixture or `gradle-plugin` test expects a callback parameter to fail.

## Skipped

Device checks. There is no device or emulator, and the change is in the compiler only. `functionalTest` is left out by the full check in `common.md`.

## Noticed and not changed

- Gradle could not resolve the Kotlin 2.4.21 build plugins through the Gradle plugin portal, which redirects to Maven Central. An init script outside the repository that tries `maven-central.storage-download.googleapis.com` first fixed it.
- A nullable argument, an empty enum and a nested list in a callback all get the same message with the argument's position. It does not say which of them it was.

## Open questions

- The brief says to take the limit of 4 from `CatalogLimits.MAX_CALLBACK_ARGUMENTS`. That constant is `internal` in `catalog-model`, so the compiler plugin cannot read it. The choice that changes less was taken: a private constant of 4 in `CallbackParameterMapper`. The other way is to make the constant public, which is a public API change. If the model's limit changes, this copy must change too.
