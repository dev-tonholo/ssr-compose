# 0005. Thin build-tool plugins over one shared tooling library

- Status: Accepted
- Date: 2026-11-15
- Modules: `tooling`, `gradle-plugin`, `toolchain-plugin` (not built)

## Context

The compiler plugin cannot merge parts, fetch catalogs or declare build inputs, and the constitution says nothing may work only through Gradle. See [R5](../../specs/001-consumer-catalog-bridge/research.md#r5-build-tool-plugins-on-top-of-the-compiler-plugin) and [its details](../../specs/001-consumer-catalog-bridge/design/R5-build-tool-plugins.md).

## Options

1. Two thin build-tool plugins, for Gradle and for the Kotlin toolchain, over the `tooling` library. Cost: two plugins to keep, and two more artifacts (`tooling` and `catalog-model`), part of the compiler plugin deliverable.
2. The compiler plugin alone. Cost: it cannot do the whole job. A catalog it writes itself loses components under incremental compilation, and nothing declares the indexes as compile inputs.
3. A Gradle plugin only. Cost: features would work only through Gradle, which the constitution forbids.

## Decision

Option 1. Each build-tool plugin applies the compiler plugin with its options, and leaves the shared logic to `tooling`, so neither build tool gets a feature the other lacks.

## Consequences

- Good: both build tools will share one implementation of the catalog steps.
- Bad: the toolchain plugin is not built (T101) and has an open risk: it may not be able to add the compiler plugin to a module. That would conflict with the rule that no yaml file holds the literal compiler plugin id.
- Follow-up: the owner decides how to handle that risk when T101 starts. The three ways out are listed under [Open risk for T101](../../specs/001-consumer-catalog-bridge/design/R5-build-tool-plugins.md#open-risk-for-t101).
