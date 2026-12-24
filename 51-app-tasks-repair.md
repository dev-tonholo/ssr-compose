Crew role: worker · Dispatched by: engineering-manager · Item: 51-app-tasks-repair

# Repair the part, bundle, check and dump tasks (#51)

## Goal and why

`ssrCatalogDump` breaks in a module with two variants, because two dumps write one folder at the same time. An independent review found it, with four smaller points. Repair them before the delivery goes on.

## Size and reason

Medium. The fixes are small, but the first one needs a functional test with the configuration cache.

## Skills

`build-and-verify`, `test-driven-development` if you have it, and the rules in `common.md`.

## Facts and decisions

- The review: `git fetch origin crew/report-51-app-tasks-review`, then `git show FETCH_HEAD:cloud-report.md`.
- Your branch: `git checkout -b feat/51/app-tasks-repair origin/feat/51/bundle-check-dump` (head `545c18667`). Add new commits. Do not change the old ones.
- Major finding, `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/CatalogBundleTasks.kt:187`: only one dump of a project may write at a time. Use a shared build service with `maxParallelUsages = 1` that each dump task names with `usesService`. Register it per project (the project path is part of the service name), so two modules still dump at the same time. The last variant still wins. That is a decision.
- Second finding, `CatalogBundleTasks.kt:178`: each check task `mustRunAfter` every dump task of its project.
- Third finding, `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/source/KotlinLiterals.kt:5`: `skipBalanced` counts `<` and `>` only when the skip starts at `<`. A skip that starts at `(`, `[` or `{` ignores both.
- Fourth finding, an extra compilation that is not a test: no code change. Add one line to `docs/limitations.md` in the part on the catalog: a module saves one bundle, so every compilation of it that is not a test has to give the same bundle.
- Fifth finding, `specs/001-consumer-catalog-bridge/quickstart.md:5`: say that the tasks need a `consumer { }` block, that bundle, check and dump need `catalogVersion`, and that `check` compiles every variant and fails until `ssrCatalogDump` has saved a bundle.
- Nit: the descriptions of the group tasks (`CatalogBundleTasks.kt:223`) must not say that each compilation has its own saved folder.
- Leave the nit on `check` of a library without `catalogVersion`.

## Files to change

`gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/CatalogBundleTasks.kt`, one new small file for the build service beside it, its functional test file, `KotlinLiterals.kt` with its test in `tooling/src/test`, `docs/limitations.md`, `quickstart.md`.

## Exact text or example

- Test 1: "given a library with two variants and the configuration cache, when both catalogs are dumped, then the saved folder is complete". The review saw 3 of 19 runs fail, so one run is not a proof. Make the test certain: check that the two dumps never overlap, for example from the start and end that each task writes in the build output, or run the dump ten times in one test build directory when that stays under a minute. Say in the report which one you took and how often the test failed without the service in ten runs.
- Test 2: "given no saved bundle, when check and dump run in one build, then the check reads the new bundle".
- Test 3: for `@file:Flag(2 > 1)` and `@file:Flag(1 < 2)` before the package line, the reader finds the package.

## Commands

- `./gradlew :tooling:test :tooling:detekt :gradle-plugin:test :gradle-plugin:detekt` after each commit, exit 0.
- `./gradlew :gradle-plugin:functionalTest` once at the end, exit 0.
- `python3 .ai/scripts/check-links.py`, exit 0.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

Each test failed before its fix, and the report shows how. The commands pass. The branch is pushed.

## What could go stale

`specs/001-consumer-catalog-bridge/contracts/build-tooling.md` and `tasks.md` T047 describe the tasks. Read both, and correct a sentence only if your change makes it wrong.

## Out of scope

The server tasks (sync, verify, index), the merge of catalogs, pull requests.

## When stuck

If a build service does not stop the overlap, stop and report what you saw.

## Report

As `common.md` says, `crew/report-51-app-tasks-repair`: the head, what you did for each finding, the red runs, the commands with their exit codes.
