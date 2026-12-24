# 0003. The compiler creates one bridge for each held catalog

- Status: Accepted
- Date: 2026-11-18
- Modules: `compiler-plugin`, `gradle-plugin`

## Context

A server screen calls the components of an app's catalog, so it needs a Kotlin declaration for each one. A server project can hold several catalog versions, and versions have no order. The compiler plugin and the Compose compiler both change the same functions in their IR steps. See [R1](../../specs/001-consumer-catalog-bridge/research.md#r1-the-compiler-creates-each-bridge-from-a-held-catalog), [R2](../../specs/001-consumer-catalog-bridge/research.md#r2-the-order-of-the-two-compiler-plugins-is-a-correctness-matter) and [R9](../../specs/001-consumer-catalog-bridge/research.md#r9-one-bridge-per-held-catalog).

## Options

1. The compiler plugin creates one bridge for each held catalog. Cost: it depends on compiler internals for choice enums, on the order of the two compiler plugins, and on an IDE setting to show the declarations.
2. A source generator writes Kotlin files. Cost: the definitions would be generated source and not made by the compiler. The owner turned it down for that reason.
3. One bridge from one chosen catalog. Cost: a composable removed from that catalog cannot be called for an older app, and screens would have to be adapted automatically. Versions have no order, so the newest one cannot be worked out. The owner turned it down.

## Decision

Option 1. The compiler plugin creates one bridge for each held catalog, in the package the server developer names for it, and reads the catalog through its index, never its JSON. Each body is one call to a public function of the producer library, with the catalog version as a constant. Created functions are internal to the module that creates them, and only the names the module uses are created. There is no separate bridge module.

The IR step of the plugin runs before the Compose compiler's. The Gradle plugin passes `-Xcompiler-plugin-order` itself, and a guard in the compiler plugin stops the build with a clear message if it runs second.

## Consequences

- Good: a wrong component name, parameter or choice fails to compile at the caller's line. The guard turns a silent miscompile, which would fail at run time with `NoClassDefFoundError`, into a compile error.
- Bad: a module rebuilds in full when one of its catalogs is updated. The enum entries are added through compiler internals, which is the part most likely to break in the IDE or in a new Kotlin version ([R3](../../specs/001-consumer-catalog-bridge/research.md#r3-a-real-enum-for-a-choice-list-needs-a-workaround)).
- Follow-up: whether the Kotlin toolchain plugin can pass the order flag itself is open (T101). Developers must turn off `kotlin.k2.only.bundled.compiler.plugins.enabled` in the IDE to see the declarations. Choice parameters and their enums are not built yet (T048). The compiler plugin also needs a compatibility layer, which keeps the calls into compiler internals in one place with one checked implementation for each Kotlin version. That decision gets its own ADR.
