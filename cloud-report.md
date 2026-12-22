PASS

# Review: text-rewriter-local-function (#35)

Reviewed head `cbb283072c0ecf913976b7d397045481136c4195` against base `51f0fcbaa4dee6eb6c218308b691a65c9efca235`. Nothing critical, major or medium.

## Findings

### Nit: a `BasicText` in nested objects that spell foundation's package is now a compile error

`compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/producer/text/TextCallRewriter.kt:46`. A file in the root package with `object androidx { object compose { object foundation { object text { fun BasicText(...) } } } }` and a call to it compiles on the base. On the head, producer and check mode refuse it with "The overload 'BasicText(<this>: text, ...)' is not supported yet". The cause is that `isTopLevelInPackage` compares only the parent's qualified name. No normal server code looks like this, so it does not block. A possible fix, not tried, is to also require `isTopLevel` from `org.jetbrains.kotlin.ir.util`. The same holds for code inside the `androidx.compose.foundation` package, which the worker already noted.

### Nit: two tests of a same-named function overlap

`compiler-plugin/src/test/kotlin/dev/tonholo/ssrcompose/compiler/producer/TextRewriteCalleeTest.kt:31` and `:49`. The natural break, comparing only the name, fails both. The local one fails alone only under a break that special-cases local functions (break C below). The item brief asks for that shape, so keeping it is fine.

## The points to look at first

1. No normal server code is wrongly rewritten or missed. The only difference I found is the first nit.
2. Every earlier rewrite stays. I compiled one source on base and head with both `BasicText` overloads (all arguments, defaults, named), an import alias, a lambda, an app component's slot, an `inline` function, function references with and without the alias, a getter, a stored lambda, class, companion, object and interface methods, an extension function and an anonymous composable. The 19 class files are byte for byte the same (`diff -rq`, exit 0). No call to foundation's `BasicText` is left: 22 calls to `ScaledBasicText` with a catalog, 21 without, where the slot case is left out.
3. I compiled and ran a small source per shape, on base and head, in producer mode with and without a catalog, in check mode and in consumer mode. On the head every shape compiles and runs in all modes, except the contrived one of the first nit. On the base, producer and check mode stopped with "has no callableId" for more shapes than the brief lists: a local delegated property (`val x by lazy`, and `var` with `Delegates.observable`), a local class constructor, a local `suspend` function, local extension, operator, infix, `tailrec` and generic functions, and enum entry, getter, default argument and property initializer code that declares a local function. The head fixes them all. An anonymous function and a lambda in a local value already compiled on the base. The pull request text could say that local delegated properties failed too.
4. I agree that the check is not slower. In the bytecode of Kotlin 2.5.0, `isTopLevelInPackage` compares the name string first and returns for any other name. It reads the parent's qualified name only for a function named `BasicText`. The old `callableId` built an id for every call.
5. Each new test fails under a break, see below. The overlap is the second nit.

## Breaks

Each in `TextCallRewriter.kt`, with `./gradlew :compiler-plugin:test`, then restored.

| Break | Exit | Failed tests | Assertion |
|---|---|---|---|
| A: compare only the name | 1 | local `BasicText`, server's top-level `BasicText` | `expected: <OK> but was: <INTERNAL_ERROR>` |
| B: read `callableId` again | 1 | local `BasicText`, local class method, all 11 of `TextRewriteTest`, check mode test | the same |
| C: also rewrite a local function by name | 1 | local `BasicText` only | the same |
| D: also rewrite a top-level function of any package | 1 | server's top-level `BasicText` only | the same |
| E: do not visit the local composable | 1 | call inside a local composable | `expected: <[16.0, 24.0]> but was: <[null, null]>` |

## The checks of the brief

1. Every line of the item brief is done. The change is one condition, its tests and one fixture screen, all inside the scope. The head has the same patch id as the worker's two commits, so the move onto the new `main` changed nothing.
2. The only caller of the changed condition is `visitCall`. I followed local and top-level callees through it, see points 1 to 3.
3. Both findings have a probe or a break as proof.
4. See the breaks table.
5. There is one commit, so the checks on the head cover it. `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache`: exit 0, 286 tests, 0 failures, 1 skipped.
6. One line Conventional Commit, no body or trailer, author and committer match. No `!!`, wildcard import or new comment.
7. I searched `docs/`, `specs/`, `.ai/`, `README.md` and `CHANGELOG.md` and found no text that the change makes wrong.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` on the head | 0 |
| probes on base and on head (`:compiler-plugin:test --tests '*ProbeTest'`, not committed) | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on the head | 1, only the known failure |
| `./gradlew :compiler-plugin:scaleTest --tests '*PluginStepScaleTest' --tests '*LargeModuleScaleTest'` | 1, out of memory |
| `./gradlew :compiler-plugin:scaleTest --tests '*PluginStepScaleTest'` | 1, out of memory |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Skipped

- The one failure of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". It fails because the run is root.
- The large measurements of `PluginStepScaleTest` and `LargeModuleScaleTest` did not run. The test process was killed (exit 137): it asks for a 12 GB heap on a 16 GB machine. The untagged tests of both classes ran once in the module tests and passed. So I have no timing of my own for point 4.
- No device or emulator check. The change is in the compiler and needs none.
- My first module test run and probe ran on the base by mistake. I ran both again on the head, and the numbers above are from the head.

## Open questions

None.
