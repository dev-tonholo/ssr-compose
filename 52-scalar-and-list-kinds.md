Crew role: worker · Dispatched by: engineering-manager · Item: #52 and #40 (T048, slices 2 and 3: bridges with number, flag and list parameters)

# Goal and why

On the server, the compiler plugin creates one function for each app component that the server code names. Today it can only create text parameters. A component with a number, a yes or no, or a list gets a function that cannot be placed. After this work the plugin creates those parameters too. Choice parameters (enums) are the next step and not yours.

# Size

Medium to large: one mechanism in five small files of the compiler plugin, with compile tests. One pull request, two or three commits, at most 1,100 changed lines.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code.

# Base

`main`. Your prompt names the exact commit. Your branch: `feat/52/scalar-and-list-kinds`.

# Facts and decisions

`<compiler>` is `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/`.

- The design is approved by the owner: `specs/001-consumer-catalog-bridge/design/T048-server-bridge-kinds.md`. Read sections 1 to 6 and the slices 2 and 3 in section 8. The table "Parameter kind mapping" in section 2 is what you build, for the kinds `Text`, `Whole`, `Decimal`, `Flag` and `ListOf` of these four, each one required, required and nullable, or optional. Points 3, 7, 16 and 17 of section 9 are your checklist.
- Slice 1 is on `main`: `ConsumerComponent` takes maps, and `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/ListValues.kt` has the list helpers. The design was written before some later changes. Where it and the code do not agree on a name (for example `Map` against `ImmutableMap`, or the package of `InternalSsrComposeApi`), the code is right.
- Where the kinds live today: `<compiler>/producer/BridgeParameterMapping.kt` turns a catalog parameter into a `BridgeParameterKind`, or null when the plugin cannot create it. A null marks the whole component as not placeable (`BridgeComponent.kt`, `UnplaceableComponent.kt`), with a compile error at the call. `fir/BridgeDeclarationGenerator.kt` gives the Kotlin type, `ir/BridgeBodyGenerator.kt` builds the body, `ProducerNames.kt` holds the names it looks up.
- `Bytes` is not allowed as a value parameter by the catalog, only in callbacks. `Choice` and `ListOf(Choice)` stay null for now, so such a component keeps today's error.
- A required parameter that can be null and gets null sends `DataValue.None`. An optional parameter that gets null is absent from the map. Both are in the table, and mixing them up is the easiest mistake here.
- In IR the non-null branch needs `IMPLICIT_NOTNULL` so that `Long?`, `Double?` and `Boolean?` are unboxed. The whole `if` goes into a temporary before the map call, as `BridgeBodyGenerator` does for optional text today (see its KDoc), or the class file grows too large.
- `Long` and `Double` take two slots. `BridgeLimits.kt` allows 118 parameters for a component. The design's section 4 has the measured numbers for the new kinds. Check on the real plugin that 118 optional `Long` parameters compile and load, and that 118 required `List<String>` do. The full recheck of the limits is slice 7 and not yours.
- `FixtureIndexes` and `SyntheticCatalog` make catalogs for tests. Compile tests take their sources from `compiler-plugin/src/test/resources/fixtures/*.fixture.kt`. Look at `BridgeCompositionTest.kt`, `BridgeExperimentTest.kt` and `UnplaceableComponentTest.kt`, and follow them.
- Existing tests may use a component with a number to show "cannot be placed yet". Move those to a kind that stays unsupported (`Choice`), and say which ones.

# Proof

For each kind, compile a server file that calls the created function, run it, and read what `ConsumerComponent` was given. Each test red first, and red again under its own break:

| Test | Break |
|---|---|
| given a component with every new kind required, when it is placed, then each value has its kind and content | Map `Whole` to `DecimalNumber` |
| given a required parameter that can be null, when null is passed, then it is sent as nothing | Leave it out |
| given an optional parameter of each kind, when it is not passed, then it is absent | Send `None` |
| given an optional number, when it is passed, then its value arrives | Take out the unboxing |
| given an empty list and a list of a thousand, when they are passed, then both arrive in order | Send only a list that is not empty |
| given a text where a number is needed, when it is compiled, then it fails at that line of the caller | Declare the parameter as `Any` |
| given a missing required parameter, and one with a wrong name, when compiled, then each fails at the caller's line | Give every parameter a default |
| given a component with a choice, when it is called, then today's error still names it | Accept every kind |
| given 118 optional `Long` parameters, when compiled and loaded, then it runs; 119 is a clear error | Raise the limit |

Run the created code on the JVM target that the other compile tests use.

# Texts, in the last commit

`contracts/producer-api.md` and `docs/limitations.md` where they say that only text can be placed, and T036 and T048 in `tasks.md`: "Built: ..., Still open: ..." at their end. Do not tick them. Say in the design's slices 2 and 3 that they are built only if its other slices are marked that way.

# Commits

`feat(compiler-plugin): create number and flag parameters in bridges`, `feat(compiler-plugin): create list parameters in bridges`, `docs(spec): record the bridge kinds that are built`. Each one green alone.

# Commands

- `./gradlew :compiler-plugin:test :compiler-plugin:detekt` on each code commit
- `./gradlew :contract-tests:jvmTest :gradle-plugin:functionalTest --tests '*NamedBridge*'` once
- the full check of the common rules on the last one

# Done

Every row was red under its break, a server file can place a component with any of the eight new shapes, and nothing in `core`, `consumer` or `<compiler>/consumer/` changed.

# Out of scope

Enums and `bridgeModule` (another worker does the option now), callbacks (T066), slots with other kinds (T076), the recheck of all limits (slice 7), the consumer side.

# When stuck

If a kind cannot be built as the design says, build the others, and report the smallest case that fails with the compiler's output.
