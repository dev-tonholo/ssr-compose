# Editor setup

The compiler plugin creates the bridge functions of a catalog. No source file holds them, so the IDE needs one setting to show them. The choice enums are not built yet ([#52](https://github.com/dev-tonholo/ssr-compose/issues/52)). Command line builds are not affected by anything on this page.

## The setting

In the IDE registry, turn off `kotlin.k2.only.bundled.compiler.plugins.enabled`. To open the registry, use Help, then Find Action, and type `Registry`. You do this once.

## Known behaviour

The project owner saw this on IntelliJ IDEA 2026.3 on 2026-11-18. The full record is in [Named bridges in the real plugin](../specs/001-consumer-catalog-bridge/design/R16-scale-and-build-performance.md#named-bridges-in-the-real-plugin).

- A component named for the first time stays unresolved until a Gradle sync. Reopening the file does not help.
- A bridge removed from the code still resolves until the next sync.
- A name that is not in the catalog stays red, which is right.
- Completion offers a declared bridge only under a star import of the bridge package. Auto-import does not offer it. JetBrains tracks this as KTIJ-27574 and KTIJ-29912.
- Quick Documentation is empty for a bridge, and symbol search does not find it.

## What is not checked

- The choice enums, which are not built yet ([#52](https://github.com/dev-tonholo/ssr-compose/issues/52)). The plan is to create them with a [workaround](../specs/001-consumer-catalog-bridge/research.md#r3-a-real-enum-for-a-choice-list-needs-a-workaround).
- A catalog change while the plugin is loaded. From reading the code, the index is read once for each plugin load, so a changed catalog is not seen until the plugin is loaded again, for example by restarting the IDE.
- Android Studio, and any other IDE or version.

## Check by hand

This list is for the project owner, since it needs an IDE. It waits for the catalog tasks ([#51](https://github.com/dev-tonholo/ssr-compose/issues/51)), the choice enums ([#52](https://github.com/dev-tonholo/ssr-compose/issues/52)) and a sample that uses a created bridge ([#74](https://github.com/dev-tonholo/ssr-compose/issues/74)), which do not exist yet. Until #52 is done, item 1 covers only the bridge functions and item 3 waits.

1. After a sync, each bridge function and each choice enum resolves with no red text.
2. A new catalog component that the code names resolves after `ssrCatalogSync` and a Gradle sync.
3. A `when` over a choice enum with every entry needs no `else`, and `entries` and `valueOf` resolve.
4. Record the IDE name, version and each result in [R13](../specs/001-consumer-catalog-bridge/research.md#r13-the-editor).
