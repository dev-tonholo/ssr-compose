Crew role: system-architect · Dispatched by: engineering-manager · Item: #59 (T055, design mode: what the app side creates for every kind of parameter)

# Goal and why

On the app side the compiler plugin creates a small renderer for each marked composable, which reads the values from the placed component and calls the composable. Today it works only when every parameter is a `String`, and an app must still write its bindings by hand. T055 finishes this: every value kind, defaults, and an index of all renderers of the app, so that `SsrScreen` needs no hand-written bindings. Write the design that lets workers build it in slices without asking. Do not build it.

# Size

Large for the design, with probes: it crosses the compiler plugin, `tooling`, the Gradle plugin and `consumer`.

# Skills

`system-architecture` first, `build-and-verify` before the first Gradle command. Read `.ai/agents/system-architect.md` for the shape of a design.

# Base

`main`. Your prompt names the exact commit. Your branch: `docs/59/renderer-design`, with documents only. Probes are throwaway code and are not committed. Their results are.

# Read

- T055, T054, T040 and T047 in `specs/001-consumer-catalog-bridge/tasks.md`
- `design/R7-consumer-renderers.md`, all of it: what T029 proved, and the list of what it left open
- `contracts/build-tooling.md`, the rows `ssrCatalogPart` and `ssrCatalogBundle`: they mention renderer entries and a renderer index, "settled by T055"
- `contracts/consumer-api.md`, `docs/adr/0022-android-variant-api-for-generated-resources.md`
- the code: `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/consumer/` (all of it), `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/PlacedComponentScope.kt`, `PlacedComponentScopeOrNull.kt`, `ComponentBindings.kt`, `SsrScreen.kt`, and how the font version gets into an app as a resource (`gradle-plugin/.../AndroidFontVersions.kt`, `tasks/FontVersionTask.kt`)

# Questions the design must answer, each with a probe where a claim is about the compiler or Android

1. Value kinds. For each `ValueKind` a value parameter can have, required, nullable or optional: which function of `PlacedComponentScope` the renderer calls, and how `Int`, `Long`, `Float` and `Double` parameters, lists and enums of another module are converted. What happens when a whole number does not fit an `Int`.
2. Defaults. A parameter that the server left out must use the composable's own default. The plugin runs before the Compose compiler, which turns defaults into a bit mask, and the choice is only known at run time. Compare at least: one call for each set of missing parameters (grows with 2 to the power of n), calling the function through the form with the mask after the Compose compiler, and reading the default in the renderer. A component can have 118 parameters. This is the hardest question. Prove the chosen way with a probe that runs a composable with three optional parameters, one of whose defaults uses another parameter and one of which is a `remember`-free call of a private function in the same file.
3. Recomposition. A renderer must not recompose its composable when nothing it reads changed, and it must keep the state of the composable when only a value changed.
4. Names. A user function called `<Composable>Renderer` in the same package, and two modules that mark the same name in the same package, must not clash (both are named as open in R7). The names must stay stable for incremental builds.
5. The index. How the app finds all its renderers at run time with no reflection that R8 breaks, no hand-written list, and no work that grows with a screen: what each module writes, what the app module writes, which step makes it, its format and where it lives. Compare at least a resource read at start, a class created by the plugin in the app module, and `ServiceLoader`. Say what each costs at start with 1,000 and 20,000 components on a slow phone, by calculation and with a JVM probe.
6. An app with no marked composable, an app whose index is missing, and an index with a name twice.
7. `SsrScreen` without `bindings`: the public API, and what happens to the form with hand-written bindings.
8. Incremental builds: editing, renaming and deleting a marked composable, and what removes a stale renderer class and a stale index entry.
9. The contract test against the real `PlacedComponentScope` that T055 asks for, with the wiring of `contract-tests/build.gradle.kts`.
10. The last sentence of T055 (`ConsumerFonts` made by the build from the declared fonts, today named `AppFonts`): in this design, or a later item. Recommend one.

Callbacks (T064) and slots (T075) come later. The design leaves room for them and does not design them.

# What to deliver

- `specs/001-consumer-catalog-bridge/design/T055-consumer-renderers.md`: boundaries, interfaces with exact signatures, data flow, constraints with the measured numbers, invariants each with its check, risks, rejected alternatives in one or two sentences each, slices, and a numbered checklist for validation
- each slice is one mechanism, tests first, at most 800 changed lines, with its files, its tests and the break of each test, and it says which slices can be built at the same time
- an ADR in `docs/adr/` only if a decision changes a public contract or is hard to undo. Take the next free number
- the links from `research.md` and `R7-consumer-renderers.md` that the other design files have

Mark each choice that belongs to the owner (public API, a new dependency, a new file format) with "Owner decision" and your recommendation. The owner approves the design before anyone builds it.

# Commands

- probes as you need them, each with its command and output in the report
- `python3 .ai/scripts/check-links.py`

# Done

A worker who never saw this brief can build slice 1 from the document alone, every question above has an answer or an "Owner decision", and every claim about the compiler has a probe or says "not checked".

# Out of scope

Code on the branch, `tasks.md` (list the changes it needs in the report), the server side.

# When stuck

If question 2 has no way that works for 118 parameters, say what the limit is, what the plugin would report above it, and give the evidence.
