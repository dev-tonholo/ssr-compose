Crew role: worker · Dispatched by: engineering-manager · Item: #82, optional slot with values

# Goal and why

An app component can have an optional slot that passes values to its content. The server cannot fill such a slot yet, but it must be able to place the component: the bridge function has no parameter for the slot, and the app uses its own default. Today such a component gets no bridge at all, so one optional slot takes a whole component away from the server developer.

A component with a required slot of this kind cannot be placed. Today the clear error for it exists only when the slot passes one text. It must come for the other values too.

# Size and reason

Medium, about 300 changed lines. Two compiler phases must agree on which parameters exist.

# Skills

`build-and-verify`, and `system-architecture` before you judge a boundary.

# Facts and decisions

Base: `feat/69/describe-callbacks` at `adddc738681e4df8a354054f2c23b91be76b007e`. Branch: `feat/82/optional-slot-with-values`. `P` is `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/producer`.

- The rule is `specs/001-consumer-catalog-bridge/research.md`, section R8b: "An optional one gets no bridge parameter. A component with a required one cannot be placed: its bridge function is created so the name resolves, every call and every reference to it is a compile error that names the composable and each such slot".
- `P/BridgeParameterMapping.kt`: `Parameter.bridgeKind()` gives `Slot` for a slot with no arguments, `SlotOfText` for a required slot with one text, and null for the rest.
- `P/NamedBridgeComponents.kt`: `unsupportedParameters` refuses a component when `toBridgeParameter()` is null for any parameter, with the text "The composable 'X' cannot get a bridge: its parameter 'y' ... is not supported yet." `bridgeComponent` drops null parameters with `mapNotNull`. So "skipped on purpose" and "not supported" must become two different answers of the mapping. Do not tell them apart in two places.
- `P/fir/BridgeDeclarationGenerator.kt`, `coneType()`: `SlotOfText` becomes `ComposableFunction1<String, Unit>`. `P/ProducerNames.kt:18-19` has the names `ComposableFunction0` and `ComposableFunction1`.
- `P/ir/BridgeBodyGenerator.kt`: a component with a message of `UnplaceableComponent.messageOf` gets the body `error(message)`. It takes the parameters from the same `BridgeComponent`, so a skipped slot needs no code there.
- `P/UnplaceableComponent.kt`: `isRequiredSlotWithArguments()` asks for the kind `SlotOfText`.
- `BridgeValueType` has text, whole number, decimal number and flag. `dataType(...)` in `BridgeDeclarationGenerator.kt` already builds the type of a value and of a list of values. A required slot with these arguments, in any number up to 22, gets its bridge function with the type built from them. `ComposableFunction22` is the last class of that kind in Compose. A slot with a choice, bytes or more than 22 arguments stays refused as today when it is required.
- An optional slot is skipped whatever its arguments are, choices among them, since no type is built for it.
- Two things count the parameters of a component: `BridgeLimits.parameterRefusal` gets `descriptor.parameters.size`. It protects the size of the created function, so it must count the parameters the function really has.
- The consumer side is not part of this task. Read `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/consumer/renderer/` and the renderer tests once, and write into the report what the created renderer of the app does with an optional slot that passes values when the server sends nothing for it: does the app's default run?

# Files to change

- `P/BridgeComponent.kt`, `P/BridgeParameterMapping.kt`, `P/NamedBridgeComponents.kt`, `P/UnplaceableComponent.kt`, `P/ProducerNames.kt`, `P/fir/BridgeDeclarationGenerator.kt`, and each `when` over `BridgeParameterKind` that no longer compiles.
- Tests: `compiler-plugin/src/test/kotlin/dev/tonholo/ssrcompose/compiler/producer/BridgeSlotsTest.kt`, `UnplaceableMessageTest.kt`, and `UnplaceableComponentTest.kt` or `BridgeCatalogRefusalTest.kt` where the case belongs. Use `TestCatalogs.catalogOf` and `CompileTestSupport.compileSource` as `BridgeSlotsTest` does.
- Documents: see "What could go stale".

# Example

A catalog has `Sheet(title: text, header: optional slot that passes one text, footer: optional slot that passes one choice)`. The bridge is `Sheet(title: String)`. The call `Sheet(title = "a")` compiles. The call `Sheet(title = "a", header = {})` is the usual error of Kotlin for a parameter that does not exist.

A catalog has `Picker(row: required slot that passes a text and a whole number)`. The call `Picker(row = { name, count -> })` is the error `The composable 'Picker' cannot be placed from the server: its required slot 'row' receives arguments, and slots with arguments are not supported yet.` and no second error about types.

A catalog has `Chart(cell: required slot that passes a choice)`. It stays refused with the text of today.

# Tests, each red first

| Test name | Break that must make it fail |
|---|---|
| `given an optional slot that passes values, when a screen places the component, then it compiles` | answer "not supported" for an optional slot with arguments |
| `given an optional slot that passes values, when a screen names it, then there is no such parameter` | create the parameter |
| `given a component whose optional slot was left out, when it runs, then the server sends no slot for it` | put the slot's name into the map of slots |
| `given a required slot that passes two values, when a screen places the component, then the error names the slot` | support one text only |
| `given a required slot that passes a choice, when compiled, then the component is refused as before` | build a type for a choice |
| `given many optional slots that pass values, when compiled, then they do not count for the parameter limit` | count `descriptor.parameters.size` |

For the third test look at how `BridgeCompositionTest` runs a bridge and reads what it sent. Leave a test out only when an existing one already fails with the same break, and name that one in the report.

# Commands

From the repository root.

- `./gradlew :compiler-plugin:test --tests '*BridgeSlotsTest' --tests '*Unplaceable*' --tests '*BridgeCatalogRefusalTest' --configuration-cache` while you work
- `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` before each commit
- `./gradlew :gradle-plugin:functionalTest --configuration-cache` once, when a test there uses such a slot. Look with `git grep -n 'Slot' gradle-plugin/src`.
- the full check of `common.md` once, on the last code commit
- `python3 .ai/scripts/check-links.py`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Done

- Two or three commits. Each builds and passes its tests and detekt alone. For example `feat(compiler-plugin): leave out an optional slot that passes values` and `feat(compiler-plugin): explain every required slot that passes values`.
- `UnplaceableComponentTest` and `UnplaceableBridgeRunTimeTest` pass without a change of what they assert.
- One place in the code decides if a parameter is made, skipped or refused.

# What could go stale

- `specs/001-consumer-catalog-bridge/research.md`, R8b, last two points: "The plugin refuses an optional slot with arguments..." and "The plugin's `SlotOfText` kind is...".
- `specs/001-consumer-catalog-bridge/contracts/producer-api.md`, under "App components through the bridge": "Not built yet (T076): such a component gets no bridge." and "Its bridge function exists when the slot passes one text; other shapes get no bridge yet (T076)."
- `docs/limitations.md`: the point "Parameter kinds" and the last sentence of the point that starts with "A slot of an app component can pass".
- Do not edit `tasks.md`. T076 stays open for the choices.

# Out of scope

The consumer plugin, the runtime, choices as bridge parameters (T048), callbacks (T065, T066), filling a slot that passes values. No new diagnostic and no new text of an error.

# When stuck

Two tries on the same problem, then stop and report what you saw. If a type for a required slot cannot be built from the arguments, deliver the optional part alone and say so.

# Report

As `common.md` says, `crew/report-82-optional-slot-with-values`. Verdict: DONE, PARTLY DONE or BLOCKED.
