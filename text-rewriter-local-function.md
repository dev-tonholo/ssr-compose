Crew role: worker · Dispatched by: engineering-manager · Item: #35 (the compiler plugin stops on a local function)

# Goal and why

A server module that applies the Gradle plugin with `producer { }` may fail to compile when a function calls a function that is declared inside another function. Another worker saw it while writing a test: the compiler stopped with `IrFunctionImpl ... has no callableId` at `TextCallRewriter.visitCall`. Local functions are normal Kotlin, so this can stop any server developer. First prove it, then fix it.

# Size

Small in code, medium in care: every call in every server module goes through this place.

# Skills

`build-and-verify` before the first Gradle command.

# Base

`main` at `0704249c`. Your branch: `fix/35/text-rewrite-local-calls`.

# Facts

- `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/producer/text/TextCallRewriter.kt:38`: `visitCall` compares `call.symbol.owner.callableId` with `ProducerNames.basicText` for every call. It is the only place in the plugin's IR code that reads a `callableId`.
- The rewrite exists because foundation's `BasicText` must become `ScaledBasicText` in server code (`docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md`).
- Tests: `compiler-plugin/src/test/kotlin/dev/tonholo/ssrcompose/compiler/producer/TextRewriteTest.kt`, `TextRewriteModesTest.kt`, `TextRewritePluginOrderTest.kt` and `UnsupportedTextOverloadTest.kt`. They compile a small source with both plugins and run it.

# Tests first

One source for each shape below, compiled in `producer` mode. See which ones fail on the base, and write down the message of each:

1. a function that calls a local function
2. a composable that calls a local composable, which calls `BasicText`
3. a local function that calls itself
4. a method of a local class, and a method of an anonymous object
5. a local function with the name `BasicText` and the same parameters
6. a method named `BasicText` in a class of the server's own code

For 2, also run the result as `TextRewriteTest` does: the text inside the local composable must be rewritten. For 5 and 6, the call must stay as it is.

Keep the tests that failed on the base, the one for 2, and one that shows that a function of the same name is left alone. Do not keep tests that repeat each other.

# What to change

Only the way the call is recognised. A callee that is not a top-level function can never be foundation's `BasicText`, so it must be left alone without asking for an id it does not have. Look at what the Kotlin version of this repository offers in `org.jetbrains.kotlin.ir.util` before you write anything of your own. Then search the rest of `compiler-plugin/src/main` for other code that would stop on a local declaration in the same way, in FIR and in IR, and test what you suspect. Fix what you prove, in its own commit.

The check runs for every call of a module, so it must not get slower. `PluginStepScaleTest` and `LargeModuleScaleTest` show how the module measures this.

# Commands

- `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` while you work
- the full check of `common.md`, once, on the last code commit

# Commit message

`fix(compiler-plugin): compile server code that calls a local function`

# Out of scope

The Gradle plugin, the samples, new overloads of `BasicText`.

# When stuck

If you cannot make it fail on the base in any shape, stop, and report the sources you tried and the Kotlin version. Do not change code for a fault that you did not see.
