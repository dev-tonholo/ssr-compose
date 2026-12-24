# 0004. The catalog is a bundle with a part per module and a manifest

- Status: Accepted
- Date: 2026-11-15
- Modules: `compiler-plugin`, `catalog-model`, `tooling`, `gradle-plugin`

## Context

The components of an app are marked in many source files of many modules. Under incremental compilation the compiler plugin sees only the recompiled files. See [R4](../../specs/001-consumer-catalog-bridge/research.md#r4-fragments-per-source-file-one-part-per-module-one-manifest-per-catalog).

## Options

1. Fragments per source file, one part per module and one manifest per catalog. Cost: two more build steps, and a step must handle fragments left behind by renamed or deleted files.
2. The compiler writes the whole catalog. Cost: an incremental build loses components. An experiment turned it down.
3. One catalog file for the whole app, merged in one step. Cost: a change in any module produces the whole file again, and no module's result can be cached on its own. The owner turned it down.

## Decision

Option 1. The compiler plugin writes one fragment for each source file that has marked composables. A cacheable `ssrCatalogPart` step merges the fragments of a module into its part. `ssrCatalogBundle` collects the parts, checks them across modules and writes one manifest for the catalog, with each part's fingerprint.

## Consequences

- Good: an incremental result is byte for byte the same as a clean build, which was checked for one module. Each module's part is meant to be cached on its own, which is not checked yet (T114).
- Bad: a catalog is several files that have to agree, not one.
- Follow-up: the part, bundle and check steps are not built yet (T045, T047). Collecting the parts of several modules is T105.
