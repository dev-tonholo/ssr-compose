Crew role: worker · Dispatched by: engineering-manager · Item: 51-server-tasks-repair

# Repair the sync, verify and index tasks (#51)

## Goal and why

An independent review found five cases where a server build fails or saves a broken catalog, though the developer did nothing wrong. Repair them before the delivery goes on.

## Size and reason

Medium. Four small fixes in the Gradle plugin and one in `tooling`, each with a test.

## Skills

`build-and-verify`, `test-driven-development` if you have it, and the rules in `common.md`.

## Facts and decisions

- The review: `git fetch origin crew/report-51-server-tasks-review`, then `git show FETCH_HEAD:cloud-report.md`. Each finding names file, line, case and fix.
- Your branch: `git checkout -b feat/51/server-tasks-repair origin/feat/51/index` (head `165f7d662`). Add new commits. Do not change the old ones.
- Finding 1: pass the location as a provider, `task.catalogs.put(it.version, it.location)`, so only a sync that runs reads it. The old brief asked for `location.get()`. That was a mistake of the brief.
- Finding 2: `ssrCatalogVerify` gets `mustRunAfter(sync)`.
- Finding 3: give each run its own staging and backup folder in `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/output/OutputFolder.kt`, as `LockFile.write` does with its file. The last run that ends wins, and the saved folder is always the whole result of one run. A folder that a crashed run left behind must not stay for ever: clean up what is older than one hour, or say in the report why another way is better. The font steps use the same class, so their tests must stay green without a change.
- Finding 4: the index outputs are inputs of the kapt stubs tasks too.
- Finding 5: keep the plugin's own message for a module with both blocks, with `.filter { extension.isProducerConfigured() }` before the `map`.
- Minor points to do: the message of the index task for a file it cannot write and for a part over `catalogFileSizeLimit` must not tell the developer to run `ssrCatalogSync --update`. Rename the test `..., then the failure names the file` so that it says what it asserts. Remove the comment on `catalogFolder` in `CatalogIndexTask.kt` and make the code say it.
- Leave the other minor points and the questions. An address stays in `ssr/catalogs.lock` as declared until the owner decides.

## Files to change

`CatalogServerTasks.kt`, `SsrComposePlugin.kt`, `tasks/CatalogIndexTask.kt` in `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/`, `OutputFolder.kt`, and their tests (`ProducerTasksTest`, `ProducerIndexTasksTest`, the test of `OutputFolder`).

## Exact text or example

- "given a location from a variable that is not set, when the module compiles with a saved catalog, then the build passes"
- "given a new version without a saved copy, when sync and check run in one build, then verify reads the new copy", with the configuration cache
- "given two runs that write one folder, when the first ends last, then the folder holds one whole result". Two runs that meet at a fixed point, with no sleep.
- "given a server with kapt, when only the stubs are generated, then the index is there"
- "given a module with a consumer and a producer block, when it compiles, then the failure says to keep one"

## Commands

- `./gradlew :tooling:test :tooling:detekt :gradle-plugin:test :gradle-plugin:detekt` after each commit, exit 0.
- `./gradlew :gradle-plugin:functionalTest --continue` once at the end, exit 0.
- `python3 .ai/scripts/check-links.py`, exit 0.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

Each of the five tests failed before its fix, and the report shows the failure. The commands pass. The branch is pushed.

## What could go stale

`docs/limitations.md` and `specs/001-consumer-catalog-bridge/contracts/build-tooling.md` describe the tasks. Correct a sentence only when your change makes it wrong.

## Out of scope

The app tasks (part, bundle, check, dump), which another worker repairs now, `CatalogBundleTasks.kt`, pull requests.

## When stuck

If finding 4 needs a kapt dependency that the fixtures do not have, add it to the version catalog of the fixture only. If that does not work in two tries, leave the finding out and report what you saw.

## Report

As `common.md` says, `crew/report-51-server-tasks-repair`: the head, what you did for each finding, the red runs, the commands with their exit codes.
