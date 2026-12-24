Crew role: worker · Dispatched by: engineering-manager · Item: #82, optional slot with values, repair

# Goal and why

The review of `feat/82/optional-slot-with-values` found one shape that stops the server build with an internal compiler error: a component with about 80 to 118 required slots that each pass 12 to 19 lists. The generic signature of its bridge function is one text of the class file, and that text can have at most 65,535 bytes. This repair lowers the number of arguments one slot can pass, so every component inside the limits compiles. It also corrects four sentences and two lines of code.

# Size and reason

Small, about 60 changed lines. The cause and the number are known.

# Skills

`build-and-verify` for every build and test. Follow `common.md` on tests first and clean code.

# Facts and decisions

- Base: `feat/82/optional-slot-with-values` at `b4822856bbb8d6c20bf58829022ad574b5ede5b4`. Your branch: `fix/82/slot-argument-limit`, from that commit.
- The review: `git show origin/crew/report-82-optional-slot-with-values-review:cloud-report.md`, finding 1 has the table of what compiled.
- `P` is `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/producer`, `T` is `compiler-plugin/src/test/kotlin/dev/tonholo/ssrcompose/compiler/producer`.
- Decision: one required slot can pass at most 10 arguments. The constant `MAX_SLOT_ARGUMENTS` moves from `P/BridgeParameterMapping.kt:8-9` to `P/BridgeLimits.kt`, next to `MAX_PARAMETERS`, as `const val MAX_SLOT_ARGUMENTS = 10`, with one KDoc line in the style of its neighbours, for example "Keeps the generic signature of a bridge, one slot type for each parameter, within the 65,535 bytes of a class file text."
- Why 10: after the Compose compiler a slot with 10 lists of flags takes about 484 bytes in the signature (`Lkotlin/jvm/functions/Function12<`, ten times `-Ljava/util/List<Ljava/lang/Boolean;>;`, the composer, one `Integer` and `Unit`). 118 of them are about 57,100 bytes. With 12 arguments 118 slots do not fit, which is what the review saw.
- No new rule and no new error text. A required slot with more than 10 arguments takes the way that 23 arguments take today: `madeOrRefused()` answers `Refused`, and the component gets "The composable 'X' cannot get a bridge: its parameter 'y' ... is not supported yet." Such a component could not be placed before either, so no app loses anything.
- An optional slot with arguments stays skipped whatever its count is.
- A list of flags is the widest supported argument, because `java/lang/Boolean` is the longest class name of the four kinds.

# Files to change

- `P/BridgeParameterMapping.kt`: use the constant of `BridgeLimits`. In line 48, `slotWithArguments(arguments)` gets its argument name: `slotWithArguments(arguments = arguments)`.
- `P/BridgeLimits.kt`: the constant.
- `T/BridgeLimitsTest.kt`: one new shape, a required slot with `BridgeLimits.MAX_SLOT_ARGUMENTS` lists of flags, in `VALUE_KIND_SHAPES` (118 parameters in the normal tests) and in `WIDEST_SHAPES` (150 functions of 118 parameters in the scale test). Write the shape once and use it in both. It reads the constant of the plugin on purpose, so that raising the constant makes the test fail.
- `T/BridgeSlotsTest.kt`: `MOST_SLOT_ARGUMENTS` becomes 10, and the two test names become `given a required slot with 10 arguments, when a screen places it, then the only error names the slot` and `given a required slot with 11 arguments, when compiled, then the component is refused`. Line 108 has 125 characters: shorten the test name to `given a required slot that passes two values, when a screen places it, then the error names the slot`.
- `docs/limitations.md:147`: "a single app component can have at most 118 parameters" becomes "a bridge function can have at most 118 parameters, not counting optional slots with arguments".
- `specs/001-consumer-catalog-bridge/contracts/producer-api.md:89`: "and slots; the rest" becomes "and slots that pass no arguments; the rest". Line 99: "up to 22 texts" becomes "up to 10 texts".
- `specs/001-consumer-catalog-bridge/research.md:207`: "its bridge function is created so the name resolves" becomes "its bridge function is created when the plugin supports the arguments, so the name resolves". Line 228: "up to `ComposableFunction22`, the last one in Compose" becomes "up to 10 of them", with a link to the paragraph of R16 below for the reason.
- `specs/001-consumer-catalog-bridge/design/R16-scale-and-build-performance.md`: after the paragraph that starts with "The parameter limit comes from the worst shape" one short paragraph on this limit: the signature is one text of at most 65,535 bytes, 118 required slots with 12 lists of texts each fail and 100 of them compile, the limit is 10 arguments for one slot, and the widest signature with it has so many bytes (your measured number). The two places that say "seven shapes" become eight. Update a number in the "Real plugin" column only when the scale test prints a larger one.

# Example

A catalog has `Grid` with 118 required slots, each with 10 lists of flags. Code that names `Grid` in a comment compiles. The same with 11 lists in one slot is refused: "The composable 'Grid' cannot get a bridge: its parameter 'p0' ... is not supported yet."

# Tests, each red first

| Test | Break that must make it fail |
|---|---|
| `given the largest parameter count, when compiled, then the bridge loads within the method size ceiling`, new shape | `MAX_SLOT_ARGUMENTS = 12`: the compile stops with "UTF8 string too large" |
| `given a required slot with 11 arguments, when compiled, then the component is refused` | `MAX_SLOT_ARGUMENTS = 11` |
| `given a required slot with 10 arguments, when a screen places it, then the only error names the slot` | `MAX_SLOT_ARGUMENTS = 9` |

# Commands

From the repository root.

- `./gradlew :compiler-plugin:test --tests '*BridgeSlotsTest' --tests '*BridgeLimitsTest' --configuration-cache` while you work
- `./gradlew :compiler-plugin:scaleTest --tests '*widest class*' --configuration-cache` once on the last code commit. Copy its `SCALE` lines into the report.
- `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` before each commit
- `python3 .ai/scripts/check-links.py`
- No full check. The engineering manager runs it.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Done

- Two commits, each builds and passes alone: `fix(compiler-plugin): keep the signature of a wide bridge within a class file` (code, tests, the R16 paragraph, `research.md:228` and `producer-api.md:99`), then `docs(spec): say which slots count for a bridge` (the other sentences).
- Each test was seen red with its break. Give the failed assertion.

# What could go stale

`git grep -n -E '\b22\b|ComposableFunction22|MAX_SLOT_ARGUMENTS|seven shapes'` over `compiler-plugin/src`, `docs` and `specs/001-consumer-catalog-bridge`: after the repair no text says that a slot can pass 22 arguments.

# Out of scope

The consumer plugin, choices, a new error text, a limit on the sum of the arguments, `tasks.md`, `spec.md`.

# When stuck

If the scale test fails with 10 arguments, do not try other numbers in the design: measure the largest count that passes, stop and report it with the message of the failure.

# Report

As `common.md` says, `crew/report-82-optional-slot-repair`. Verdict: DONE, PARTLY DONE or BLOCKED. Name the measured bytes of the widest signature.
