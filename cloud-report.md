PASS

Review of `feat/51/version-resource` at `1b9bd798`, base `413ce8c9`. No critical, major or medium finding. Two minor findings and one nit, none of which block. Nothing needs a device.

## Findings

### Minor: the loader reads the whole resource and copies it into the error

`consumer/src/androidMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/CatalogVersionLoader.kt:15` calls `readBytes()` with no limit, and the error of `CatalogVersion` repeats the whole text.

Case: a resource of 50,000,000 bytes at `ssrcompose/catalog-version` gives an `IllegalArgumentException` whose message is 50,000,218 characters long. The message never names the resource path, so a developer does not learn which file is wrong.

Proof: a throwaway host test with an empty, a `3\n`, a `Bad Label` and a 50,000,000 byte resource (`:consumer:testAndroidHostTest`, exit 0, test removed). All four gave `IllegalArgumentException` with a message that states the label rule. A missing resource gives null (the delivered test).

Nothing calls the loader yet, so no app can hit this today. Suggested fix, at the latest with T055: read at most one byte more than the longest label, and wrap the failure in a message that names `CatalogVersionResource.PATH` and does not repeat the content, as `FontVersionResource.read` wraps its failure.

### Minor: two library modules with `catalogVersion` break the app build

`gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/AndroidVersionResources.kt:46`.

Case: an app with no `catalogVersion` depends on two Android libraries that set it (values 4 and 5). `:app:assembleDebug` fails at `:app:mergeDebugJavaResource` with "2 files found with path 'ssrcompose/catalog-version'". AGP's message suggests a `packaging` block, which would pick one value without saying which. The font version does exactly the same (probed with two libraries that declare fonts).

This is a setup the contract rules out ("Only the module that sets `catalogVersion` writes it", meaning one module), so it is not a fault of this delivery. Before this change the same setup built. `docs/limitations.md` does not say to set the version in one module only (`.ai/rules/documentation.md` rule 8). Suggested fix: add one line there, for both versions.

### Nit: one contract line reads as if the loader were still missing

`specs/001-consumer-catalog-bridge/contracts/consumer-api.md:79` says the form without bindings "needs `CatalogVersionLoader` (T047) and the renderer index (T055)". It is not wrong, but the loader now exists and `tasks.md` moved the open work to T055.

## The points to look at first

1. App and library both set `catalogVersion`: the APK builds and the app's value wins (app 3, library 4 gave 3 in debug and release; equal values also build). The font version behaves the same (app `a`, library `b` gave `a`). The app wins without any warning. With only a library setting it, the app gets the library's value.
2. Variants, R8, AAR: `:app:assembleRelease` with `isMinifyEnabled` and `isShrinkResources` (`minifyReleaseWithR8` ran) held the value, and so did debug. The library and multiplatform library AAR tests pass and fail when their plugin block is removed.
3. Loader: see the first finding. Missing gives null. Empty, wrong and very large give an error that states the rule. No crash with a silent message.
4. Caches and incremental: with `--configuration-cache --build-cache`, changing the value from 1 to 2 ran `ssrCatalogVersionDebug` again and both APKs held 2. Going back to 1 took the task FROM-CACHE and the debug APK held 1. Removing `catalogVersion` left no entry in the APK.
5. Rename: `git grep "AndroidFontVersions"` finds nothing. `addFontVersion` is the only near match and is right. `AndroidFontVersionTest` passes.

## The checks

1. Scope: each file of the brief's table is done. The one addition, `CatalogVersionResourceStepTest`, is tests first and is explained in the worker's report. Nothing else changed.
2. Callers and readers: the only reader of the resource is the loader, and nothing calls it. `SsrComposePlugin` is the only caller of the renamed class. The font tasks are registered as before.
3. Faults suspected: probed with a throwaway multi module project and a throwaway test, outside the branch and removed.
4. Tests: every new test was broken once and failed for the reason in its name (table below). All edits were reversed and `git status` was clean.
5. Commits: `a453698`, `f3a0247` and `1b9bd79` each pass their modules' tests and detekt alone.
6. Rules: no `!!`, `synchronized`, `java.util.concurrent` or `@Suppress` in the added lines. Commit messages are one line with no trailer, and author and committer are the repository owner.
7. Documents: the contract row and the lines of T040, T047 and T054 match the code, and the three boxes stay open. See the second finding and the nit.

## Breaks

| Break | Failed test and assertion |
|---|---|
| `write` adds a newline | written and read, `IllegalArgumentException` at `CatalogVersionResourceTest.kt:14` |
| `read` returns a fixed version on failure | bytes that are no version, `CatalogVersionResourceTest.kt:32` |
| step does not clear the folder | nothing else is left, `CatalogVersionResourceStepTest.kt:23` |
| step ignores a bad version | the step fails, `CatalogVersionResourceStepTest.kt:35` |
| loader returns null | the resource, `CatalogVersionLoaderTest.kt:33` |
| loader throws on a null stream | no resource, `IllegalStateException` at `CatalogVersionLoaderTest.kt:21` |
| folder not added to `variant.sources.resources` | APK and both AAR tests, `AndroidCatalogVersionTest.kt:27`, `:39`, `:51` |
| no library and no multiplatform block, and a default version written for every module | both AAR tests at `:39`, `:51`, and no `catalogVersion` at `:63` |

## Commands

Gradle ran after `export LANG=C.UTF-8 LC_ALL=C.UTF-8`, with an init script outside the repository that points at the Maven Central mirror.

| Command | Exit |
|---|---|
| first `:gradle-plugin:functionalTest`, without the mirror | 1, `kotlin-reflect` not found on Maven Central |
| `:gradle-plugin:functionalTest --tests '*AndroidCatalogVersionTest' --tests '*AndroidFontVersionTest'` on the head | 0 |
| on `a453698`: `:core:jvmTest :core:testAndroidHostTest :core:detekt` | 0 |
| on `f3a0247`: `:tooling:test :tooling:detekt :gradle-plugin:detekt :gradle-plugin:test` | 0 |
| on `1b9bd798`: `:consumer:testAndroidHostTest :consumer:detekt` | 0 |
| `:gradle-plugin:functionalTest --continue` on the head | 0 (66 tests, 0 failures) |
| `build -x functionalTest --continue --configuration-cache` on the head | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" failed, which is expected as root |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Open questions

None.
