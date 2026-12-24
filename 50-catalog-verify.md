Crew role: worker · Dispatched by: engineering-manager · Item: #50 and #39 (T046 and T035: the verify step of saved catalogs)

# Goal and why

A server project commits the catalogs it holds in `ssr/catalogs/<version>/` and their fingerprints in `ssr/catalogs.lock`. `ssrCatalogVerify` proves, on every build, that nobody changed a saved file by hand and that every declared catalog is there. The fonts have this step (`FontVerify`). Build the catalog one without copying it.

# Size

Small to medium: about 400 changed lines, never more than 800.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code.

# Base

`main`. Your prompt names the exact commit. Your branch: `feat/50/catalog-verify`.

# Facts and decisions

`<tooling>` is `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/`.

- Read first: `specs/001-consumer-catalog-bridge/contracts/build-tooling.md` (the row `ssrCatalogVerify`, the row `ssrFontVerify`, "The lock file"), T035 in `tasks.md`, `<tooling>/font/FontVerify.kt`, `<tooling>/font/SavedBundleCheck.kt`, `<tooling>/font/LinkSafeFiles.kt`, `FontVerifyTest.kt`, and who else calls `SavedBundleCheck` (`FontResourcesStep.kt`).
- The step fails, and names every problem it found at once, when: a declared catalog has no saved copy or no entry in the lock, the saved manifest does not match the lock, the manifest is for another version than its folder, a listed part is missing, a part does not match its fingerprint, a file in the folder is not listed, or a saved folder holds a symbolic link, is one, or sits in a linked root. Nothing is read through a link.
- `SavedBundleCheck` already does all of this for fonts. It knows only the font manifest and its caps. Make it work for both kinds, in a refactor first, with `FontVerifyTest` and `FontResourcesStepTest` green and unchanged. What differs is small: the words in the messages ("font version", "font file" against "catalog version", "part"), the name of the manifest file, how the manifest is read, its list of files with their fingerprints, and the size caps. Describe that with one small internal type, and move the class out of the `font` package if it no longer belongs there.
- The catalog's manifest is read with `CatalogManifest`'s reader in `catalog-model`. `CatalogManifestReader` in `bundle/io` is internal. If you need only the entries, open one public function with KDoc next to the rest of the public bundle API, and nothing else. Do not read the parts as a catalog here: `ssrCatalogIndex` and the sync do that, and the fingerprints already prove that nothing changed since the sync.
- A part is at most `SizeCap.DEFAULT` (16 MiB) unless the project sets another cap, so `CatalogVerify.run` takes a `SizeCap` with that default.
- Public API, like the fonts: `CatalogVerify.run(versions: List<String>, savedRoot: File, lockFile: File, sizeCap: SizeCap = SizeCap.DEFAULT)`.
- The lock value goes in a new file `<tooling>/CatalogLock.kt` with exactly this content, because another worker adds the same file:

```kotlin
package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.tooling.lock.LockFile

/** `ssr/catalogs.lock`: one entry per held catalog, with the fingerprint of its manifest. */
internal val catalogLock = LockFile(section = "catalogs")
```

- The catalog version is parsed in one place, in a new file `<tooling>/CatalogVersions.kt` with exactly this content, because two other workers add the same file:

```kotlin
package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion

internal fun catalogVersionOf(text: String): CatalogVersion = try {
    CatalogVersion(value = text)
} catch (cause: IllegalArgumentException) {
    throw StepException(message = "The catalog version \"$text\" is not valid: ${cause.message}", cause = cause)
}
```

- The message ends with what to do: run `ssrCatalogSync --update`. The step name comes from `<tooling>/CatalogStepNames.kt`, a public object like `FontStepNames` with only `SYNC = "ssrCatalogSync"`. Another worker adds the same constant on another branch.
- In your tests, make saved folders with `CatalogBundleWriter.write(catalog)` from `catalog-model` and write the lock with `catalogLock`.

# Files to change

`<tooling>/font/SavedBundleCheck.kt` (perhaps moved), `<tooling>/font/FontVerify.kt`, `<tooling>/font/FontResourcesStep.kt` if its call changes, new `<tooling>/CatalogVerify.kt`, `CatalogLock.kt`, `CatalogVersions.kt`, `CatalogStepNames.kt`, a small public read function in `catalog-model` if needed, new `tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogVerifyTest.kt`.

# Proof

One test for each failure of the first list above and one for a clean project, each red first and red again when its check is taken out. One test with two problems in two catalogs shows that both are named. One test shows that a part behind a symbolic link is not read: give the link a target that does not match and check that the problem is the link, not the fingerprint.

# Commits

`refactor(tooling): check saved bundles of any kind`, `feat(tooling): verify the saved catalogs`. Each one green alone.

# Commands

- `./gradlew :tooling:test :tooling:detekt :catalog-model:test :catalog-model:detekt` on each commit
- `./gradlew :gradle-plugin:detekt :gradle-plugin:test` once
- the full check of the common rules on the last one

# Done

Every line of the row `ssrCatalogVerify` has a test, the font tests are unchanged and green, and there is no second copy of the check.

# Out of scope

The sync (another worker does it now), `FontSync.kt`, the Gradle task, `tasks.md` and the contracts.

# When stuck

If the general form of `SavedBundleCheck` gets harder to read than two classes, show both in the report and take the simpler one.
