Crew role: worker · Dispatched by: engineering-manager · Item: #81

# Goal and why

An app developer marks a composable whose slot passes values to its content, such as `content: @Composable (String) -> Unit`. Today the app build fails at that parameter. It must build, and the catalog must record the slot with its `arguments`. The server side needs this to tell which components it can place.

This is the first half of T075. Slot renderers are not part of it: they wait for T055 (#59).

# Size and reason

Medium, about 300 changed lines. Three files of one checker, one new test file and its fixtures.

# Skills

`build-and-verify`, `system-architecture` (the catalog model is a shared contract).

# Facts and decisions

Base: `main` at `fb75ea90`. Branch: `feat/81/slot-arguments-in-catalog`. `C` below is `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/consumer`.

- The contract (`specs/001-consumer-catalog-bridge/contracts/catalog-bundle.md:83`): "`slot` | `accepts`: `any`, `consumer` or `producer`. `arguments` (optional): value kinds, written as objects, that the component passes to the content | `@Composable () -> Unit`, `@Composable (A, B) -> Unit`".
- `catalog-bundle.md:89`: "`bytes` is allowed only as a callback argument."
- The model already holds it (`catalog-model/src/main/kotlin/dev/tonholo/ssrcompose/catalog/model/Parameter.kt:48-59`): `Parameter.Slot(name, accepts = SlotAccepts.Any, arguments: List<ValueKind> = emptyList(), required)`. It refuses `ValueKind.Bytes`.
- Reading and writing `arguments` is built (`catalog/bundle/mapping/ParameterMapping.kt:28-34,65-73`, `catalog/index/binary/ComponentBodyWriter.kt:29-33`). Do not change `catalog-model`.
- A fragment fails when a parameter names a choice list that is not in its `choices` (`catalog/fragment/CatalogFragment.kt:116-124`). So every enum passed by a slot must reach `choices`.
- `C/slot/SlotParameterMapper.kt:27-33`: `isSlot` is true for a non null composable function type with one type argument, which is `Unit`. `:59-63` is `isUnitFunction0`. `:65-83` reads annotations through type aliases.
- `C/ParameterKindMapper.kt:21` `Supported(val parameter: Parameter, val choice: ChoiceList? = null)`. `:53-60` maps a slot. `:81-91` `valueKindOf` maps one type to a kind, lists and enums included. `:93-101` rejects a nullable or nested list element and expands type aliases of the element.
- `C/MarkedComposables.kt:112` collects `mapped.mapNotNull { it.choice }`. `:199-207` and `:209-226` report two different enums with one name, through `seenChoices`.
- `ParameterKindMapper.map` of a slot runs for errors (`MarkedComposables.kt:192`) and for the description (`:104`).

Decisions:

- A slot is a non null `@Composable` function type that returns `Unit` and has no receiver and no context parameter. It may have any number of parameters. The contract names no limit.
- A receiver type such as `String.() -> Unit` or `ColumnScope.() -> Unit` stays unsupported. Its receiver is one of the type arguments, so check for it first. Without the check `String.() -> Unit` would be described as a slot with one text argument.
- Each parameter of the slot type must be a value kind that a value parameter can have, and not nullable. A type alias is expanded first. A parameter of a slot type that is not one gives: `its slot passes a type that is not text, a whole number, a decimal number, a flag, a choice or a list, or is nullable`.
- A nullable slot stays unsupported, as `SlotNullable.fixture.kt` pins.
- `Supported` carries `choices: List<ChoiceList>` in place of `choice`. The clash check runs over every entry, also two entries of one slot.

# Files to change

- `C/slot/SlotParameterMapper.kt`
- `C/ParameterKindMapper.kt`
- `C/MarkedComposables.kt`
- New `compiler-plugin/src/test/kotlin/dev/tonholo/ssrcompose/compiler/consumer/SlotKindsTest.kt`
- New fixtures under `compiler-plugin/src/test/resources/fixtures/`, named `SlotKinds*.fixture.kt`

# Exact text or example

Input, in package `fixtures.consumer`:

```kotlin
enum class Tone { Calm, Loud }

@ConsumerComposable
@Composable
fun Picker(
    methodPicker: @Composable (String, Tone) -> Unit,
    totals: @ConsumerComposable @Composable (List<Long>) -> Unit = {},
) {
}
```

Fragment: `choices = [ChoiceList("Tone", ["Calm", "Loud"])]`, and the parameters `Slot("methodPicker", Any, [Text, Choice("Tone")], required = true)` and `Slot("totals", Consumer, [ListOf(Whole)], required = false)`.

Copy the compile and read helpers of `SlotAnnotationTest.kt:187-199`.

| Test name | Break that must make it fail |
|---|---|
| `given a slot that passes values, when compiled, then the fragment records its arguments in order` | pass `emptyList()` as `arguments` in `toSlot` |
| `given a slot that passes an enum, when compiled, then the fragment lists that choice` | give no `choices` for a slot |
| `given a slot with a receiver, when compiled, then it fails at the parameter as unsupported` (use `String.() -> Unit`) | remove the receiver check |
| `given a slot that passes a nullable value, when compiled, then it fails at the parameter` | remove the nullable check |
| `given a slot with arguments and both annotations, when compiled, then it fails naming both` | make `hasConflictingAnnotations` true only for a slot with no arguments |
| `given two slot enums of one name that differ, when compiled, then it fails naming the choice list` | run the clash check on the first choice of a parameter only |

Errors are asserted with the file, line and column, as `SlotAnnotationTest.kt:18-19` does.

# Commands

From the repository root. Run each yourself.

- `./gradlew :compiler-plugin:test --tests '*SlotKindsTest' --configuration-cache` : red before the change, then exit 0.
- `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` : exit 0 before each commit.
- The full check of `common.md` once, on the last commit.

# Done

- The six tests fail without their code and pass with it. Report each assertion.
- Every test that existed still passes, `SlotAnnotationTest` among them.
- One commit: `feat(compiler-plugin): describe the values a slot passes to its content`.

# What could go stale

- `specs/001-consumer-catalog-bridge/design/R7-consumer-renderers.md:21` says which parameters get renderers. Renderers do not change, so it stays right. Check it.
- `consumer-api.md:25` says a parameter must be a kind the catalog can describe. It stays right.
- A server that names such a component now meets the refusal of `producer-api.md:98-99` (optional slot with arguments, or other shapes, get no bridge yet). That is expected. Do not change the bridge.
- Do not edit `tasks.md`. T075 stays open.

# Out of scope

The renderer generators, `compiler/producer/` (being changed for #52), `catalog-model`, nullable slots, `ImmutableList`, callbacks.

# When stuck

If the receiver or context parameter check has no API in the compiler version of the build, stop on that case, keep the rest, and write it in the report with the type you saw.

# Report

As `common.md` says. Verdict: DONE, PARTLY DONE or BLOCKED.
