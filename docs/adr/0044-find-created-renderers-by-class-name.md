# 0044. Find created renderers by class name, with no index

- Status: Proposed
- Date: 2026-12-24
- Modules: `core`, `consumer`, `compiler-plugin`, `gradle-plugin`

## Context

The compiler plugin creates a renderer for each marked composable of the app. The consumer library gets a component's name from the server and must find that renderer, in an app of many modules, after R8, with incremental builds and up to 20,000 components.

[R7](../../specs/001-consumer-catalog-bridge/design/R7-consumer-renderers.md#consumer-side-one-renderer-per-marked-composable) planned an index: each module writes its entries, the app module merges them into a resource, and the library reads it at start. Under incremental compilation the plugin sees only the files compiled again, so no compile can write a whole list by itself.

A component's name is already unique in an app's catalog. The probes and numbers are in [the T055 design](../../specs/001-consumer-catalog-bridge/design/T055-consumer-renderers.md#finding-a-renderer).

## Options

1. An index resource, from names to class names. Costs a step in each module, a step in the app module and a loader. Reading takes time at start that grows with the catalog. It loads classes by name too, so it needs the same R8 rule.
2. An index class in the app module. No reflection, but the class must list the app module's own composables, which are known only after its compile. It would have to be written as bytecode in a later step.
3. `ServiceLoader`. With one entry per component every renderer is made at start, 1.3 s for 20,000 on the probe's machine. With one entry per module it needs the list class of option 2 in each module.
4. One class per renderer in a fixed package, with a name made from the component's name. The library loads it by name on first use. Costs one R8 rule, and the names of these classes stay readable in the app.

## Decision

Option 4. The class loader is already a table from names to classes, kept up to date by the Kotlin incremental compiler. The rule for the name is in `core`, and `consumer` ships the R8 rule in its AAR.

## Consequences

- Good: no index file, no build step and no work at start. An index cannot be missing, stale or hold a name twice.
- Good: editing, renaming and deleting a composable needs no work of ours, since the class belongs to the composable's source file.
- Bad: an app that removes the library's R8 rules loses its renderers and shows `ScreenProblem.Mismatch`.
- Bad: the name rule and `ComponentRenderer` are called by compiled app modules, so changing them breaks modules compiled with an older version.
- Bad: a name used in two modules is found by D8 with a message about a class, until `ssrCatalogBundle` names both places (T047).
- Follow-up: the rows of `ssrCatalogPart` and `ssrCatalogBundle` in [build-tooling.md](../../specs/001-consumer-catalog-bridge/contracts/build-tooling.md) lose the renderer entries and the index.
