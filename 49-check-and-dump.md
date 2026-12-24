Crew role: worker · Dispatched by: engineering-manager · Item: #49 and #37 (T045 and T033, second half: the check and the dump)

# Goal and why

An app team saves each version of its catalog in `ssr/catalogs/<version>/` and commits it. Two steps are missing: `ssrCatalogDump` writes the built bundle there, and `ssrCatalogCheck` fails the build when the built bundle no longer equals the saved one, so nobody ships an app that does not match the catalog its servers hold. The fonts already have the same two steps. Build the catalog ones without copying the font code.

# Size

Small to medium: about 350 changed lines, never more than 700.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code.

# Base

`main`. Your prompt names the exact commit. Your branch: `feat/49/catalog-check-and-dump`.

# Facts and decisions

`<tooling>` is `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/`.

- Read first: `specs/001-consumer-catalog-bridge/contracts/build-tooling.md` (the rows `ssrCatalogCheck` and `ssrCatalogDump`, and the font rows `ssrFontCheck` and `ssrFontDump`), `<tooling>/font/FontCheck.kt`, `<tooling>/font/FontDump.kt`, `<tooling>/compare/FolderComparison.kt`, `<tooling>/output/OutputFolder.kt` and the test `FontCheckDumpTest.kt`.
- The font check and dump differ from the catalog ones only in names: what a bundle is called, the file that proves a bundle is there (`fonts.json` against `manifest.json`, `CatalogManifest.FILE_NAME`), the step names in the messages, and how a version is parsed. The rule of this project is one place for one piece of logic. So first a refactor that moves what is common out of `FontCheck` and `FontDump` into one internal class or function set that both kinds use, with `FontCheckDumpTest` green and unchanged. Then the catalog steps on top. If the common part would need more than two or three parameters, choose a small type that describes the kind of bundle.
- Public API, like the fonts: `CatalogCheck.run(bundleFolder: File, savedRoot: File, version: String)` and `CatalogDump.run(bundleFolder: File, savedRoot: File, version: String)`.
- The check fails when no bundle is saved for the version, with a message that says to run `ssrCatalogDump`, and it writes nothing. It fails when any file differs and names each one, also when a composable only moved to another module (two part files and the manifest then differ). Its message says that a changed composable needs a new catalog version.
- The dump replaces the whole folder of its version, so a part file that the new manifest does not list is gone. Other versions stay. When the bundle folder holds no `manifest.json` it fails, says to run `ssrCatalogBundle`, and keeps the saved copy as it was.
- The step names live in a new file `<tooling>/CatalogStepNames.kt`, a public object like `FontStepNames`, with only `BUNDLE = "ssrCatalogBundle"` and `DUMP = "ssrCatalogDump"`. Another worker adds `SYNC` to the same object on another branch.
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
- The bundle step itself is being written by another worker. In your tests, make a bundle folder from `CatalogBundleWriter.write(catalog)` in `catalog-model`, and take large or varied catalogs from `SyntheticCatalog` in its test fixtures.

# Files to change

`<tooling>/font/FontCheck.kt`, `<tooling>/font/FontDump.kt`, one or two new internal files for the common part, new `<tooling>/CatalogCheck.kt`, `<tooling>/CatalogDump.kt`, `<tooling>/CatalogStepNames.kt`, `<tooling>/CatalogVersions.kt`, new `tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogCheckTest.kt` and `CatalogDumpTest.kt`.

# Proof

Each test red first, and red again under its own break:

| Test | Break |
|---|---|
| given the saved bundle of a version, when the same bundle is checked, then it passes | Compare with another version's folder |
| given a part that changed, when it is checked, then it fails and names that part and the manifest | Compare only the manifest |
| given a composable that moved to another module, when it is checked, then it fails and names both parts | Compare the set of components |
| given no saved bundle, when it is checked, then it fails, names `ssrCatalogDump` and writes nothing | Dump it |
| given a saved part that the manifest no longer lists, when it is dumped, then that file is gone | Copy over the old folder |
| given the same bundle, when it is dumped twice, then the bytes are the same | none needed, it guards the next change |
| given a folder with no manifest, when it is dumped, then it fails and the saved copy stays | Replace first, check later |
| given saved bundles of two versions, when one is dumped, then the other stays | Clear the root |

# Commits

`refactor(tooling): share the check and the dump of a saved bundle`, `feat(tooling): check a catalog bundle against the saved one`, `feat(tooling): save a catalog bundle`. Each one green alone.

# Commands

- `./gradlew :tooling:test :tooling:detekt` on each commit
- `./gradlew :gradle-plugin:detekt :gradle-plugin:test` once, because it calls the font steps
- the full check of the common rules on the last one

# Done

The two steps behave as the contract says, the font steps behave as before with their tests unchanged, and there is no second copy of the logic.

# Out of scope

The part, the bundle, the sync, the verify, the Gradle tasks (T047), `FontSync`, `FontVerify`, `SavedBundleCheck`, `tasks.md` and the contracts.

# When stuck

If the common part makes the font code harder to read than it is now, say so in the report, show both versions, and take the simpler one.
