# 51-app-tasks-repair

All findings in the brief are repaired. Branch `feat/51/app-tasks-repair`, last code commit `11099cf`, from `545c18667`.

## Commits

- `07b3a41` fix(tooling): read the package after a file annotation that compares values
- `b28ac26` fix(gradle-plugin): let one catalog dump of a project write at a time
- `b16ab99` fix(gradle-plugin): run the catalog check after the dumps of the same build
- `ae89abd` fix(gradle-plugin): say that every compilation shares one saved catalog
- `11099cf` docs: say what the catalog tasks need and what one saved bundle allows

## Per finding

1. Dumps of one project now share a build service (`CatalogDumpLock.kt`, `maxParallelUsages = 1`, the project path in its name). Two modules can still dump at the same time by construction. No test covers two modules.
2. Each check task has `mustRunAfter` on the dump tasks of its project.
3. `skipBalanced` counts `<` and `>` only when the skip starts at `<`.
4. One line in `docs/limitations.md`.
5. `quickstart.md` now says what the tasks need and what `check` does.
6. The descriptions of the check and dump group tasks changed. The bundle one stays, because it names no saved folder.

The nit on `check` of a library without `catalogVersion` was left, as the brief says.

I read `contracts/build-tooling.md` (by search) and `tasks.md` T047. I found no sentence that this change makes wrong.

## Red runs

Overlap test (`...two variants and the configuration cache, when both are dumped, then one at a time`). It uses the Kotlin Multiplatform fixture with the `freeDebug` and `paidDebug` dumps. Each dump logs `start` and `end` and sleeps 2 seconds, so without the service they are certain to overlap. Without the service it failed 10 of 10 runs, each with `java.io.IOException: Cannot move the new content into .../ssr/catalogs/1` (at `CatalogBundleTasksTest.kt:146`). The crash came before the order assertion, so that assertion has not been seen red on its own.

Check and dump in one build. Red before the fix, and again with the `mustRunAfter` line removed after the lock was in: `UnexpectedBuildFailure` at `CatalogBundleTasksTest.kt:168`, `No catalog bundle is saved for the catalog version 3 ... Run ssrCatalogDump to save it.`

Source reader. Before the fix, at `SourceNamesTest.kt:98`: `expected: <[app/Greater.kt, app/Less.kt]> but was: <[Less.kt, Greater.kt]>`. I also added a `@file:Flag<List<Int>>` case to the older skipping test, so that the type argument path is covered. With that path disabled it failed at `SourceNamesTest.kt:83`.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :tooling:test :tooling:detekt :gradle-plugin:test :gradle-plugin:detekt` after each commit | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `11099cf` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" |
| `./gradlew :gradle-plugin:functionalTest --continue` on `11099cf` | 0 (81 tests) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

Maven Central did not serve all artifacts, so I used its Google mirror through an init script outside the repository (also in the TestKit folder under the module's build directory).

## Noticed, not changed

The overlap test needs the Android SDK and sits in `CatalogBundleTasksTest`, which CI runs in the `rest` shard. The classes listed for the `android` shard are in `gradle-plugin/build.gradle.kts`, which was not in the list of files to change.

## Open questions

- Should `CatalogBundleTasksTest`, or the overlap test alone, move to the `android` shard? I left the shard lists as they are.
