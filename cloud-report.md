CHANGES REQUESTED

Review of 51-app-tasks, `0c60b932a..545c18667`. One major finding blocks it.

## Findings

### Major: the dump tasks of one module run at the same time into one folder

`gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/CatalogBundleTasks.kt:187`

With the configuration cache, tasks of one project run in parallel. Every `ssrCatalogDump<Suffix>` writes `ssr/catalogs/<version>` through the same `.<version>.staging` and `.<version>.previous` folders (`OutputFolder.replace`). This needs no special setup. Debug and release are enough.

- Android library with `debug` and `release`, `ssrCatalogDump --configuration-cache` in a loop: 3 of 19 runs failed (`Cannot move aside .../catalogs/1`, `NoSuchFileException .../.1.previous`).
- Kotlin Multiplatform with two flavors (four variants): the first run and 3 of the next 8 failed. After one failed run the saved folder held `manifest.json` and no part file. So the committed folder can be left broken.
- The same Android library with `--no-configuration-cache`: 0 of 15 failed.
- No test dumps a module with two compilations, so the suite does not see it.

Suggested fix (not tried): let only one dump of a project write at a time, for example with a shared build service with `maxParallelUsages = 1`, or make one dump task per project that takes every bundle folder. Add a test with two variants.

The brief accepts that the last variant wins. It does not accept a crash or half a bundle.

### Minor: a check and a dump in one command have no order

`CatalogBundleTasks.kt:178`. With no saved bundle and `--configuration-cache`, `ssrCatalogCheck ssrCatalogDump`, `ssrCatalogDump ssrCatalogCheck` and `check ssrCatalogDump` each failed 6 of 6 with `No catalog bundle is saved`. `build ssrCatalogDump` passed in one run, with the dump first. So the result depends on the task graph, not on the command. The check can also read the folder while the dump swaps it (not reproduced). Suggested fix: the check tasks `mustRunAfter` the dump tasks. The worker's report names this.

### Minor: the source reader loses components when a file annotation holds `<` or `>`

`tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/source/KotlinLiterals.kt:5`. `skipBalanced` counts `<` and `>` as brackets inside annotation arguments. With `@file:flags.Flag(2 > 1)` or `@file:flags.Flag(1 < 2)` before `package app.compared`, the compiler wrote fragments for `app/compared/Cond.kt` and `app/lesser/Less.kt`, the dump passed, and neither composable was in `root.part.json`. No error and no warning. It is minor only because such an annotation is very unusual. Suggested fix: count `<` and `>` only when the skip starts at `<` (the type arguments).

### Minor: a module with an extra compilation that is not a test can never pass `check`

`CatalogAppTasks.kt:69`. A JVM app with `kotlin.target.compilations.create("benchmark")` and no source in it: the benchmark bundle has no parts, the main bundle has one, both use one saved folder. `ssrCatalogDump` passed and then `ssrCatalogCheckBenchmark` failed. Whichever dump runs last can also save the empty bundle (not seen). This follows the brief ("each compilation that is not a test"), so it is a design question, not a mistake of the worker.

### Minor: `quickstart.md` does not say what `check` now does

`specs/001-consumer-catalog-bridge/quickstart.md:5`. Neither it nor `docs/limitations.md` says that `check` of an app module compiles every variant and fails until a bundle is saved. The line also says the four tasks work "in a module that applies the plugin". They need a `consumer { }` block, and bundle, check and dump need `catalogVersion`. A developer who sets `catalogVersion` for the first time gets `No catalog bundle is saved ... Run ssrCatalogDump to save it.`, which is clear.

### Nits

- `check` of a consumer library with no `catalogVersion` still compiles debug and release and runs both part tasks, although bundle and check are skipped.
- The aggregate descriptions say "for every compilation", but all dumps write one folder (`CatalogBundleTasks.kt:223`).

## Your points

1. Source reader: comments, a backticked package, no package, Windows line ends and a comment-only file gave the compiler's names. The one difference is the `<` `>` case. I see no simpler way that is as right without a compiler change, which was out of scope.
2. `check` compiles every compilation that is not a test. The brief says one task per such compilation. The documents do not say it (minor above).
3. Configuration cache: stored and reused for `ssrCatalogDump` and `check`. Two checkouts with one build cache: compile, part and bundle `FROM-CACHE` in the second, check passed. Project isolation: the build fails, and every problem in the report comes from the repository's own `build-logic` convention plugins. None names a class of the Gradle plugin. This is not a full proof, because the included build fails first.
4. Yes, see the second finding.
5. No. After `partName` changed, the part, bundle and saved folders held only the new name. The bundle takes only its own module's part task output.
6. Task names match the contracts. The messages name `ssrCatalogDump` and `partName` correctly. Only the nit on descriptions.

## The check list

1. Every line of both briefs is done or explained. The deviations (new `CatalogBundleTasks.kt` and test file, the reader in four files, size over 600) are reported. Nothing outside the scope changed.
2. and 3. See the findings. Every finding except the nit on descriptions was reproduced with a throwaway fixture build outside the repository.
4. Every new test failed for a break of the code it protects. No test pins a constant of the source.
5. `:tooling:test :tooling:detekt :gradle-plugin:detekt :gradle-plugin:test` on `ce28b79`, `731ece4`, `1037c06`, `0f9a157`, `545c186`: exit 0 each.
6. Commit messages are one line with no trailer, author and committer are the owner. I saw no `!!`, wildcard import or `java.util.concurrent` in the difference.
7. See the minor finding on `quickstart.md`.

## Commands

All on `545c186` unless said, with a mirror init script outside the repository.

| Command | Exit |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" |
| `./gradlew :gradle-plugin:functionalTest --continue` | 0 (79 tests) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Skipped

- Nothing that needs a device was part of this delivery.
- Kotlin/Native and JS targets were not built.

## Noticed, not part of this change

An Android library with a Kotlin source and without the Compose compiler plugin failed to compile with `NoSuchFieldError: ... CompilerConfigurationKey does not have member field ... Companion`. The difference does not touch `compiler-plugin`. I did not run it on the base. With the Compose compiler plugin it compiles.
