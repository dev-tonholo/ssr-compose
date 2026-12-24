Crew role: worker · Dispatched by: engineering-manager · Item: #69 (checker part of T064, with the matching tests of T060 / #65)

# Goal and why

An app that marks a composable with a callback, such as `onPayClick: () -> Unit`, fails to build today. After this brief the consumer checker describes it as a `callback` in the catalog. Every callback task of user story 3 needs such a catalog.

# Size and reason

Medium, about 400 changed lines, most of them compile tests. One new case in the mapper, and choices become a list.

# Skills

`build-and-verify`.

# Facts and decisions

Base: the last commit of `feat/81/slot-arguments-in-catalog`, which you made just before from the brief `81-slot-arguments-in-catalog.md`. Branch: `feat/69/describe-callbacks`. That commit already lets `ParameterMappingResult.Supported` hold a list of choices and checks all of them for a clash. So the first commit named under "Done" is not needed, and where the text below speaks of one `choice`, read `choices`.

`catalog-model/src/main/kotlin/dev/tonholo/ssrcompose/catalog/model/Parameter.kt:33-45` already has:

```kotlin
/** A callback that carries up to four arguments and returns nothing. */
public data class Callback(
    override val name: String,
    public val arguments: List<ValueKind> = emptyList(),
    override val required: Boolean,
) : Parameter
```

It throws above `CatalogLimits.MAX_CALLBACK_ARGUMENTS`. The catalog files already read and write it (`catalog-model/.../bundle/mapping/ParameterMapping.kt:22`), so `FragmentWriter` needs no change.

`contracts/catalog-bundle.md:82`: `callback`, `arguments` (optional), "up to four kinds written as objects, or `bytes`", comes from "`() -> Unit`, `(A) -> Unit`, `(A, B) -> Unit` and so on". Line 89: "`bytes` is allowed only as a callback argument." Line 91: "A callback has no result. A callback with more than four arguments is a build error in the app."

`compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/consumer/ParameterKindMapper.kt`: `map` returns `Skipped` for `Modifier`, a `Slot` when `SlotParameterMapper.isSlot`, else a value. A function type falls to "its type is not a supported value, choice, list or composable slot". `ParameterMappingResult.Supported` holds one `choice: ChoiceList?`. `MarkedComposables.kt` collects it in `describe` (`choices = mapped.mapNotNull { it.choice }`) and checks two enums of one name in `conflictingChoiceErrorOrNull`.

`renderer/fir/RendererDeclarationGenerator.kt:78-83` creates a renderer only when every parameter is a `String`. So a component with a callback gets none. That stays.

Rules:

- A callback is a parameter whose expanded type is `kotlin.Function0` to `Function4`, not nullable, returning `Unit`, without `@Composable` and without a receiver or context parameter. A type alias of such a type counts.
- `required` is true when the parameter has no default, as for the other kinds. `hasDefault` already covers `expect` and `actual`.
- An argument maps like a value parameter: text, whole, decimal, flag, choice, or a list of one of them. `ByteArray` maps to `ValueKind.Bytes`, only here. A nullable argument type fails.
- Five or more arguments fail at the parameter with "a callback has at most 4 arguments". Take the 4 from `CatalogLimits.MAX_CALLBACK_ARGUMENTS`.
- A result other than `Unit` fails at the parameter with "a callback returns nothing".
- A nullable function type, a suspend function, a function type with a receiver, and a `@Composable` function type that is not a slot keep failing with the reason they give today.
- An argument of a type the catalog cannot describe fails at the parameter and the reason names the argument's position, from 1.
- Two different enums with one name must fail also when one of them is a callback argument.

# Files to change

All under `compiler-plugin/src/`:

- change `main/kotlin/dev/tonholo/ssrcompose/compiler/consumer/ParameterKindMapper.kt`
- change `main/kotlin/dev/tonholo/ssrcompose/compiler/consumer/MarkedComposables.kt`
- add, if the mapper gets too large for detekt, `main/kotlin/dev/tonholo/ssrcompose/compiler/consumer/CallbackParameterMapper.kt`
- add `test/kotlin/dev/tonholo/ssrcompose/compiler/consumer/CallbackKindsTest.kt`, with sources inline through `CompileTestSupport.compileSource`, or `*.fixture.kt` files in `test/resources/fixtures/`

# Exact text or example

`fun Card(onPick: (Style, Int, ByteArray) -> Unit, onClose: () -> Unit = {})` with `enum class Style { a, b }` gives:

```kotlin
Parameter.Callback(name = "onPick", arguments = listOf(ValueKind.Choice(listName = "Style"), ValueKind.Whole, ValueKind.Bytes), required = true)
Parameter.Callback(name = "onClose", required = false)
```

and the fragment's choices hold `Style`. `ConsumerParameterErrorsTest.kt` shows how to compile and read errors and fragments (`FragmentsFolder`, `errorLines`).

# Tests

| Test | Break that must make it fail |
|---|---|
| `given callbacks of none to four arguments, when compiled, then each is described with its kinds` | map only `Function0` |
| `given a callback with a default, when compiled, then it is not required` | set `required = true` |
| `given a callback with a byte array, when compiled, then the argument is bytes` | drop the `ByteArray` case |
| `given callbacks with choices, when compiled, then the fragment holds each choice list` | keep only the first choice |
| `given two enums of one name in callback arguments, when compiled, then it fails` | do not check callback choices |
| `given a callback with five arguments, when compiled, then it fails at the parameter` | raise the limit |
| `given a callback that returns a value, when compiled, then it fails at the parameter` | skip the `Unit` check |
| `given a callback with a nullable argument, when compiled, then it fails at the parameter` | drop the nullability check |
| `given nullable, suspend, receiver and composable function types, when compiled, then each fails` | accept any function type |
| `given a byte array as a value parameter, when compiled, then it fails at the parameter` | map `ByteArray` for values too |

The last row passes today. Show it failing under its break.

# Commands

From the repository root, after the two exports of `common.md`:

```
./gradlew :compiler-plugin:test
./gradlew :compiler-plugin:detekt
./gradlew build -x functionalTest --continue --configuration-cache
python3 .ai/scripts/check-links.py
python3 .ai/scripts/sync-agents.py --check
```

# Done

One or two commits, each green alone: `refactor(compiler): collect several choice lists per parameter` and `feat(compiler): describe callback parameters in the catalog`. The full check passes, except the one test `common.md` names.

# What could go stale

- `contracts/consumer-api.md:25`: replace "Callback parameters are not built yet (T064), so marking `PaymentSection` above fails the build today." with "A callback is a function type of none to four arguments that returns `Unit` and is not nullable."
- `tasks.md`, T064: say the checker is done, the fragment writer needed no change, and the renderers are left. Do not tick it.
- Search the compiler tests and fixtures for a function-type parameter that a test expects to fail, and the `gradle-plugin` functional tests for the same.
- A server that names a bridge for a component with an optional callback now gets the bridge's compile error (`BridgeCatalogRefusalTest`) where the app failed before. That is expected. Do not change the producer side.

# Out of scope

Everything under `compiler/producer/` (#52 is changing it), renderers (#59), `Callback` and `ConsumerComponent`, `placed.callback`.

# When stuck

If FIR does not let you tell a receiver or a suspend function type apart, report what you found and keep those two failing.

# Report

As `common.md` says. Report branch: `crew/report-69-describe-callbacks`.
