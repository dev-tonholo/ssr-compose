PASS

# Review of 69-describe-callbacks

Head `6698afaf1442cac91116c0e468d4358d661de885`, base `ce2cb4e`, one commit. No critical, major or medium finding.

## Findings

All are minor or nits and do not block.

1. Minor, `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/consumer/CallbackParameterMapper.kt:80`. The reason of a refused argument is dropped. `(S) -> Unit` with an empty `enum class S` says the argument "is not text, ..., a choice, a list or a byte array, or is nullable", although it is a choice. A value parameter of that type says the enum has no entries. The same happens to an enum with a name over 64 characters and to a nested list (read in the code, not run). Proof: probe with the empty enum. Fix: add the inner reason after the position when it is not the generic one.
2. Minor, `docs/limitations.md`. Rule 8 of `.ai/rules/documentation.md` asks for an entry when a limit a user can hit changes. An app with a callback now builds, but it gets no renderer, `PlacedComponentScope` has no callback reader, and the server can create a bridge only for a required `(String) -> Unit`. The file does not say this (line 180 only says that `Trigger` messages are ignored). The item brief did not list this file. Fix: one short entry.
3. Minor, `specs/001-consumer-catalog-bridge/contracts/consumer-api.md:25`. `suspend () -> Unit`, `String.() -> Unit` and `@Composable` function types fit the new sentence but are refused or are slots. The text is the one the item brief gave. Fix: add "with no receiver, context parameter, `suspend` or `@Composable`".
4. Minor, `CallbackParameterMapper.kt:20`. The limit of 4 is a second copy of `CatalogLimits.MAX_CALLBACK_ARGUMENTS`, which is internal. The worker's report says so. If only the model's limit were lowered, the compiler would throw from `Parameter.Callback` (read, not run). Fix: keep it, or make the constant public in its own change.
5. Nit, `CallbackParameterMapper.kt:52`. `() -> Nothing` gets "a callback returns nothing", which reads as if it were right. The text is from the item brief.
6. Nit, `CallbackParameterMapper.kt:56`. `argumentKindOf(it, session, valueKindOf)` does not use named arguments (rule 4 of `code-style.md`).

## The four points to look at first

### Callback shapes

Probed one by one in a real compile. Each gave a catalog or an error at the parameter's line.

| Shape | Result |
|---|---|
| 0 to 4 arguments, type alias, generic type alias, default value, `in` and `out` projections | catalog |
| `ByteArray`, alias of `ByteArray`, enum, `Unit` result through an alias | catalog |
| 5 or 23 arguments | "at most 4 arguments" |
| nullable argument (also through an alias), `ByteArray?`, `List<ByteArray>`, `Array<Byte>`, nested list, list of nullable, star, `Unit`, `Any`, `Nothing` or function argument, empty enum | "callback argument 1 is not ..." |
| `Int`, `Unit?`, `Nothing` or star result | "a callback returns nothing" |
| nullable callback (also through an alias), receiver, context parameter, `suspend`, `@Composable () -> String`, nullable composable, `KFunction0`, `fun interface`, `vararg` | the unsupported type reason |
| `@Composable () -> Unit` | a slot, as before |
| `@Composable suspend () -> Unit` | the Kotlin compiler's own error |
| `private enum` argument on a public function | the Kotlin compiler's own error |
| two enums of one name, in one callback or across a slot and a callback | the clash error at the second one |

`@ConsumerComposable @ProducerComposable () -> Unit`, without `@Composable`, is a plain callback and both annotations are ignored with no message.

### `ByteArray` elsewhere

Still refused as a value parameter, `List<ByteArray>` value, slot argument and `List<ByteArray>` slot argument, each at the parameter's line.

### The app side

Compiled with the `PlacedComponentScope` stand-in: the composable with only a `String` got `__SsrCompose_PlainRenderer__Kt`. The two with a required or optional callback got no renderer. The build passed and printed no warning. The consumer draws only from hand-written `ComponentBindings`, so a developer who binds nothing learns of it at run time (`BoundComponent.kt:25`, read, not run). A hand-written binding cannot read the callback, because there is no `placed.callback` yet.

### The server side

Each catalog was produced by the consumer build and then held by a producer compile. A server that names the component gets "The composable 'Card' cannot get a bridge: its parameter ... is not supported yet" at line 3, then two "Unresolved reference 'Card'" errors. No crash. This held for `() -> Unit` required and optional, four arguments with choice, bytes and list, `(ByteArray) -> Unit`, and an optional `(String) -> Unit`. A required `(String) -> Unit` gets a bridge, which the producer already supported. A server that does not name the component compiles.

## The checks

1. Every line of the item brief is done, apart from the public constant (finding 4) and the refactor commit, which was not needed. Nothing outside the scope changed.
2. The callers of the mapper are the error pass and the describe pass in `MarkedComposables.kt`. Both handle the new result, and callback enums reach the clash check and the fragment.
3. Probes were throwaway tests, all removed.
4. All ten new tests fail when the code they protect is broken. Nine breaks fail only their own test. "Map only `Function0`" fails six. The `ByteArray` break was `classId == null`.
5. One commit, so the head is the commit. `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` exit 0.
6. One line commit message, no trailer. No `!!`, wildcard import or `java.util.concurrent` in the difference. See finding 6.
7. See findings 2 and 3. The T064 note matches the code. No functional test in `gradle-plugin` expects a callback to fail.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The full check fails in one test only, `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which `common.md` allows when running as root.

Every Gradle command that ran to a result also had `--init-script` with a Maven mirror file outside the repository. The first run without it exited 1 because Kotlin 2.4.21 build artifacts did not resolve.

## Skipped

Device checks, as there is no device. `functionalTest`, as the full check leaves it out.
