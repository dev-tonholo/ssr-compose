Crew role: worker · Dispatched by: engineering-manager · Item: #49 and #37 (T045 and T033, first half: the part and the bundle)

# Goal and why

An app team marks composables, and the compiler plugin already writes one small fragment file for each source file. Nothing turns those fragments into the catalog a server project needs. Build the two steps that do it: the part (one file for each module) and the bundle (every part of the app plus a manifest). They are plain Kotlin in `tooling`. The Gradle tasks that call them come later (T047) and are not yours.

# Size

Medium: three small public objects and their tests, in the shape the font steps already have. About 600 changed lines, never more than 1,000.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code.

# Base

`main`. Your prompt names the exact commit. Your branch: `feat/49/catalog-part-and-bundle`.

# Facts and decisions

Paths: `<tooling>` is `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/`, `<catalog>` is `catalog-model/src/main/kotlin/dev/tonholo/ssrcompose/catalog/`.

- Read first: `specs/001-consumer-catalog-bridge/contracts/build-tooling.md` ("In the app's project"), `contracts/catalog-bundle.md` (the whole file), `design/R4-fragments-and-manifest.md`, and `<tooling>/font/FontBundleStep.kt` with its test `FontBundleStepTest.kt`. Follow the shape, the messages and the test style of the font step.
- Files are written through `OutputFolder` (`<tooling>/output/OutputFolder.kt`), as `FontBundleStep` does: clear, then write. A step that failed is reported with `StepException`, with a message that names what is wrong and what to do next.
- `CatalogPartStep` merges the fragments of one compilation of one module into `<name>.part.json`. It gets: the part's `PartName`, the folder of the fragments, the set of the module's sources, and the output folder.
- Each source is named the way a fragment names its own: the folders of its package and the file name, such as `app/home/Banner.kt` (`CatalogFragment.source`). A fragment whose source is not in the set is left out, because its file was deleted or renamed. Who makes that set from the real files is decided later with the Gradle tasks (T047). Do not build that part. Say in the KDoc how a source is named.
- A missing fragments folder fails the step and says that the module must be compiled again: it must not look like a module with no marked composable. An empty folder is such a module: the output folder is then empty, with no part file, and the bundle of an app with no parts is a valid manifest with an empty `parts` list (`catalog-bundle.md` line 21).
- Fragments are read with `CatalogFragmentReader` (`<catalog>/fragment/io/`), with the file's name in the subject of its messages.
- The step refuses, and names both sources: a component name used twice in the module, and two choice lists with the same name whose entries differ. The same list with the same entries in two fragments is fine and is written once.
- `PartNames` makes the default part name from the module's path. The rule and its table are in `catalog-bundle.md`, "Part names": lowercase, every run of characters other than `a` to `z` and `0` to `9` becomes one hyphen, hyphens at both ends are dropped, and `:` gives `root`. `PartName` (`<catalog>/model/PartName.kt`) already refuses a name over 64 characters and a Windows device name. Turn its error into a `StepException` that also says to set `partName`. Lowercase with `Locale.ROOT` rules, so the Turkish locale gives the same name. A path that leaves nothing after the rule, such as `:___`, fails the same way.
- `CatalogBundleStep` gets the catalog version as text, the part files and the output folder. It writes `manifest.json` and one file for each part. `Catalog` (`<catalog>/model/Catalog.kt`) already refuses a component in two parts, a choice list that differs between two parts and a repeated part name, and names both. `CatalogBundleWriter.write(catalog)` gives the bytes. Two modules with the same part name reach the step as two files, perhaps with the same file name in two folders: the message must help the developer find both, so name both files, or both modules if the caller can give them. Choose the smaller way and say which.
- `CatalogPartReader` and `CatalogPartWriter` in `<catalog>/bundle/io/` are `internal`. `tooling` needs to read one part file and to write one. Open the smallest door: one public read function and one public write function with KDoc, in the place where the rest of the public bundle API is (`CatalogBundleReader`, `CatalogBundleWriter`). Everything else in `bundle/io` stays internal.
- The catalog version is parsed in one place, in a new file with exactly this content, because two other workers add the same file at the same time:

```kotlin
package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion

internal fun catalogVersionOf(text: String): CatalogVersion = try {
    CatalogVersion(value = text)
} catch (cause: IllegalArgumentException) {
    throw StepException(message = "The catalog version \"$text\" is not valid: ${cause.message}", cause = cause)
}
```

  It is `<tooling>/CatalogVersions.kt`.
- The same input always gives the same bytes: no absolute path, no timestamp, no order taken from the file system. A module can have 10,000 source files and a part 20,000 components, so read each fragment once and never compare every pair.

# Files to change

New: `<tooling>/CatalogPartStep.kt`, `<tooling>/CatalogBundleStep.kt`, `<tooling>/PartNames.kt`, `<tooling>/CatalogVersions.kt`, and their tests `CatalogPartTest.kt`, `CatalogBundleTest.kt`, `PartNamesTest.kt` in `tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/`. Small changes in `<catalog>/bundle/` with a test there. `SyntheticCatalog` in the test fixtures of `catalog-model` makes large catalogs for tests.

Texts, in the last commit: in `design/R4-fragments-and-manifest.md`, the two items that say the part step must settle something (the deleted source file, and two enums with one name in two files) get one sentence that says what it does now. In `tasks.md`, T033 and T045 get "Built: ..., Still open: ..." at their end, as T047 has it. Do not tick them.

# Proof

Each test red first, and red again under its own break:

| Test | Break |
|---|---|
| given two fragments, when the part is made, then it holds every component sorted by name | Take only the last fragment |
| given a fragment whose source is gone, when the part is made, then its components are not in it | Ignore the set |
| given one name in two source files, when the part is made, then it fails and names both files | Skip the check |
| given one choice list with other entries in a second file, when the part is made, then it fails and names both files | Keep the first one |
| given a missing fragments folder, when the part is made, then it fails and says to compile again | Treat it as empty |
| given a module with no fragments, when the part is made, then an older part file is gone | Do not clear the output |
| given each path of the table, when the name is made, then it is the name of the table | Replace each character on its own |
| given two parts with the same component, when the bundle is made, then it fails and names both parts | Build the manifest without `Catalog` |
| given no parts, when the bundle is made, then the manifest is valid and lists none | Refuse an empty list |
| given the same parts in another order and folder, when the bundle is made, then the bytes are the same | Keep the given order |
| given 20,000 components in one part, when the bundle is made, then it is not refused | Add a limit |

`CatalogBundleReader` must read what the bundle step wrote. Use it in the tests instead of comparing text.

# Commits

About four, each green alone, for example: `feat(catalog-model): read and write one part file`, `feat(tooling): merge the fragments of a module into its part`, `feat(tooling): name a part after its module path`, `feat(tooling): bundle the parts of an app with a manifest`, `docs(spec): record what the part and bundle steps settle`.

# Commands

- `./gradlew :tooling:test :tooling:detekt :catalog-model:test :catalog-model:detekt` on each commit
- the full check of the common rules on the last one

# Done

Both steps work from fragment files to a bundle that `CatalogBundleReader` accepts, every row of the table was red under its break, and the texts say what is true.

# Out of scope

The check and the dump (another worker does them now), the sync, the Gradle tasks, how the source list is made, the renderer entries and the renderer index that `build-tooling.md` mentions for these two steps (T055), and any change of the fragment format.

# When stuck

If a rule here and `catalog-bundle.md` do not agree, follow `catalog-bundle.md` and write it in the report. If the part step cannot work without a change of the fragment format, stop and report.
