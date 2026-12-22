# Run report: text-rewriter-local-function (#35)

## Result

The fault is real and fixed. In `producer` and `check` mode, the compiler stopped on any call to a local function, to a method of a local class or to a method of an anonymous object. `consumer` mode was not affected. Kotlin 2.5.0.

## Commits

Branch `fix/35/text-rewrite-local-calls`, on `0704249c`. Last code commit: `906356e`.

- `bb78308` `fix(compiler-plugin): compile server code that calls a local function`
- `906356e` `test(compiler-plugin): keep a server's own top-level BasicText as it is`

`bb78308` came from an earlier run that stopped at a usage limit. I read its whole difference against the brief and ran it again. Its code stays as it was. I added one test in `906356e` and renamed its test file to `TextRewriteCalleeTest`, because the file now covers more than local declarations.

## What was done

`TextCallRewriter` no longer asks the callee for its `callableId`. It uses `isTopLevelInPackage` from `org.jetbrains.kotlin.ir.util`, with the name and package of `ProducerNames.basicText`.

The check must not get slower. In the bytecode of Kotlin 2.5.0, `isTopLevelInPackage` compares the name first and reads the parent's name only when the name matches. So a call to any other name costs one string comparison, and no id is built. I did not time it separately. `PluginStepScaleTest` and `LargeModuleScaleTest` ran in the module tests and passed.

## Shapes on the base main code

The main code of `0704249c`, one source for each shape, compiled with no catalog (producer), with a catalog, in check mode and in consumer mode, by a temporary test that was not committed.

| Shape | producer, with catalog, check | consumer |
|---|---|---|
| 1 function calls a local function | crash | OK |
| 2 local composable that calls `BasicText` | crash | OK |
| 3 local function that calls itself | crash | OK |
| 4a method of a local class | crash | OK |
| 4b method of an anonymous object | crash | OK |
| 5 local function named `BasicText` | crash | OK |
| 6 method named `BasicText` in a server class | OK | OK |

With the fix, every shape compiles in all four modes.

## Red output on the base

Message, the same for shapes 1 to 5 except for the object hash:

```
e: org.jetbrains.kotlin.fir.pipeline.IrGenerationExtensionException: org.jetbrains.kotlin.ir.declarations.impl.IrFunctionImpl@594e64be has no callableId
    Caused by: java.lang.IllegalStateException: org.jetbrains.kotlin.ir.declarations.impl.IrFunctionImpl@594e64be has no callableId
	at dev.tonholo.ssrcompose.compiler.producer.text.TextCallRewriter.visitCall(TextCallRewriter.kt:38)
```

Kept tests on the base main code. Each failed with `expected: <OK> but was: <INTERNAL_ERROR>`:

- `TextRewriteCalleeTest`: the local class method and the local `BasicText` function
- `TextRewriteTest`: all 11 tests. They share one runner source, and the new local composable in it stops the whole compilation.

The top-level `BasicText` test is new in this run. It guards the new package comparison, and its red run is break D.

## Breaks

Each break was made in `TextCallRewriter.kt` and undone afterwards.

| Break | Test that failed | Assertion |
|---|---|---|
| A: compare only the name | local `BasicText` is left alone | `expected: <OK> but was: <INTERNAL_ERROR>` |
| B: do not visit named local functions | call inside a local composable | `expected: <[16.0, 24.0]> but was: <[null, null]>` |
| C: read `callableId` again for class members | method of a local class | `expected: <OK> but was: <INTERNAL_ERROR>` |
| D: any package, not only foundation's | server's own top-level `BasicText` | `expected: <OK> but was: <INTERNAL_ERROR>` |

Break B also failed the function reference test (`expected: <[14.0]> but was: <[null]>`), because the reference creates a local adapter function.

Before the new test existed, break D passed all 285 tests of the module.

## Other places that could stop on a local declaration

I read the rest of `compiler-plugin/src/main`. No other code asks an IR callee for an id. The other IR read, `classId` in `RendererBodyGenerator`, is nullable and only sees parameters of top-level functions. I also compiled, in all four modes, a local class and a local composable inside a composable, a local function with a local class parameter, and `@ConsumerComposable` on a local function and on a method of a local class. Nothing else crashed. The last one gives the expected "is not a top-level function" error in consumer mode. No second fix was needed.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :compiler-plugin:test --tests ... --configuration-cache` on the base main code | 1, as expected |
| the same with the fix | 0 |
| the same under each of breaks A to D | 1 |
| `./gradlew :compiler-plugin:test --configuration-cache` under break D, before the new test | 0 |
| `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` | 0, 286 tests |
| the same on `bb78308` alone, in a separate worktree | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `906356e` | 1, only the known failure below |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Skipped

No device or emulator checks. The change is in the compiler and needs none. Functional tests are left out of the full check, as the rules say.

The one failure of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". It fails because the run is root.

## Noticed and not changed

- In Kotlin 2.5.0, `isTopLevelInPackage` compares the parent's qualified name with the package. It does not check that the parent is a file. A local or member `BasicText` whose parent's qualified name is exactly `androidx.compose.foundation.text` would still match. That needs server code inside the `androidx.compose.foundation` package, so I left the library function as the brief asks.
- `main` has moved to `51f0fcb` since the base. None of the new commits touches `compiler-plugin`.

## Open questions

None.
