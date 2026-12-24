# Run report: #51 part 4, ssrCatalogIndex

Result: done.

## Branch and commits

- Base: `16c3cc0d`, the last commit of `feat/51/sync-verify`.
- Branch: `feat/51/index`.
- `885de35f` test(gradle-plugin): give the fixtures a saved catalog
- `165f7d66` feat(gradle-plugin): build each catalog index with ssrCatalogIndex (last code commit)

## What changed

- One cacheable `ssrCatalogIndex<version>` per held catalog. It runs after `ssrCatalogSync` when both are asked for.
- The compile takes each index from the output of its task, so it depends on it.
- A version that is refused or declared twice fails the configuration.
- The fixtures save a catalog under `ssr/catalogs/<version>/`. `FixtureIndexes.kt` is gone.

## Where this differs from the brief

- The new tests are in `ProducerIndexTasksTest.kt`, not `ProducerTasksTest.kt`. detekt allows 11 functions in a class. So the command is `--tests '*ProducerIndexTasksTest'`.
- A test cannot edit only a saved part and expect a new index, because the fingerprint in the manifest no longer matches. So there are two tests. One changes the whole saved catalog and checks that only its index and the compile run. One edits a part by hand and checks that the next compile fails. The second one catches the "only manifest.json is an input" break.
- The failure for a bad part names the part ("The part fixture"), not the file name. The text comes from `catalog-model`, which was out of scope.
- Two tests are new beyond the table: a version that is not allowed, and `compileKotlin ssrCatalogSync --configuration-cache` in one command.
- The T047 line already listed `ssrCatalogIndex` as built. It is true now, so `tasks.md` has no change in this part.

## Commands

All Gradle commands ran with `-I /tmp/mirror.gradle`, after `LANG=C.UTF-8 LC_ALL=C.UTF-8`.

| Command | Exit |
|---|---|
| `./gradlew :gradle-plugin:detekt :gradle-plugin:test` before commit 1, first try | 1, `TooManyFunctions` in `FixtureProject` |
| the same, after `saveCatalog` became an extension | 0 |
| `./gradlew :gradle-plugin:functionalTest --continue` before commit 1 | 0 |
| `./gradlew :gradle-plugin:detekt :gradle-plugin:test :tooling:detekt` before commit 2, first try | 1, `ThrowsCount` in `CatalogIndexTask` |
| the same, after the fix | 0 |
| `./gradlew :gradle-plugin:functionalTest --continue` on the code of `165f7d66` | 0, 80 tests, 0 failures, 0 skipped |
| `./gradlew :gradle-plugin:functionalScaleTest --tests '*CatalogRebuildScopeTest' --tests '*NamedBridgeToolchainTest' --continue`, first try | 1, the mirror script was not in that TestKit home |
| the same, with the script copied there | 0, 5 tests |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `165f7d66` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (runs as root) |
| `./gradlew -p samples/server tasks` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Red output (`--tests '*ProducerIndexTasksTest'`, exit 1)

```text
- given no saved catalog, when compile and sync are asked for, then the sync runs first()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit14708514066416405602 with arguments [compileKotlin, --stacktrace, ssrCatalogSync, --configuration-cache]
    Output:
    Calculating task graph as no cached configuration is available for tasks: compileKotlin ssrCatalogSync
    > Task :ssrCatalogSync
- given a version declared twice, when configured, then it fails naming the version()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit3857004246013530234 with arguments [help, --stacktrace]
    Output:
- given the same server in two folders, when indexed, then the index is from the cache()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit16425118534440226403 with arguments [:ssrCatalogIndex2, --stacktrace, --build-cache]
    Output:
      Cannot locate tasks that match ':ssrCatalogIndex2' as task 'ssrCatalogIndex2' not found in root project 'fixture'.
    org.gradle.execution.TaskSelectionException: Cannot locate tasks that match ':ssrCatalogIndex2' as task 'ssrCatalogIndex2' not found in root project 'fixture'.
- given a part over catalogFileSizeLimit, when indexed, then it fails()
    org.opentest4j.AssertionFailedError: Expected the char sequence to contain the substring.
      Cannot locate tasks that match ':ssrCatalogIndex2' as task 'ssrCatalogIndex2' not found in root project 'fixture'.
    org.gradle.execution.TaskSelectionException: Cannot locate tasks that match ':ssrCatalogIndex2' as task 'ssrCatalogIndex2' not found in root project 'fixture'.
- given no saved catalog, when compiled, then it fails and names ssrCatalogSync()
    org.opentest4j.AssertionFailedError: Expected the char sequence to contain the substring.
    >, substring <No saved catalog of version 2>, ignoreCase <false>.
- given two held catalogs, when compiled, then each has its own index task run once()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit401023328272534984 with arguments [compileKotlin, --stacktrace]
    Output:
- given a saved part edited by hand, when compiled again, then the failure names the file()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit17616321637454968790 with arguments [compileKotlin, --stacktrace]
    Output:
- given a changed saved catalog, when compiled again, then only its index and the compile run()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit5697727395388443872 with arguments [compileKotlin, --stacktrace]
    Output:
- given a version that is not allowed, when configured, then it fails naming the version()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit15214208866841512167 with arguments [help, --stacktrace]
    Output:
```

## Breaks

Each edit was undone with the reverse edit. The last break is not in the brief's table.

```text
=== BREAK: one index task, for the first catalog only | gradle exit 1
- given two held catalogs, when compiled, then each has its own index task run once()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit15425487782269837407 with arguments [compileKotlin, --stacktrace]
    Output:
    > Task with name 'ssrCatalogIndex3' not found in root project 'fixture'.
    Caused by: org.gradle.api.UnknownTaskException: Task with name 'ssrCatalogIndex3' not found in root project 'fixture'.
- given a changed saved catalog, when compiled again, then only its index and the compile run()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit18062143116477017226 with arguments [compileKotlin, --stacktrace]
    Output:
    > Task with name 'ssrCatalogIndex3' not found in root project 'fixture'.
    Caused by: org.gradle.api.UnknownTaskException: Task with name 'ssrCatalogIndex3' not found in root project 'fixture'.
=== BREAK: only manifest.json is an input | gradle exit 1
- given a saved part edited by hand, when compiled again, then the failure names the file()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit17343620383882599769 with arguments [compileKotlin, --stacktrace]
    Output:
    > Task :ssrCatalogIndex2 UP-TO-DATE
=== BREAK: the task skips a missing manifest | gradle exit 1
- given no saved catalog, when compiled, then it fails and names ssrCatalogSync()
    org.opentest4j.AssertionFailedError: Expected the char sequence to contain the substring.
    > Task :ssrCatalogIndex2
    >, substring <No saved catalog of version 2>, ignoreCase <false>.
=== BREAK: no catch of CatalogFileException | gradle exit 1
- given a saved part edited by hand, when compiled again, then the failure names the file()
    org.opentest4j.AssertionFailedError: Expected the char sequence to contain the substring.
    > Task :ssrCatalogIndex2 FAILED
    Execution failed for task ':ssrCatalogIndex2' (registered by plugin 'dev.tonholo.ssrcompose').
    org.gradle.api.tasks.TaskExecutionException: Execution failed for task ':ssrCatalogIndex2' (registered by plugin 'dev.tonholo.ssrcompose').
=== BREAK: SizeCap.DEFAULT to the index step | gradle exit 1
- given a part over catalogFileSizeLimit, when indexed, then it fails()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit1311416997029635228 with arguments [:ssrCatalogIndex2, --stacktrace]
    Output:
    > Task :ssrCatalogIndex2
```
```text
=== BREAK: no @CacheableTask | gradle exit 1
- given the same server in two folders, when indexed, then the index is from the cache()
    org.opentest4j.AssertionFailedError: expected: <FROM_CACHE> but was: <SUCCESS>
=== BREAK: no duplicate version check | gradle exit 1
- given a version declared twice, when configured, then it fails naming the version()
    org.opentest4j.AssertionFailedError: Expected the char sequence to contain the substring.
    > Cannot add task 'ssrCatalogIndex2' as a task with that name already exists.
    Caused by: org.gradle.api.internal.tasks.DefaultTaskContainer$DuplicateTaskException: Cannot add task 'ssrCatalogIndex2' as a task with that name already exists.
=== BREAK: no version rule check | gradle exit 1
- given a version that is not allowed, when configured, then it fails naming the version()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit12344117002493871861 with arguments [help, --stacktrace]
    Output:
=== BREAK: no mustRunAfter | gradle exit 1
- given no saved catalog, when compile and sync are asked for, then the sync runs first()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit17436904471765280408 with arguments [compileKotlin, --stacktrace, ssrCatalogSync, --configuration-cache]
    Output:
    Calculating task graph as no cached configuration is available for tasks: compileKotlin ssrCatalogSync
    > Task :ssrCatalogIndex2 FAILED
    > Task :ssrCatalogSync
=== BREAK: compile inputs are plain paths, not task outputs | gradle exit 1
- given no saved catalog, when compile and sync are asked for, then the sync runs first()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit7801730695808603978 with arguments [compileKotlin, --stacktrace, ssrCatalogSync, --configuration-cache]
    Output:
    Calculating task graph as no cached configuration is available for tasks: compileKotlin ssrCatalogSync
    > Task :ssrCatalogSync
- given no saved catalog, when compiled, then it fails and names ssrCatalogSync()
    org.opentest4j.AssertionFailedError: Expected the char sequence to contain the substring.
    >, substring <No saved catalog of version 2>, ignoreCase <false>.
- given two held catalogs, when compiled, then each has its own index task run once()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit6727650367549946184 with arguments [compileKotlin, --stacktrace]
    Output:
- given a saved part edited by hand, when compiled again, then the failure names the file()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit962829118156178470 with arguments [compileKotlin, --stacktrace]
    Output:
- given a changed saved catalog, when compiled again, then only its index and the compile run()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit1127031764490674201 with arguments [compileKotlin, --stacktrace]
    Output:
```

## Skipped

- Device and IDE checks. There is neither here.

## Noticed, not changed

- The index step does not compare the version in the saved manifest with the folder name. `ssrCatalogVerify` does. What the compiler does with such an index was not tried.
- The index tasks do not run on IDE sync, so a fresh clone has no index until something builds it. What the IDE shows then was not tried.

## Open questions

- Should the message for a bad part name the file too? I left the text from `catalog-model` as it is.
