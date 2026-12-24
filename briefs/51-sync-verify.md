Crew role: worker · Dispatched by: engineering-manager · Item: #51 (part 3 of 5, sync and verify)

# Goal and why

A server developer can fetch and pin the catalogs of the app releases with `ssrCatalogSync`, and `check` fails when a saved catalog was changed (FR-014 to FR-016). The steps exist in `tooling`. The Gradle task `ssrCatalogSync` only logs, and there is no verify task.

# Size and reason

About 450 changed lines: two tasks 90, registration and hook 90, fixtures and tests 240, texts 30.

# Skills

`build-and-verify`.

# Facts and decisions

### Base, branch and machine

- Read `common.md` of the branch `crew/cloud-briefs` first: `git fetch origin crew/cloud-briefs`, then `git show origin/crew/cloud-briefs:common.md`.
- Base: the newest commit of `main` that holds all of these. Check each with `git cat-file -e origin/main:<path>` and stop when one is missing: `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogSync.kt`, `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogVerify.kt`, `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/CatalogAppTasks.kt` (briefs 1 and 2, which go first since they also change `SsrComposePlugin.kt` and `tasks.md`).
- Your branch: `feat/51/sync-verify`. Your report branch: `crew/report-51-sync-verify`.
- Line numbers in this brief are from `main` at `fb75ea90` plus the branches of #49 and #50. They may have moved by a few lines.

### The steps, all in `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/`

```kotlin
public class CatalogSync(fetcher: LocationFetcher, savedRoot: File, lockFile: File,
    report: (String) -> Unit, sizeCap: SizeCap = SizeCap.DEFAULT)                     // CatalogSync.kt:16
public fun run(held: List<HeldCatalog>, update: Boolean)                              // CatalogSync.kt:40
public data class HeldCatalog(val version: String, val location: String)              // HeldCatalog.kt:4
CatalogVerify.run(versions: List<String>, savedRoot: File, lockFile: File,
    sizeCap: SizeCap = SizeCap.DEFAULT)                                               // CatalogVerify.kt:24
CatalogStepNames.SYNC                                                                 // "ssrCatalogSync"
```

- `LocationFetcher(baseFolder)` takes `https` addresses and file paths. A relative path is read from `baseFolder`.
- `savedRoot` is `ssr/catalogs` and `lockFile` is `ssr/catalogs.lock`, both in the server project.
- `report` gets messages for the developer. Send them to `logger.warn`.
- Both throw `StepException`. Use `runStep { }`.

### The Gradle plugin today, in `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/`

- `SsrComposePlugin.kt:21-24`: for a producer module, after evaluation, it registers the font tasks and then `SyncHook.register(project = target, alsoOnSync = fontSync)`.
- `SyncHook.kt:25-37`: `ssrCatalogSync` is a stand-in that only logs `ssrCatalogSync stand-in executed`. `:39-48` wires the tasks into the IDE's `afterSync`. Keep that wiring. Make `register` take the list of tasks that run on sync.
- `ProducerSettings.kt:11`: `heldCatalogs: MutableList<HeldCatalogSettings>`, each with `version`, `location` and `bridgePackage` (`HeldCatalogSettings.kt:11-16`).
- `ServerFontTasks.kt:24-59` and `tasks/FontSyncTask.kt`, `FontVerifyTask.kt` are the model, with the `--update` option.
- `SsrComposeExtension.kt:18`: `catalogFileSizeLimit: Property<Long>`, 16 MiB by default. `SizeCap(bytes: Int)` refuses a negative value.

### Decisions

- `ssrCatalogSync` is `@UntrackedTask` and `ssrCatalogVerify` too. Verify is part of `check`. With no `catalog` block both are skipped with a reason: `samples/server` has `producer { }` and no catalog.
- Both get `catalogFileSizeLimit` as a `SizeCap`. A value below 0 or above `Int.MAX_VALUE` fails the task with `catalogFileSizeLimit must be from 0 to 2147483647 bytes, was <value>`. Put the conversion in one function: brief 4 uses it too.
- Keeping reach to `rootProject` for the IDE wiring is out of scope (research.md R6, known limit).
- No setting allows other schemes. Add none.

# Files to change

| File | Change |
|---|---|
| `gradle-plugin/.../gradle/tasks/CatalogSyncTask.kt` | new |
| `gradle-plugin/.../gradle/tasks/CatalogVerifyTask.kt` | new |
| `gradle-plugin/.../gradle/CatalogServerTasks.kt` | new, registration |
| `gradle-plugin/.../gradle/CatalogSizeCaps.kt` | new, the limit as a `SizeCap` |
| `gradle-plugin/.../gradle/SyncHook.kt` | remove the stand-in, take the tasks |
| `gradle-plugin/.../gradle/SsrComposePlugin.kt` | register the server catalog tasks |
| `tooling/.../CatalogStepNames.kt` | add `VERIFY = "ssrCatalogVerify"` |
| `gradle-plugin/src/functionalTest/kotlin/dev/tonholo/ssrcompose/gradle/ProducerTasksTest.kt` | new |
| `gradle-plugin/src/functionalTest/kotlin/dev/tonholo/ssrcompose/gradle/testing/FixtureCatalogs.kt` | new: writes a saved or published catalog with `CatalogBundleWriter.write(Catalog(...))` |
| `gradle-plugin/src/functionalTest/kotlin/dev/tonholo/ssrcompose/gradle/testing/FixtureSources.kt` | `producerBlock` takes a `location`, with today's address as the default |
| `gradle-plugin/src/functionalTest/kotlin/dev/tonholo/ssrcompose/gradle/SyncHookTest.kt` | four tests run the real sync now (the ones at `:52`, `:72`, `:92` and `:114`). Give them a published catalog by file path, or they go to the network |
| `specs/001-consumer-catalog-bridge/research.md` | R6: step 4 of the IDE check names the stand-in message. The task path stays |
| `specs/001-consumer-catalog-bridge/quickstart.md` | `:5` and `:128` call the sync a stand-in |
| `docs/limitations.md` | `:146` says the limit is not wired. Sync and verify use it now. The app's steps still write at most 16 MiB |
| `specs/001-consumer-catalog-bridge/tasks.md` | in the line of T047, name both tasks as built. Leave the box open |

# Exact text or example

A server with `catalog(version = "2") { location = "published/manifest.json" ... }`:

1. `ssrCatalogSync` writes `ssr/catalogs/2/` and `ssr/catalogs.lock`.
2. `ssrCatalogVerify` passes. Change one byte of a saved part: it fails and names the part.
3. Change the published catalog: `ssrCatalogSync` keeps the saved copy and says so. `ssrCatalogSync --update` replaces it.

`location` is read from `held.location.get()`. The addresses of the sync task are a `MapProperty<String, String>` from version to location, as `FontSyncTask.kt:210-211` does.

### Commits

1. `feat(gradle-plugin): sync the held catalogs with ssrCatalogSync`
2. `feat(gradle-plugin): verify the saved catalogs with ssrCatalogVerify`

# Commands


Run all from the repository root, one Gradle command at a time, after `export LANG=C.UTF-8 LC_ALL=C.UTF-8`.

Maven Central may answer 429 here. If it does, write this to `/tmp/mirror.gradle` and add `-I /tmp/mirror.gradle` to each Gradle command:

```groovy
def mirror = 'https://maven-central.storage-download.googleapis.com/maven2/'
def first = { repos -> def m = repos.maven { url = mirror }; repos.remove(m); repos.addFirst(m) }
settingsEvaluated { settings ->
    def plugins = settings.pluginManagement.repositories
    if (plugins.isEmpty()) plugins.gradlePluginPortal()
    first(plugins)
    first(settings.dependencyResolutionManagement.repositories)
}
```

The fixture builds of the functional tests do not see `-I`. Copy the script into both TestKit homes too:

```sh
mkdir -p /tmp/.gradle-test-kit-root/init.d gradle-plugin/build/tmp/functionalTest/work/.gradle-test-kit/init.d
cp /tmp/mirror.gradle /tmp/.gradle-test-kit-root/init.d/
cp /tmp/mirror.gradle gradle-plugin/build/tmp/functionalTest/work/.gradle-test-kit/init.d/
```

| When | Command | Pass |
|---|---|---|
| before each commit that touches `gradle-plugin` main code | `./gradlew :gradle-plugin:detekt :gradle-plugin:test` | exit 0 |
| while you write a functional test | `./gradlew :gradle-plugin:functionalTest --tests '*ProducerTasksTest'` | red first, then exit 0 |
| once, on the last code commit | `./gradlew :gradle-plugin:functionalTest --continue` | exit 0. It takes long, so run it in the background |
| once, on the last code commit | `./gradlew build -x functionalTest --continue --configuration-cache` | only the test `common.md` names fails |
| before the last push | `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check` | exit 0 |

Android works on this kind of machine (`ANDROID_HOME` is set). No device is needed.

# Done

| Test | Break that must make it fail |
|---|---|
| `given a held catalog, when synced, then its files are saved and its manifest is pinned` | keep the stand-in |
| `given a part over catalogFileSizeLimit, when synced, then it fails and saves nothing` | pass `SizeCap.DEFAULT` to the sync |
| `given a limit above the largest size, when synced, then it fails naming the setting` | convert with `toInt()` |
| `given a changed published catalog, when synced with update, then the saved copy changes` | do not pass the option to the step |
| `given a changed saved file, when verified, then it fails naming the file` | verify an empty list of versions |
| `given a saved part over catalogFileSizeLimit, when verified, then it fails` | pass `SizeCap.DEFAULT` to the verify |
| `given a server module, when check is planned, then it runs ssrCatalogVerify and no sync` | remove `addToCheck` |
| `given no catalog block, when sync and verify run, then each is skipped` | remove the skip |
| the existing `afterSync exports both syncs` | leave the catalog sync out of the list |

Run the sync test once with `--configuration-cache`.

# What could go stale

- `grep -rn 'stand-in' gradle-plugin specs docs` must show no text about the sync.
- `SyncHookTest` and every test that uses `producerBlock`.
- `./gradlew -p samples/server tasks` must still configure, since that build has no catalog.

# Out of scope

- `ssrCatalogIndex` (brief 4). The compile still reads an index that the tests place by hand.
- App side tasks, the Isolated Projects limit, a second `idea-ext` version, Android Studio.

# When stuck

If a fact here does not match the code, take the choice that changes less and write the question in your report. Stop and report when a step of `tooling` named here does not exist or has another signature, or when a test can only pass with `@Suppress`. Put the command, its exit code and the first error in the report.

# Report

`cloud-report.md` on your report branch, as `common.md` says. Give `done`, `partly done` or `stopped`, the commits, each command with its exit code, the red output of each new test, the assertion that failed for each break, what you skipped and why, and your open questions.
