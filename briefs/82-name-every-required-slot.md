Crew role: worker · Dispatched by: engineering-manager · Item: #82

# Goal and why

A server developer who places a component with several required slots that pass arguments must learn all of them from one compile error. Today the error names only the first. A test must also pin that a slot which accepts only server content can be filled.

This is the part of T076 and T071 that does not touch the files of #52.

# Size and reason

Small, about 100 changed lines.

# Skills

`build-and-verify`.

# Facts and decisions

Base: `main` at `fb75ea90`. Branch: `fix/82/name-every-required-slot`. `P` below is `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/producer`.

- `P/UnplaceableComponent.kt:7-14`:

```kotlin
fun messageOf(component: BridgeComponent): String? =
    component.parameters.firstOrNull { it.isRequiredSlotWithArguments() }?.let { slot ->
        "The composable '${component.name}' cannot be placed from the server: its required slot " +
            "'${slot.name}' receives arguments, and slots with arguments are not supported yet."
    }

private fun BridgeParameter.isRequiredSlotWithArguments(): Boolean =
    isRequired && kind == BridgeParameterKind.SlotOfText
```

- `P/BridgeComponent.kt:4-21`: `BridgeComponent(name, parameters)`, `BridgeParameter(name, kind, isRequired)`, kinds `Text`, `ActionOfText`, `Slot`, `SlotOfText`.
- T076 in `tasks.md:264`: "name every required slot with arguments". `research.md:227` records that only the first is named.
- `P/BridgeParameterMapping.kt:15-19` ignores `accepts`, so a required slot that accepts only producer content gets a plain composable parameter today. FR-036 (`spec.md:265`) says it can be filled.
- With one slot the message stays exactly as it is: `compiler-plugin/src/test/.../compiler/testing/UnplaceableExpectation.kt` pins it.

# Files to change

- `P/UnplaceableComponent.kt`
- New `compiler-plugin/src/test/kotlin/dev/tonholo/ssrcompose/compiler/producer/UnplaceableMessageTest.kt`
- New `compiler-plugin/src/test/kotlin/dev/tonholo/ssrcompose/compiler/producer/BridgeSlotsTest.kt`
- `specs/001-consumer-catalog-bridge/research.md` (line 227)
- `specs/001-consumer-catalog-bridge/contracts/producer-api.md` (line 99)

# Exact text or example

Three required slots `header`, `body`, `footer` of kind `SlotOfText`, plus one optional `SlotOfText` called `extra`, in a component `Sheet`:

`The composable 'Sheet' cannot be placed from the server: its required slots 'header', 'body' and 'footer' receive arguments, and slots with arguments are not supported yet.`

Two slots read `'header' and 'body'`. Names keep the order of the parameters.

For `BridgeSlotsTest`, hold a catalog made with `TestCatalogs.catalogOf` with a component `Panel` that has `Parameter.Slot(name = "content", accepts = SlotAccepts.Producer, required = true)`. Compile with `CompileTestSupport.compileSource` and `ProducerTestOptions.producerOptions`, as `UnplaceableComponentTest.kt` sets up its options. The source is a `@Composable` function that calls `Panel(content = {})` from the bridge package.

| Test name | Break that must make it fail |
|---|---|
| `given several required slots with arguments, when described, then the error names each of them` | name only the first slot again |
| `given a required slot for producer content, when a screen fills it, then it compiles` | in `BridgeParameterMapping.kt`, return `null` for a slot with `accepts == SlotAccepts.Producer` |

The second test passes before any change to product code. Show that its break makes it fail, then undo the break.

# Commands

From the repository root.

- `./gradlew :compiler-plugin:test --tests '*UnplaceableMessageTest' --tests '*BridgeSlotsTest' --configuration-cache`
- `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` before each commit
- `python3 .ai/scripts/check-links.py`

# Done

- Commit 1: `test(compiler-plugin): place a slot that accepts only producer content`.
- Commit 2: `fix(compiler-plugin): name every required slot that receives arguments`, with the two documents.
- `UnplaceableComponentTest` and `UnplaceableBridgeRunTimeTest` pass unchanged.

# What could go stale

- `research.md:227`: replace "A component with two required slots with arguments names only the first. T076 does both." with "A component with several required slots with arguments names each of them. T076 still has to skip the parameter of an optional one."
- `producer-api.md:99`: "a compile error that names the component and the slot" becomes "a compile error that names the component and each such slot".
- Do not edit `tasks.md`. T071 and T076 stay open.

# Out of scope

Every other file of `P`. #52 is changing the bridge generators and the parameter mapping. Optional slots with arguments and other argument shapes wait for it.

# When stuck

If a catalog with these slots cannot be compiled by the test helpers, keep the unit test, and report the compiler message.

# Report

As `common.md` says. Verdict: DONE, PARTLY DONE or BLOCKED.
