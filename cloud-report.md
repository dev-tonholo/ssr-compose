PASS

# Review of 52-scalar-and-list-kinds

Head `80cde36`, base `fb75ea90`. No critical, major or medium finding. Four minor findings and nits, none blocks.

## Findings

### Minor: created bridges take `List`, against the UI rule and ADR 0033
`compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/producer/fir/BridgeDeclarationGenerator.kt:96`

The created composables have `List<...>` parameters. `.ai/rules/ui-compose.md` rule 8 and ADR 0033 ask for `ImmutableList`. The brief and the design table ask for `List`, and the contract now says so until #294, so this is the brief's choice and not the worker's mistake. The cost: once #294 changes the type, server code that passes a `List` stops compiling. Fix: the owner or the manager decides whether #294 slice B lands before a release.

### Minor: the new limitations bullet says too much about slots
`docs/limitations.md:148`

It says a created bridge takes "slots". A slot with arguments is not supported: an optional one that passes text, or any slot with other arguments, gets no bridge, and a required one that passes text is a compile error at the call. Proof: `BridgeParameterMapping.kt` maps only `arguments.isEmpty()`, or required with `[Text]`, and `UnplaceableComponent` refuses the latter. Fix: write "slots without arguments".

### Minor, older than this delivery: the refusal does not name the catalog version
`compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/producer/NamedBridgeComponents.kt:38`

With two held catalogs that both have `Card` with a `Choice`, the compiler prints "The composable 'Card' cannot get a bridge: its parameter 'tone' of kind Choice, required, not nullable, is not supported yet." It names the component and the parameter, and it points at the import and the call in the caller's file. It does not say which catalog version. Fix: add the version to the message, in a later change.

### Nit: two parts of the change have no test that guards them
- `BridgeValueExpressions.kt:63`: with `IMPLICIT_NOTNULL` removed, all selected tests stay green (73 of 73). The brief's row "take out the unboxing" cannot go red this way. The worker reported it.
- No new test passes `null` to, or leaves out, an optional and nullable parameter of the new kinds. Changing `required && nullable` to `nullable` leaves `BridgeValueKindsTest` green. Four `BridgeCompositionTest` tests catch it through text, and my probe showed the right result for all eight kinds.

## The points to look at first

1. Values: a probe compiled all eight kinds as required, required and nullable, optional, and optional and nullable. `Long.MIN_VALUE`, `Long.MAX_VALUE`, `±Double.MAX_VALUE`, `Double.MIN_VALUE`, `-0.0`, empty lists, lists of 10,000 and a text of 1,000,000 characters arrived equal and in order. `null` gave `None` for required and nullable, and nothing for both optional shapes. `NaN` and infinity threw `IllegalArgumentException`, as the new docs say. A second composition after a state change sent the new value, and `null` again gave `None` or nothing. All eight kinds and a mix compiled, loaded and ran with 118 parameters in all four shapes (36 of 36).
2. Names: the catalog rejects Kotlin keywords as parameter names, and bytes as a value. Parameters named `catalogVersion`, `name`, `values`, `actions`, `slots`, `tmp0`, `tmp0_values`, `it`, `error`, `to`, `mapOf` and `textValue` worked, also in components named `ConsumerComponent`, `textListValue`, `wholeListValue`, `DataValue`, `CatalogVersion`, `Pair`, `mapOf`, `to`, `error`, `List`, `Long`, `Double`, `Boolean`, `String`, `Unit`, `Any`, `Composable` and `Map`. Two parts with different `Tone` lists are rejected by the catalog model, and so is a list with no entry.
3. Error: see the third finding.
4. Same output: class files were byte equal for one catalog compiled with its components in the same, reversed and shuffled order.

## The checks of the task

1. Every line of the brief is done. Nothing under `core/`, `consumer/`, `producer/` or `compiler/consumer/` changed. 17 files, 741 changed lines.
2. Callers and readers: the type change of `BridgeParameterKind` is covered by exhaustive `when`s, and the probes above showed no wrong behaviour.
3. Probes are described above. They were throwaway tests and are not committed.
4. Breaks on the head, each undone, with `BridgeValueKindsTest`, `BridgeLimitsTest` and `BridgeCatalogRefusalTest` (exit 1 unless said): `Whole` as `DecimalNumber` (4 failed), whole list helper as decimal (4), required `null` left out (1), optional `null` as `None` (1), empty lists dropped (1), `Whole` declared `Any` (1), every parameter with a default (1), `Choice` accepted (4), limit 119 (2), limit 117 (10), `IMPLICIT_NOTNULL` removed (exit 0, see the nit).
5. Commits alone: `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` gave exit 0 on `6102d52`, `5b7b142` and `80cde36`.
6. Rules: the three messages are one line each with no trailer. No `!!`, wildcard import, `java.util.concurrent`, `@Suppress` or new comment beyond the test sections and short KDoc.
7. Documents: see the second finding. I found no other text in `docs/`, `specs/` or `.ai/` that this change makes wrong.

## Commands

All with `LANG` and `LC_ALL` at `C.UTF-8`, and a Maven Central mirror in an init script outside the repository, because Central answered 429.

| Command | Exit |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` on `80cde36` | 1: only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" |
| `./gradlew :contract-tests:jvmTest :gradle-plugin:functionalTest --tests '*NamedBridge*' --configuration-cache` | 0, 11 of 11 functional tests |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Not checked

- Nothing on a device or emulator.
- I did not rerun the worker's red runs against the base.
- 150 functions in one class with the new kinds, and `scaleTest`: slice 7.
