Crew role: worker · Dispatched by: engineering-manager · Item: #50 and #38 (T046 and T034: the sync of a catalog)

# Goal and why

A server project declares the address of each catalog it holds. `ssrCatalogSync` fetches the manifest, checks it, fetches the parts that are missing, checks each one, saves them in `ssr/catalogs/<version>/` and pins the manifest in `ssr/catalogs.lock`. Today the Gradle task with that name is a stand-in that does nothing. Build the step as plain Kotlin in `tooling`. The Gradle task comes later (T047).

# Size

Medium: one public class with its tests. It follows `FontSync`, with three real differences. About 700 changed lines, never more than 1,100.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code.

# Base

`main`. Your prompt names the exact commit. Your branch: `feat/50/catalog-sync`.

# Facts and decisions

`<tooling>` is `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/`.

- Read first: `specs/001-consumer-catalog-bridge/contracts/build-tooling.md`, "Rules for `ssrCatalogSync`" (rules 1 to 8) and "The lock file", `contracts/catalog-bundle.md`, T034 in `tasks.md`, and the code you follow: `<tooling>/font/FontSync.kt` and `FontSyncTest.kt`, `<tooling>/lock/LockFile.kt`, `<tooling>/fetch/LocationFetcher.kt`, `<tooling>/output/OutputFolder.kt`, `<tooling>/fingerprint/FingerprintCheck.kt`.
- The lock file has the shape `LockFile` already reads and writes, with `catalogs` as its section. The value goes in a new file `<tooling>/CatalogLock.kt` with exactly this content, because another worker adds the same file:

```kotlin
package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.tooling.lock.LockFile

/** `ssr/catalogs.lock`: one entry per held catalog, with the fingerprint of its manifest. */
internal val catalogLock = LockFile(section = "catalogs")
```

- `CatalogSync` has the constructor of `FontSync` (`fetcher`, `savedRoot`, `lockFile`, `report`) plus the size cap, a `SizeCap` from `catalog-model` with its default, used for the manifest and for each part. `run(held: List<HeldCatalog>, update: Boolean)`. `HeldCatalog(version: String, location: String)` is a public data class like `HeldFontBundle`.
- What it shares with `FontSync`: pin and saved copy, "no longer matches the lock" (keep the saved copy and say so), an address that cannot be reached (keep the saved copy and say so, or fail when there is none), a pin whose folder is missing, saved whole or not at all, the lock written whole. Do not copy that logic. Move it out of `FontSync` first, in a refactor with `FontSyncTest` green and unchanged, into one internal class that both kinds use. Fonts and catalogs then differ in what a manifest is, how it is checked, and which files it lists.
- Real differences of the catalog, all from the contract:
  1. A sync with `update` keeps the saved parts whose fingerprint did not change and fetches only the others. The fonts fetch all.
  2. A sync after one saved part file was removed by hand fetches only that part. Decide from the files and their fingerprints, not from the folder being there. A saved part whose bytes no longer match its fingerprint is fetched again too, and the developer is told.
  3. The whole catalog is checked before anything is saved: every part against its fingerprint, and the checks across parts. `CatalogBundleReader.read(manifest, openPart, sizeCap)`, the stream version, does all of it and calls `openPart` only for listed files, after the manifest passed. It refuses a manifest whose `file` values break the rules, a name that cannot be a Kotlin name, and a file over the cap before it is read in full. Use it, and do not write a second check. Keep each part's bytes once: a part can have 16 MiB and an app 50 parts, so do not hold the text and the model of all of them longer than needed.
- `LocationFetcher.fetch(location, sizeCap, subject)` refuses an address that is not `https` or a file path, and stops at the cap. `sibling(location, fileName)` gives the address of a part next to the manifest. See how `FontSync.fetchFont` uses both.
- A manifest whose version differs from the declared one is refused and nothing is saved.
- Two declared catalogs are synced one after the other. When the second fails, the first stays saved and pinned, as with fonts.
- The step name for messages goes in `<tooling>/CatalogStepNames.kt`, a public object like `FontStepNames`, with only `SYNC = "ssrCatalogSync"`. Other workers add `BUNDLE` and `DUMP` on another branch. `gradle-plugin` has the name `ssrCatalogSync` in `SyncHook.kt`: use your constant there if that is a change of one line, else leave it and say so.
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
- Tests use a local web server, as `LocationFetcherTest` and `FontSyncTest` do, and file paths. Count the requests of the server to prove what was fetched.

# Files to change

`<tooling>/font/FontSync.kt`, one or two new internal files for the shared part, new `<tooling>/CatalogSync.kt`, `HeldCatalog.kt`, `CatalogLock.kt`, `CatalogStepNames.kt`, `CatalogVersions.kt`, new `tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogSyncTest.kt`.

# Proof

Each test red first, and red again under its own break. Cover every case of T034 in `tasks.md`; at least:

| Test | Break |
|---|---|
| given a new catalog, when it is synced, then its files are saved and its manifest is pinned | Do not write the lock |
| given one saved part removed by hand, when it is synced, then only that part is fetched | Fetch every part |
| given an update that changed one part, when it is synced with update, then only that part is fetched | Fetch every part |
| given a manifest that loads and a part that does not, when it is synced, then nothing is saved and the old copy stays | Save each part as it comes |
| given a manifest that lists `manifest.json` or a repeated file, when it is synced, then no part is fetched | Fetch first, check later |
| given a part over the cap, when it is synced, then it is refused before it is read in full | Read it and then compare |
| given a manifest for another version, when it is synced, then nothing is saved | Skip the version check |
| given a manifest that no longer matches the lock, when it is synced, then the saved copy stays and the developer is told | Replace it |
| given an address that cannot be reached and a saved copy, when it is synced, then the copy is used | Fail |
| given an address that cannot be reached and no copy, when it is synced, then it fails | Report and go on |
| given an `http` address, when it is synced, then it is refused | Accept it |
| given an app with no parts, when it is synced, then the manifest is saved and pinned | Refuse an empty list |

# Commits

`refactor(tooling): share how a held bundle is fetched and pinned`, `feat(tooling): sync a held catalog`. More if that is easier to read. Each one green alone.

# Commands

- `./gradlew :tooling:test :tooling:detekt` on each commit
- `./gradlew :gradle-plugin:detekt :gradle-plugin:test` once
- the full check of the common rules on the last one

# Done

Every rule of "Rules for `ssrCatalogSync`" has a test or a line in the report that says where it is tested already, `FontSyncTest` is unchanged and green, and there is no second copy of the logic.

# Out of scope

The verify step (another worker does it now), the Gradle task, IDE sync, `tasks.md`, `FontVerify` and `SavedBundleCheck`.

# When stuck

If the shared part makes `FontSync` harder to read than two separate classes, show both in the report and take the simpler one. If a rule of the contract and the behaviour of `FontSync` do not agree, follow the contract for catalogs, leave the fonts as they are, and report it.
