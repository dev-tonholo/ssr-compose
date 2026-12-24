PASS

Review of `feat/81/slot-arguments-in-catalog` at `ce2cb4e9`, base `fb75ea90`. No critical, major or medium finding. Three minor findings, none blocks.

## Findings

### 1. Minor: a second enum clash is no longer reported

`compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/consumer/MarkedComposables.kt:216`

`firstOrNull` stops at the first conflicting choice, so the choices after it never reach `seenChoices`. A later clash with one of them is silent until the first one is fixed. The build still fails, so no wrong catalog is written.

Proof: with `enum class M` and another enum `K.M` that differs, and two different enums named `S`, the composable `X(a: @Composable (F.S, G.S, M) -> Unit, b: K.M)` gives one error, at `a`. The clash of `M` at `b` is missing.

Fix: record every choice before picking the first conflict, for example `choices.filter { ... }.firstOrNull()` with the same lambda.

### 2. Minor: no test protects the context parameter check

`compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/consumer/slot/SlotParameterMapper.kt:35`

The brief's decision says a slot has no context parameter. With `!type.hasContextParameters` replaced by `true`, `SlotKindsTest` exits 0. The probe then records `@Composable context(String) () -> Unit` as a slot with one text argument, which is a wrong catalog. The code on the head is right. The brief lists no test for it, and the worker says so.

Fix: add one compile test that expects the unsupported error for a context slot.

### 3. Minor: documents describe the old behaviour or miss the new limit

- `specs/001-consumer-catalog-bridge/design/R4-fragments-and-manifest.md:44` says `SlotParameterMapper` detects `@Composable () -> Unit` with a single `Unit` type argument. Line 51 says a slot with parameters reports `UnsupportedParameter`. Both are wrong now. The worker's report does not mention this file.
- `docs/limitations.md:142` (Catalog and bridge limits) does not say that a slot may only pass non null value kinds, and may not have a receiver, a context parameter or be nullable. `.ai/rules/documentation.md` rule 8 asks for limit changes there. The list did not name the old limit either.

Fix: update the two R4 bullets and add one bullet to the limitations.

## Points to look at first

1. Slot shapes: each gives a catalog or an error on the right line.
   - Catalog: no parameter, one, five, thirty, a named parameter, a list of an enum, aliases of a parameter type, of the slot type (with its annotation), of `Unit`, and generic aliases.
   - The slot message at the parameter: nullable (direct, through an alias, through a generic alias), a star projection, `Unit`, `Modifier`, a lambda, `Any`, `Char`, nested and nullable and star lists, an empty enum, an unresolved type.
   - The unsupported type message at the parameter: receiver (also with a parameter and through an alias), context parameter (same), a return other than `Unit`, a nullable slot.
   - `suspend` slots, `Function1<String, Unit>` and `KFunction1` with `@Composable` fail with a Compose compiler error at the type.
   - An empty enum or an enum with a name that is not a plain identifier gets the general slot message. It says a choice is allowed, which can confuse. It follows the brief, and the worker lists it as an open question.
2. Enum clashes: in one slot, in one slot through a list, in two slots, slot then value, value then slot, and across two components all fail at the second place. The same enum twice, and two equal enums with one name, give one choice list.
3. Old catalogs and old output: `catalog-model` is not in the diff, so reading did not change. A component with value parameters and slots with no argument gave a byte identical fragment on base and head.
4. Old errors: the cases for an unsupported value type, nullable list element, nested list, both annotations, two value enums and a nullable slot gave the same words, line and column on base and head.

## Checks

1. The brief is done: three production files, one test file and six fixtures, one commit with the asked message. Nothing outside the scope changed.
2. Readers of the new data: the renderer generator only takes all `String` parameters, so a slot never gets a renderer. The binary index, JSON mapping and fragment validation already handle slot arguments. The bridge mapping refuses the shapes it cannot create. Findings 1 and 2 are what I found.
3. Probes: one throwaway compile test of about 60 sources, run on head, on base and with two breaks. It was removed after each run.
4. Tests: on the base sources, `SlotKindsTest` exits 1 with 5 of 6 failing (the receiver case passes there, as the worker says). Each of the six breaks in the brief exits 1 in the named test, and all were undone with the reverse edit. Two breaks of my own survive: the context check (finding 2), and `fullyExpandedType` in `passedValueKindOf`, which changed no probe result, so aliases already arrive expanded there.
5. One commit. `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` on it: exit 0.
6. Rules: no `!!`, `java.util.concurrent`, `synchronized`, `@Suppress` or em dash in added lines. One line commit message, no trailer.
7. Documents: finding 3. `R7-consumer-renderers.md:21` stays right.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` on the head | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on the head | 1 |
| `./gradlew :compiler-plugin:test --tests '*SlotKindsTest'` with base sources | 1 |
| the same on the head with each of the six breaks of the brief | 1 |
| `ZzProbeTest` (throwaway) on head, base, and with the context check or alias expansion removed | 0 |
| `SlotKindsTest` with the context check or alias expansion removed | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The full check fails in one test only, `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache", which `common.md` says to ignore as root.

Every Gradle command also had `--init-script` with a file outside the repository that points Maven Central at its Google mirror. The first run without a working mirror failed to resolve build plugins.

## Skipped

Device checks. There is no device, and the change is in the compiler only.

`main` has moved by two consumer commits since the base. They do not touch `compiler-plugin`, and a trial merge has no conflict.
