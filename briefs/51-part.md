Crew role: worker · Dispatched by: engineering-manager · Item: #51 (part 1 of 5, ssrCatalogPart)

# Goal and why

Every module that applies the plugin and has marked composables gets its part of the catalog from the build, with `ssrCatalogPart`. The step exists in `tooling`. No Gradle task runs it, and nothing makes the list of source files it needs. The later briefs build the bundle from this output.

# Size and reason

About 580 changed lines: source names with tests 200, task and registration 160, functional tests 200, texts 20. It touches compile task outputs, variants and the build cache. If it goes over 600, finish the commit you are in, and report what is left.

# Skills

`build-and-verify` for every build and test. `system-architecture` before you judge a module boundary.

# Facts and decisions

### Base, branch and machine

- Read `common.md` of the branch `crew/cloud-briefs` first: `git fetch origin crew/cloud-briefs`, then `git show origin/crew/cloud-briefs:common.md`.
- Base: the newest commit of `main` that holds all of these. Check each with `git cat-file -e origin/main:<path>` and stop when one is missing: `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogPartStep.kt`, `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/PartNames.kt`, `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogStepNames.kt`.
- Your branch: `feat/51/part-task`. Your report branch: `crew/report-51-part-task`.
- Line numbers in this brief are from `main` at `fb75ea90` plus the branches of #49 and #50. They may have moved by a few lines.

### The step

`tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogPartStep.kt:31`:

```kotlin
public fun run(partName: PartName, fragmentsFolder: File, sources: Set<String>, outputFolder: File)
```

- It empties `outputFolder`, then writes `<partName>.part.json`. A module with no marked composable gets no file.
- It throws `StepException` when `fragmentsFolder` is missing.
- `sources` names every source file of the compilation "by the folders of its package and its file name, with `/` between them, such as `app/home/Banner.kt`". A fragment whose source is not in it is left out.
- The compiler makes the name like this (`compiler-plugin/.../consumer/MarkedComposables.kt:230-233`): the segments of the file's package, then the file's name, joined with `/`. A file with no package gives the file name alone. The folders on disk do not matter. A backticked segment `` `fun` `` gives `fun`.

### Part names

`PartNames.kt:18` has `public fun fromModulePath(modulePath: String): PartName`, which throws `StepException`. `PartName(value)` throws `IllegalArgumentException` for a name that is empty, over 64 characters, holds anything but `a-z`, `0-9` and `-`, or is a Windows device name (`catalog-model/.../model/PartName.kt`). A name the developer set is used as it is, never lowercased. The setting is `ssrCompose { consumer { partName = "payment" } }` (`ConsumerSettings.kt:17`).

### The Gradle plugin today

All in `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/`.

- `SsrComposePlugin.kt:42-51`: `applyToCompilation(kotlinCompilation)` runs for every Kotlin compilation. `:82-104` shows how to reach the compile task and its `sources` (`KotlinCompileTool.sources`).
- `SsrSubpluginOptions.kt:27-34`: the fragments folder is `build/ssr/fragments/<targetName>/<compilationName>`, passed as an `InternalSubpluginOption`, so Gradle does not know it. `targetName` is empty for a Kotlin JVM module, so the folder is `build/ssr/fragments/main`.
- `SsrComposeExtension.kt:42`: `isConsumerConfigured()`.
- `FontTaskSetup.kt:12-28`: how a step is described and skipped with a reason. `tasks/StepFailures.kt:6`: `runStep { }` turns `StepException` into `GradleException`.
- `tasks/FontBundleTask.kt:15-33` is the model of a cacheable task.
- Compilations seen (research.md R8c): `main` and `test` in JVM modules, `freeDebug` and `freeDebugUnitTest` in Android ones, `main` and `hostTest` with `com.android.kotlin.multiplatform.library`.

### Decisions

- Declare the fragments folder as an output directory of the compile task, only for a consumer module (#151). Gradle then makes the folder before the compile runs and restores it from the cache. Use one function for the folder path, shared by the option and the output.
- A compilation with no source runs no compile, so no folder is made. The part task makes the folder itself only when its sources are empty. In every other case a missing folder stays an error.
- One task for each compilation that is not a test and not of platform type `common`: `ssrCatalogPart<Target><Compilation>`, each word capitalised, such as `ssrCatalogPartMain`, `ssrCatalogPartDebug`, `ssrCatalogPartAndroidFreeDebug`. A compilation is a test when its name is `test`, is `testFixtures`, or ends with `Test` or `TestFixtures`. A name that only contains `test`, such as the flavor `contestDebug`, is not one.
- `ssrCatalogPart` is a task with no action that depends on all of them. Register it only in a consumer module.
- Not checked: whether Kotlin calls `applyToCompilation` before or after the `ssrCompose` block is read. So decide everything lazily: register in `applyToCompilation`, and skip with a reason when the module is not a consumer. Give the aggregate its dependencies with a lazy value, so a compilation added later is still in it.
- Output folder of a part task: `build/ssr/part/<targetName>/<compilationName>`.
- Inputs of the task: the fragments folder and the source files, both `PathSensitivity.RELATIVE`, and the part name. `contracts/build-tooling.md` says the only inputs are the fragments and the part name, which is older than #152. Change that sentence.

# Files to change

| File | Change |
|---|---|
| `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/SourceNames.kt` | new, `public object SourceNames { public fun of(sources: Collection<File>): Set<String> }` |
| `tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/SourceNamesTest.kt` | new |
| `tooling/.../PartNames.kt` | add `public fun of(modulePath: String, partName: String?): PartName` |
| `tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/PartNamesTest.kt` | two tests |
| `tooling/.../CatalogStepNames.kt` | add `public const val PART: String = "ssrCatalogPart"` |
| `gradle-plugin/.../gradle/tasks/CatalogPartTask.kt` | new, `@CacheableTask` |
| `gradle-plugin/.../gradle/CatalogAppTasks.kt` | new, registration |
| `gradle-plugin/.../gradle/CatalogFragments.kt` | new, the folder of a compilation |
| `gradle-plugin/.../gradle/SsrSubpluginOptions.kt`, `SsrComposePlugin.kt` | use it, declare the output, register |
| `gradle-plugin/src/functionalTest/kotlin/dev/tonholo/ssrcompose/gradle/ConsumerTasksTest.kt` | new |
| `gradle-plugin/src/functionalTest/kotlin/dev/tonholo/ssrcompose/gradle/CatalogVariantPartTest.kt` | new, one test |
| `gradle-plugin/build.gradle.kts` | add `CatalogVariantPartTest` to `androidShardClasses` (`:66-70`) |
| `specs/001-consumer-catalog-bridge/contracts/build-tooling.md` | the row of `ssrCatalogPart`: its inputs |
| `specs/001-consumer-catalog-bridge/design/R4-fragments-and-manifest.md` | the folder is now a compile output, the sources come from the package lines |
| `specs/001-consumer-catalog-bridge/tasks.md` | in the line of T047, name `ssrCatalogPart` as built. Leave the box open |

# Exact text or example

### Source names

`SourceNames.of` reads only `.kt` files and only as far as it needs: it skips a shebang line, blank space, line comments, block comments (they nest in Kotlin) and `@file:` annotations with their arguments, which may hold strings with brackets and quotes. If the next word is `package`, it reads the dotted name. Otherwise the file has no package. Never read a whole file into memory for this. Do not use a regular expression over the whole text.

| File content | File name | Result |
|---|---|---|
| `package app.home` | `Banner.kt` | `app/home/Banner.kt` |
| no `package` line | `Banner.kt` | `Banner.kt` |
| a comment `/* package wrong /* nested */ */`, then `package app` | `A.kt` | `app/A.kt` |
| `@file:JvmName(")package x")`, then `package app` | `A.kt` | `app/A.kt` |
| `` package app.`fun` `` | `A.kt` | `app/fun/A.kt` |
| `package app` | `Notes.java` | left out |

### Messages

For an invalid `partName`: `The part name "Pay_ment" of the module :feature:pay is not valid: <cause>. Set another partName in that module`.

### Commits

1. `feat(tooling): name the sources of a compilation as its fragments do`
2. `feat(tooling): take the part name a developer set`
3. `feat(gradle-plugin): write a module's catalog part with ssrCatalogPart`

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
| before each commit in `tooling` | `./gradlew :tooling:test :tooling:detekt` | exit 0 |
| before each commit that touches `gradle-plugin` main code | `./gradlew :gradle-plugin:detekt :gradle-plugin:test` | exit 0 |
| while you write a functional test | `./gradlew :gradle-plugin:functionalTest --tests '*ConsumerTasksTest'` | red first, then exit 0 |
| once, on the last code commit | `./gradlew :gradle-plugin:functionalTest --continue` | exit 0. It takes long, so run it in the background |
| once, on the last code commit | `./gradlew build -x functionalTest --continue --configuration-cache` | only the test `common.md` names fails |
| before the last push | `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check` | exit 0 |

Android works on this kind of machine (`ANDROID_HOME` is set). No device is needed.

# Done

Each row is a test that failed before the code and fails again with the break.

| Test | Break that must make it fail |
|---|---|
| `given files with packages, when named, then each name is its package folders and file name` | use the parent folder of the file for the package |
| `given comments and file annotations before the package, when named, then they are skipped` | stop at the first line that is not blank |
| `given a set part name that is not valid, when named, then it fails naming the module and partName` | call `PartName(value)` with no catch |
| `given a set part name, when named, then it wins over the module path` | ignore `partName` |
| `given a marked composable, when ssrCatalogPart runs, then the module's part holds it` | pass an empty set of sources |
| `given no marked composable, when ssrCatalogPart runs, then it passes and writes no part` | remove the output declaration of the fragments folder |
| `given a marked file outside its package folder, when the part runs, then it is in the part` | name sources by their path under the source folder |
| `given a deleted marked file, when the part runs again, then its composable is gone` | build the set of sources from the fragment file names |
| `given a deleted fragments folder, when the part runs again, then it holds the composable` | remove the output declaration of the fragments folder |
| `given an invalid partName, when the part runs, then the build fails and names partName` | call `PartName(value)` in the task |
| `given the same module in two folders, when the second runs, then the part is from the cache` | remove `@CacheableTask` |
| `given a server module, when ssrCatalogPartMain runs, then it is skipped` | remove the skip for a module that is not a consumer |
| `given two flavors, when each variant's part is built, then each holds only its own composables` | give every part task the folder of the first compilation |

The first test of the part also runs twice with `--configuration-cache` and the second run reuses it. For a root module the part is `build/ssr/part/main/root.part.json`.

Fixtures: in `ConsumerTasksTest` use `FixtureProject` with `FixtureSources.CONSUMER_BLOCK`, `COMPOSABLE_STAND_IN` and `MARKED_COMPOSABLE_SOURCE`, as `SsrComposePluginTest.kt:23-30` does. In `CatalogVariantPartTest` use `KmpAndroidFixtureProject` with `KmpAndroidSources`, as `KmpAndroidFragmentsTest.kt` does.

# What could go stale

- `SsrComposePluginTest` and `SsrComposeCompileInputsTest` read the compiler options and task inputs. Run the whole functional suite.
- `KmpAndroidFragmentsTest` asserts the fragments paths. The paths do not change.
- `testing/VariantPart.kt` says the real merge is "a later task". Leave the helper, fix that sentence in its KDoc.
- `grep -rn 'ssrCatalogPart' specs docs` lists the texts that describe the step.

# Out of scope

- Bundle, check and dump (brief 2), sync and verify (3), index (4), the version resource (5).
- Parts of other modules (T105), renderer entries (T055), a version per variant (T092), `mode=check`.
- Giving `catalogFileSizeLimit` to the part step. It writes with the fixed 16 MiB cap.
- Any change in `compiler-plugin` or `catalog-model`.

# When stuck

If a fact here does not match the code, take the choice that changes less and write the question in your report. Stop and report when a step of `tooling` named here does not exist or has another signature, or when a test can only pass with `@Suppress`. Put the command, its exit code and the first error in the report.

# Report

`cloud-report.md` on your report branch, as `common.md` says. Give `done`, `partly done` or `stopped`, the commits, each command with its exit code, the red output of each new test, the assertion that failed for each break, what you skipped and why, and your open questions.
