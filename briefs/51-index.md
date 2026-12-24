Crew role: worker · Dispatched by: engineering-manager · Item: #51 (part 4 of 5, ssrCatalogIndex)

# Goal and why

A server build makes the index of each held catalog from the saved copy, so the compiler creates the bridges with no manual step. The step exists in `tooling`. No task runs it, and today only tests place an index.

# Size and reason

About 430 changed lines: task and registration 100, fixtures and existing tests 180, new tests 140, texts 10. Most of the risk is in the existing tests.

# Skills

`build-and-verify`. `system-architecture` before you change what the compile task tracks.

# Facts and decisions

### Base, branch and machine

- Read `common.md` of the branch `crew/cloud-briefs` first: `git fetch origin crew/cloud-briefs`, then `git show origin/crew/cloud-briefs:common.md`.
- Base: the newest commit of `main` that holds all of these. Check each with `git cat-file -e origin/main:<path>` and stop when one is missing: `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/CatalogServerTasks.kt` and `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/CatalogSizeCaps.kt` (brief 3), `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogIndexStep.kt`.
- Your branch: `feat/51/index`. Your report branch: `crew/report-51-index`.
- Line numbers in this brief are from `main` at `fb75ea90` plus the branches of #49 and #50. They may have moved by a few lines.

### The step

`tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogIndexStep.kt:24`:

```kotlin
public fun run(catalogFolder: File, indexFile: File, sizeCap: SizeCap = SizeCap.DEFAULT)
```

It reads and checks the saved catalog in `catalogFolder` (`manifest.json` and the parts) and writes the index. It throws `CatalogFileException` for a catalog that is not valid and `IOException` for a missing file. It does not throw `StepException`, so `runStep` does not cover it: catch these two in the task and throw `GradleException`.

### The Gradle plugin today, in `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/`

- No task makes the index. `CatalogIndexes.kt:12` names it: `build/ssr/index/<version>.index`.
- `SsrSubpluginOptions.kt:36-52` passes that path to the compiler as an internal option. It stays.
- `SsrComposePlugin.kt:65-80` adds the index files as compile inputs from `project.provider { }`. That carries no task dependency. Take each file from the output of its index task, so the compile depends on it.
- `catalog-model` is already a dependency of `gradle-plugin` (`gradle-plugin/build.gradle.kts:14`).
- Saved catalogs are in `ssr/catalogs/<version>/`, written by `ssrCatalogSync` (brief 3). `CatalogSizeCaps.kt` (brief 3) turns `catalogFileSizeLimit` into a `SizeCap`.
- A catalog version is 1 or more lowercase letters, digits, dots, hyphens and underscores (`core/.../label/FolderLabelRule.kt:18-33`), so it is safe in a task name. `CatalogVersion(value)` checks it.

### Decisions

- One `@CacheableTask` per held catalog, `ssrCatalogIndex<version>`, such as `ssrCatalogIndex3`. No aggregate.
- Inputs: the files of `ssr/catalogs/<version>/` (`@InputFiles`, `PathSensitivity.RELATIVE`) and the size limit. Output: the index file (`@OutputFile`). The folder itself is `@Internal`, since a missing `@InputDirectory` fails with a message from Gradle that helps nobody.
- With no saved `manifest.json`, the task fails with `No saved catalog of version 3 in <folder>. Run ssrCatalogSync.`
- The task never fetches and never reads the lock file. Verify does that.
- It must run after `ssrCatalogSync` when both are asked for (`mustRunAfter`), not depend on it.
- Register after evaluation, next to the other server catalog tasks. A version that `CatalogVersion` refuses, or one that is declared twice, fails the configuration with a message that names it.

# Files to change

| File | Change |
|---|---|
| `gradle-plugin/.../gradle/tasks/CatalogIndexTask.kt` | new |
| `gradle-plugin/.../gradle/CatalogServerTasks.kt` | register one per held catalog |
| `gradle-plugin/.../gradle/SsrComposePlugin.kt` | compile inputs from the task outputs |
| `tooling/.../CatalogStepNames.kt` | add `INDEX = "ssrCatalogIndex"` |
| `gradle-plugin/src/functionalTest/kotlin/dev/tonholo/ssrcompose/gradle/ProducerTasksTest.kt` | the tests below |
| `gradle-plugin/src/functionalTest/kotlin/dev/tonholo/ssrcompose/gradle/testing/FixtureIndexes.kt` | replace by saved catalogs written with `FixtureCatalogs.kt` (brief 3), with the same two shapes: `withoutComponents(marker)` and `withComponents(names, changedComponent)` |
| `testing/NamedBridgeFixture.kt:19`, `NamedBridgeToolchainTest.kt:26`, `:51`, `:74`, `:93`, `SyncHookTest.kt`, `CatalogRebuildScopeTest.kt:24`, `:57`, `SsrComposeBuildCacheTest.kt:97`, `SsrComposeCompileInputsTest.kt:63`, `:106`, `:121` | they place an index by hand under `build/ssr/index/`. With the task, place a saved catalog under `ssr/catalogs/<version>/` |
| `specs/001-consumer-catalog-bridge/tasks.md` | the line of T047 says `ssrCatalogIndex` was built before. Make it true and leave the box open |

# Exact text or example

Edit a saved part of version 3, then compile: `ssrCatalogIndex3` runs, and `compileKotlin` runs again. `ssrCatalogIndex2` is up to date.

The index of the same catalog has the same bytes in any folder, so the cache serves it.

### Commits

1. `test(gradle-plugin): give the fixtures a saved catalog`: each fixture writes the saved catalog and still places the index by hand, so the commit is green alone.
2. `feat(gradle-plugin): build each catalog index with ssrCatalogIndex`: the fixtures stop placing indexes.

### Messages

For a saved catalog that is not valid or cannot be read: `The saved catalog of version 3 is not valid: <cause>. Run ssrCatalogSync --update.`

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
| `given two held catalogs, when compiled, then each has its own index task run once` | register one task for the first catalog only |
| `given a changed saved part, when compiled again, then its index and the compile run` | declare only `manifest.json` as input and edit the part |
| `given no saved catalog, when compiled, then it fails and names ssrCatalogSync` | let the task skip when the manifest is missing |
| `given a saved catalog that is not valid, when compiled, then the failure names the file` | remove the catch in the task. The test asserts `Run ssrCatalogSync --update` |
| `given a part over catalogFileSizeLimit, when indexed, then it fails` | pass `SizeCap.DEFAULT` |
| `given the same server in two folders, when indexed, then the index is from the cache` | remove `@CacheableTask` |
| `given a version declared twice, when configured, then it fails naming the version` | remove the check |

Every existing functional test stays green. Run the sync and the compile in one command once (`ssrCatalogSync compileKotlin`) with `--configuration-cache`.

# What could go stale

- `SsrComposePluginTest.kt:55-70` compares the index paths in the compiler options. They do not change.
- `CatalogRebuildScopeTest` changes an index to see what recompiles. It must change the saved catalog now and still see the same scope.
- `grep -rn 'indexPath\|FixtureIndexes\|ssr/index' gradle-plugin specs docs`.

# Out of scope

- Any change in `compiler-plugin`, `tooling` other than the constant, or `catalog-model`.
- App side tasks, the version resource (brief 5), T114's `CatalogBuildCacheTest.kt`.

# When stuck

If a fact here does not match the code, take the choice that changes less and write the question in your report. Stop and report when a step of `tooling` named here does not exist or has another signature, or when a test can only pass with `@Suppress`. Put the command, its exit code and the first error in the report.

# Report

`cloud-report.md` on your report branch, as `common.md` says. Give `done`, `partly done` or `stopped`, the commits, each command with its exit code, the red output of each new test, the assertion that failed for each break, what you skipped and why, and your open questions.
