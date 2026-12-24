Crew role: worker · Dispatched by: engineering-manager · Item: #51 (part 2 of 5, bundle, check and dump)

# Goal and why

An app developer can save the catalog of a release with `ssrCatalogDump`, and `check` fails when a marked composable changes without a new version (FR-010). The three steps exist in `tooling`. No Gradle task runs them.

# Size and reason

About 450 changed lines: three task classes 110, registration 90, tests 220, texts 30. It follows the font tasks and brief 1.

# Skills

`build-and-verify`.

# Facts and decisions

### Base, branch and machine

- Read `common.md` of the branch `crew/cloud-briefs` first: `git fetch origin crew/cloud-briefs`, then `git show origin/crew/cloud-briefs:common.md`.
- Base: the newest commit of `main` that holds all of these. Check each with `git cat-file -e origin/main:<path>` and stop when one is missing: `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/tasks/CatalogPartTask.kt` (brief 1), `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogCheck.kt`, `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogDump.kt`.
- Your branch: `feat/51/bundle-check-dump`. Your report branch: `crew/report-51-bundle-check-dump`.
- Line numbers in this brief are from `main` at `fb75ea90` plus the branches of #49 and #50. They may have moved by a few lines.

### What exists after brief 1

`gradle-plugin/.../gradle/CatalogAppTasks.kt` registers one `ssrCatalogPart<Target><Compilation>` for each non-test compilation and the aggregate `ssrCatalogPart`. `tasks/CatalogPartTask.kt` writes `<partName>.part.json` into its output folder, or nothing for a module with no marked composable. Read both first. This brief follows their shape.

### The steps, all in `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/`

```kotlin
CatalogBundleStep.run(catalogVersion: String, partFiles: List<File>, outputFolder: File)  // CatalogBundleStep.kt:29
CatalogCheck.run(bundleFolder: File, savedRoot: File, version: String)                    // CatalogCheck.kt:12
CatalogDump.run(bundleFolder: File, savedRoot: File, version: String)                     // CatalogDump.kt:14
```

- The bundle step empties its output, then writes `manifest.json` and one file per part. No part file gives a manifest with no parts.
- `savedRoot` is the folder of all saved bundles, `ssr/catalogs`. Each version has a folder in it.
- The check fails with `No catalog bundle is saved for the catalog version 3 in <folder>. Run ssrCatalogDump to save it.`, or names each file that differs and says to raise the version.
- The check compares whatever is in `bundleFolder`. An empty folder would name every saved file. So the check task must take its folder from the output of the bundle task, never from a path.
- All three throw `StepException`. Use `runStep { }` (`gradle-plugin/.../tasks/StepFailures.kt:6`).

### Settings

- `ConsumerSettings.kt:11-14`: `catalogVersion: Property<String>` and `catalogDir: DirectoryProperty`. `catalogDir` has no default. Give it `ssr/catalogs` in the project folder.
- Only the module that sets `catalogVersion` bundles, checks and dumps (`contracts/build-tooling.md`, the app's table). In any other module the three tasks are skipped with a reason.
- Every variant uses the project's `catalogVersion`. A version per variant is T092.

### The model

`AppFontTasks.kt:16-40` registers bundle, check and dump and adds the check to `check`. `tasks/FontCheckTask.kt:50-69` and `FontDumpTask.kt` are `@UntrackedTask`, with the bundle folder as `@InputDirectory` and the saved folder as `@Internal`. `FontTaskSetup.kt:24-28` is `addToCheck`.

### Decisions

- Per compilation: `ssrCatalogBundle<Suffix>`, `ssrCatalogCheck<Suffix>`, `ssrCatalogDump<Suffix>`, with the suffix of brief 1. Aggregates with the plain names depend on all of them.
- `check` depends on the aggregate `ssrCatalogCheck`, never on a dump.
- The bundle task is `@CacheableTask`. Its inputs are the version (`@Input`), its part files (`@InputFiles`, `PathSensitivity.NAME_ONLY`) and nothing else. Make the part files a `ConfigurableFileCollection` named `partFiles`: T105 adds the parts of other modules to it. Fill it with the `.json` files of the output of the part task of the same compilation, so the dependency comes with it.
- Output folder: `build/ssr/bundle/<targetName>/<compilationName>`.
- Two variants of one module dump into the same folder, and the last wins. That is accepted until T092: the check then fails for a variant that differs.

# Files to change

| File | Change |
|---|---|
| `tooling/.../CatalogStepNames.kt` | add `CHECK = "ssrCatalogCheck"`. `BUNDLE`, `DUMP` and `PART` exist |
| `gradle-plugin/.../gradle/tasks/CatalogBundleTask.kt` | new |
| `gradle-plugin/.../gradle/tasks/CatalogCheckTask.kt` | new |
| `gradle-plugin/.../gradle/tasks/CatalogDumpTask.kt` | new |
| `gradle-plugin/.../gradle/CatalogAppTasks.kt` | register the three, add the check to `check`. Split the file if detekt asks |
| `gradle-plugin/.../gradle/ConsumerSettings.kt` | the default of `catalogDir`. It needs an injected `ProjectLayout`, or set the convention where the extension is made (`SsrComposePlugin.kt:18`) |
| `gradle-plugin/src/functionalTest/kotlin/dev/tonholo/ssrcompose/gradle/ConsumerTasksTest.kt` | the tests below |
| `specs/001-consumer-catalog-bridge/tasks.md` | in the line of T047, name the three tasks as built. Leave the box open |
| `specs/001-consumer-catalog-bridge/quickstart.md` | `:5` and `:128` say the dump does not work. Say what works now |
| `docs/limitations.md` | add, among the current limits: until T105 the bundle holds only the parts of the module that sets `catalogVersion` |

# Exact text or example

A consumer module with one marked composable and `catalogVersion = "3"`:

1. `ssrCatalogCheck` fails and says to run `ssrCatalogDump`. `ssr/` does not exist after it.
2. `ssrCatalogDump` writes `ssr/catalogs/3/manifest.json` and `ssr/catalogs/3/root.part.json`.
3. `ssrCatalogCheck` passes.
4. Add a parameter to the composable: `ssrCatalogCheck` fails and names `manifest.json` and `root.part.json`.

### Commits

1. `feat(gradle-plugin): bundle the catalog of an app with ssrCatalogBundle`
2. `feat(gradle-plugin): check and save the catalog bundle`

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
| while you write a functional test | `./gradlew :gradle-plugin:functionalTest --tests '*ConsumerTasksTest'` | red first, then exit 0 |
| once, on the last code commit | `./gradlew :gradle-plugin:functionalTest --continue` | exit 0. It takes long, so run it in the background |
| once, on the last code commit | `./gradlew build -x functionalTest --continue --configuration-cache` | only the test `common.md` names fails |
| before the last push | `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check` | exit 0 |

Android works on this kind of machine (`ANDROID_HOME` is set). No device is needed.

# Done

| Test | Break that must make it fail |
|---|---|
| `given no marked composable, when bundled, then the manifest lists no part` | skip the bundle task when there is no part file |
| `given no saved bundle, when checked, then it fails, names ssrCatalogDump and writes nothing` | make the check dump when nothing is saved |
| `given a dumped bundle, when checked, then it passes and catalogDir defaults to ssr/catalogs` | change the default folder of the dump only |
| `given a set catalogDir, when dumped, then the bundle is saved there` | always use `ssr/catalogs` |
| `given a changed composable and the same version, when checked, then it fails naming the part` | take the bundle folder of the check from a path with no task dependency |
| `given an app module, when check is planned, then it runs ssrCatalogCheck and no dump` | remove `addToCheck` |
| `given a module with no catalogVersion, when the bundle steps run, then each is skipped` | remove the skip |
| `given the same app in two folders, when the second bundles, then it is from the cache` | remove `@CacheableTask` |

The changed composable test must run the check on a project that was built before the change, so a stale bundle would pass. That is the proof that a check builds its bundle first.

# What could go stale

- `FontAppTasksTest.kt:88-98` plans `check` of a consumer module. It must stay green.
- `AndroidModuleFixture` and `KmpAndroidFixtureProject` set `catalogVersion`. Their builds must not start to run a check. Run the whole functional suite.
- `grep -rn 'ssrCatalogDump\|ssrCatalogCheck' specs docs README.md`.

# Out of scope

- Sync and verify (brief 3), index (4), the version resource (5).
- Parts of other modules (T105) and `MultiModuleCatalogTest.kt`. The renderer index (T055). A version per variant (T092).
- Giving `catalogFileSizeLimit` to the bundle step.

# When stuck

If a fact here does not match the code, take the choice that changes less and write the question in your report. Stop and report when a step of `tooling` named here does not exist or has another signature, or when a test can only pass with `@Suppress`. Put the command, its exit code and the first error in the report.

# Report

`cloud-report.md` on your report branch, as `common.md` says. Give `done`, `partly done` or `stopped`, the commits, each command with its exit code, the red output of each new test, the assertion that failed for each break, what you skipped and why, and your open questions.
