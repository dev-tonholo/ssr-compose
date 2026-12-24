# Report: #82, optional slot with values

Verdict: DONE

Work branch: `feat/82/optional-slot-with-values`, from `b9eaa4677082ce5a68320fbf16d16bafac973672`. Last code commit: `b482285`.

## What changed

- `feat(compiler-plugin): leave out an optional slot that passes values`. The mapping now answers made, skipped or refused (`ParameterMapping` in `BridgeParameterMapping.kt`, the only place that decides). The parameter limit counts the parameters the function really has.
- `feat(compiler-plugin): explain every required slot that passes values`. A required slot with up to 22 texts, numbers, flags or lists of these gets its bridge function, so every call gets the existing error. `SlotOfText` is now `SlotWithArguments`.
- Documents: `research.md` R8b, `producer-api.md` and `limitations.md`. `tasks.md` is untouched.
- Existing tests: `optionalRow` and `wholeRow` left the refused list of `BridgeCatalogRefusalTest`, because both shapes are now supported. `UnplaceableMessageTest` only builds the renamed kind. `UnplaceableComponentTest` and `UnplaceableBridgeRunTimeTest` are unchanged and pass.

## The consumer side

The plugin creates a renderer only for a marked composable whose parameters are all `String` (`canGenerateRenderer` in `consumer/renderer/fir/RendererDeclarationGenerator.kt`). A composable with any slot, with or without a default, gets no created renderer. So today nothing created by the plugin runs for such a component, and the question of the app's default does not arise: the app needs its own renderer. I read the code and did not run this. Whoever extends the created renderer must note that it passes every parameter (`ir/RendererBodyGenerator.kt`), so it would not use a default as it is written now.

## Commands

Every Gradle command ran with `-I <init script outside the repository>`, which puts the Google mirror of Maven Central first. Without it, `build-logic` did not resolve from this machine.

| Command | Exit |
|---|---|
| `:compiler-plugin:test --tests '*BridgeSlotsTest'`, before the first change | 1 (red) |
| `:compiler-plugin:test :compiler-plugin:detekt`, first try of commit 1 | 1 (detekt `ReturnCount`, and the old `optionalRow` refusal case) |
| `:compiler-plugin:test :compiler-plugin:detekt`, commit 1 | 0 |
| `:compiler-plugin:test --tests '*BridgeSlotsTest' --tests '*BridgeCatalogRefusalTest'`, before the second change | 1 (red) |
| `:compiler-plugin:test :compiler-plugin:detekt`, commit 2 | 0 |
| `build -x functionalTest --continue --configuration-cache`, last commit | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (root user) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Red output

Before the first change, `5 tests completed, 4 failed`, each an `AssertionFailedError` in `BridgeSlotsTest`: "it compiles", "there is no such parameter", "the server sends no slot for it" and "do not count for the parameter limit". The component was refused as a whole.

Before the second change, `22 tests completed, 2 failed`:

- "passes two values": `expected: <1> but was: <5>` error lines.
- "22 arguments": `expected: <1> but was: <25>` error lines.

"passes a choice" and "23 arguments" check behavior that did not change, so they had no red run first. Their red run is the break below.

## Breaks, each undone with the reverse edit

| Break | Test that failed | Assertion |
|---|---|---|
| Refuse an optional slot with arguments | it compiles | `expected: <OK> but was: <COMPILATION_ERROR>` |
| Create the optional parameter | there is no such parameter | `expected: <COMPILATION_ERROR> but was: <OK>` |
| Put `header` into the map of slots | the server sends no slot for it | `expected: <[content]> but was: <[content, header]>` |
| Count every catalog parameter | do not count for the parameter limit | `expected: <OK> but was: <COMPILATION_ERROR>` |
| Support one text only | passes two values | `expected: <1> but was: <5>` |
| Limit of 21 arguments | 22 arguments | `expected: <1> but was: <25>` |
| Build a type for a choice | passes a choice | the refusal text was not in the messages |
| Limit of 23 arguments | 23 arguments | the refusal text was not in the messages |

The first limit-of-23 break passed against a case in the refused list of `BridgeCatalogRefusalTest`, which only checks that both names are in the messages. I replaced that case with the test that checks the refusal text.

## Skipped

- `:gradle-plugin:functionalTest`: `git grep Slot gradle-plugin/src` finds nothing.
- Device steps: there is no device or emulator.

## Noticed and not changed

- `BridgeCatalogRefusalTest` cases check only the names, so they cannot tell a refusal from the "cannot be placed" error.
- `docs/limitations.md`, "Parameter kinds", says a bridge takes "slots without arguments" and that other parameters fail the build. That stays true for the call, although a required slot with values now has a bridge function.

## Open questions

None.
