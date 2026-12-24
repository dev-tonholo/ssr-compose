# Run report: #51 part 3, sync and verify

Result: done.

## Branch and commits

- Base: `ac0b33795d16df05d36a015e4e6ad9798a7c5ab8`, head of `crew/catalog-chain-4-verify`.
- Branch: `feat/51/sync-verify`.
- `79b761fe` feat(gradle-plugin): sync the held catalogs with ssrCatalogSync
- `b0d5c3de` feat(gradle-plugin): verify the saved catalogs with ssrCatalogVerify (last code commit)
- `16c3cc0d` docs(spec): drop the sync stand-in from the catalog tasks entry

The third commit is extra. The brief's `stand-in` search still matched the T047 line after the two planned commits.

## What changed

- `ssrCatalogSync` and `ssrCatalogVerify` are real, untracked tasks. Verify is part of `check`. Both are skipped with a reason when no catalog is declared.
- `catalogFileSizeLimit` becomes a `SizeCap` in `CatalogSizeCaps`.
- `SyncHook.register` takes the list of tasks that run on sync.
- One file is new beyond the brief's list: `testing/CatalogServerFixture.kt`. detekt allows 11 functions in a class, and the helpers pushed `ProducerTasksTest` to 12.
- One test is new beyond the brief's table: a negative limit. It covers the other edge of the same rule.

## Commands

All Gradle commands ran with `-I /tmp/mirror.gradle`, after `LANG=C.UTF-8 LC_ALL=C.UTF-8`. The script was also copied into both TestKit homes. The first run without it could not resolve plugins (exit 1).

| Command | Exit |
|---|---|
| `./gradlew :gradle-plugin:detekt :gradle-plugin:test` before commit 1 | 0 |
| the same plus `:tooling:detekt` before commit 2, first try | 1, `TooManyFunctions` in `ProducerTasksTest` |
| the same, after the helpers moved | 0 |
| `./gradlew :gradle-plugin:functionalTest --continue` on `b0d5c3de` | 0, 71 tests, 0 failures, 0 skipped |
| `./gradlew build -x functionalTest --continue --configuration-cache` on the code of `b0d5c3de` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (runs as root) |
| `./gradlew -p samples/server tasks` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The full build ran with the docs edit of `16c3cc0d` in place. The sync and the verify tests each run once with `--configuration-cache`.

## Red output, sync tests (`--tests '*ProducerTasksTest'`, exit 1)

The part size test first failed for a fixture mistake: one choice entry was longer than 64 characters. The fixture now uses many short entries. Its red against the stand-in is under the first break below.

```text
- given a negative limit, when synced, then it fails naming the setting()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit9661102664157154967 with arguments [ssrCatalogSync, --stacktrace]
    Output:
    > Task :ssrCatalogSync
    ssrCatalogSync stand-in executed
- given a part over catalogFileSizeLimit, when synced, then it fails and saves nothing()
    java.lang.IllegalArgumentException: An entry of the choice list marker must be a Kotlin identifier of at most 64 characters, was "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa[cut]"
- given no catalog block, when synced, then the sync is skipped()
    org.opentest4j.AssertionFailedError: expected: <SKIPPED> but was: <SUCCESS>
- given a limit above the largest size, when synced, then it fails naming the setting()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit6717676647234524034 with arguments [ssrCatalogSync, --stacktrace]
    Output:
    > Task :ssrCatalogSync
    ssrCatalogSync stand-in executed
- given a changed published catalog, when synced with update, then the saved copy changes()
    java.io.FileNotFoundException: /tmp/junit13288694319523679505/ssr/catalogs/2/manifest.json (No such file or directory)
- given a held catalog, when synced, then its files are saved and its manifest is pinned()
    java.io.FileNotFoundException: /tmp/junit8108598559567046238/ssr/catalogs/2/manifest.json (No such file or directory)
```

## Red output, verify tests (exit 1)

```text
- given a changed saved file, when verified, then it fails naming the file()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit2862560006033757248 with arguments [ssrCatalogVerify, --stacktrace, --configuration-cache]
    Output:
    Calculating task graph as no cached configuration is available for tasks: ssrCatalogVerify
      Task 'ssrCatalogVerify' not found in root project 'fixture'.
    org.gradle.execution.TaskSelectionException: Task 'ssrCatalogVerify' not found in root project 'fixture'.
- given no catalog block, when sync and verify run, then each is skipped()
    org.gradle.testkit.runner.UnexpectedBuildFailure: Unexpected build execution failure in /tmp/junit17162339109895554436 with arguments [ssrCatalogSync, --stacktrace, ssrCatalogVerify]
    Output:
      Task 'ssrCatalogVerify' not found in root project 'fixture'.
    org.gradle.execution.TaskSelectionException: Task 'ssrCatalogVerify' not found in root project 'fixture'.
- given a saved part over catalogFileSizeLimit, when verified, then it fails()
    org.opentest4j.AssertionFailedError: Expected the char sequence to contain the substring.
      Task 'ssrCatalogVerify' not found in root project 'fixture'.
    org.gradle.execution.TaskSelectionException: Task 'ssrCatalogVerify' not found in root project 'fixture'.
- given a server module, when check is planned, then it runs ssrCatalogVerify and no sync()
    org.opentest4j.AssertionFailedError: Expected the char sequence to contain the substring.
    >, substring <:ssrCatalogVerify >, ignoreCase <false>.
```

## Breaks, sync

Each edit was undone with the reverse edit.

```text
=== BREAK: sync does nothing (stand-in) | gradle exit 1
- given a negative limit, when synced, then it fails naming the setting()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit10345045943619833324 with arguments [ssrCatalogSync, --stacktrace]
    Output:
    > Task :ssrCatalogSync
- given a part over catalogFileSizeLimit, when synced, then it fails and saves nothing()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit13244873324174279924 with arguments [ssrCatalogSync, --stacktrace]
    Output:
    > Task :ssrCatalogSync
- given a limit above the largest size, when synced, then it fails naming the setting()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit15982439415173253828 with arguments [ssrCatalogSync, --stacktrace]
    Output:
    > Task :ssrCatalogSync
- given a changed published catalog, when synced with update, then the saved copy changes()
    java.io.FileNotFoundException: /tmp/junit13038522671155661324/ssr/catalogs/2/manifest.json (No such file or directory)
- given a held catalog, when synced, then its files are saved and its manifest is pinned()
    java.io.FileNotFoundException: /tmp/junit14929370870642281556/ssr/catalogs/2/manifest.json (No such file or directory)
=== BREAK: SizeCap.DEFAULT to the sync | gradle exit 1
- given a negative limit, when synced, then it fails naming the setting()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit14047685717515944684 with arguments [ssrCatalogSync, --stacktrace]
    Output:
    > Task :ssrCatalogSync
- given a part over catalogFileSizeLimit, when synced, then it fails and saves nothing()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit2109310098698176231 with arguments [ssrCatalogSync, --stacktrace]
    Output:
    > Task :ssrCatalogSync
- given a limit above the largest size, when synced, then it fails naming the setting()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit5917349467785369257 with arguments [ssrCatalogSync, --stacktrace]
    Output:
    > Task :ssrCatalogSync
=== BREAK: convert with toInt() | gradle exit 1
- given a negative limit, when synced, then it fails naming the setting()
    org.opentest4j.AssertionFailedError: Expected the char sequence to contain the substring.
    > Task :ssrCatalogSync FAILED
    Execution failed for task ':ssrCatalogSync' (registered by plugin 'dev.tonholo.ssrcompose').
    org.gradle.api.tasks.TaskExecutionException: Execution failed for task ':ssrCatalogSync' (registered by plugin 'dev.tonholo.ssrcompose').
- given a limit above the largest size, when synced, then it fails naming the setting()
    org.opentest4j.AssertionFailedError: Expected the char sequence to contain the substring.
    > Task :ssrCatalogSync FAILED
    Execution failed for task ':ssrCatalogSync' (registered by plugin 'dev.tonholo.ssrcompose').
    org.gradle.api.tasks.TaskExecutionException: Execution failed for task ':ssrCatalogSync' (registered by plugin 'dev.tonholo.ssrcompose').
=== BREAK: option not passed to the step | gradle exit 1
- given a changed published catalog, when synced with update, then the saved copy changes()
    org.opentest4j.AssertionFailedError: Array elements differ at index 136. Expected element <49>, actual element <101>.
    Expected <[123, 10, 32, 32, 34, 102, 111, 114, 109, 97, 116, 34, 58, 32, 49, 44, 10, 32, 32, 34, 118, 101, 114, 115, 105, 111, 110, 34, 58, 32, 34, 50, 34, 44, 10, 32, 32, 34, 112, 97, 114, 116, 115, 34, 58, 32, 91, 10, 
=== BREAK: no skip | gradle exit 1
- given no catalog block, when synced, then the sync is skipped()
    org.opentest4j.AssertionFailedError: expected: <SKIPPED> but was: <SUCCESS>
=== BREAK: catalog sync left out of afterSync | gradle exit 1
- given a producer block, when sync triggers are inspected, then afterSync exports both syncs()
    org.opentest4j.AssertionFailedError: expected: <[ssrCatalogSync, ssrFontSync]> but was: <[ssrFontSync]>
- given a producer block, when sync and trigger inspection run twice with config cache, then both succeed()
    org.opentest4j.AssertionFailedError: expected: <[ssrCatalogSync, ssrFontSync]> but was: <[ssrFontSync]>
- given a multi-module server, when root sync triggers are inspected, then afterSync exports server syncs()
    org.opentest4j.AssertionFailedError: expected: <[ssrCatalogSync, ssrFontSync]> but was: <[ssrFontSync]>
```

## Breaks, verify

```text
=== BREAK: verify an empty list of versions | gradle exit 1
- given a changed saved file, when verified, then it fails naming the file()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit15263883879140399980 with arguments [ssrCatalogVerify, --stacktrace]
    Output:
    > Task :ssrCatalogVerify
- given a saved part over catalogFileSizeLimit, when verified, then it fails()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit13806923410397488938 with arguments [ssrCatalogVerify, --stacktrace]
    Output:
    > Task :ssrCatalogVerify
=== BREAK: SizeCap.DEFAULT to the verify | gradle exit 1
- given a saved part over catalogFileSizeLimit, when verified, then it fails()
    org.gradle.testkit.runner.UnexpectedBuildSuccess: Unexpected build execution success in /tmp/junit18064038255104407144 with arguments [ssrCatalogVerify, --stacktrace]
    Output:
    > Task :ssrCatalogVerify
=== BREAK: no addToCheck | gradle exit 1
- given a server module, when check is planned, then it runs ssrCatalogVerify and no sync()
    org.opentest4j.AssertionFailedError: Expected the char sequence to contain the substring.
    >, substring <:ssrCatalogVerify >, ignoreCase <false>.
=== BREAK: no skip | gradle exit 1
- given no catalog block, when sync and verify run, then each is skipped()
    org.opentest4j.AssertionFailedError: expected: <[SKIPPED, SKIPPED]> but was: <[SUCCESS, SUCCESS]>
```

## Skipped

- Device steps and the IDE check of research.md R6. There is no device and no IDE here. `ssrCatalogSync` now really runs on IDE sync, so it reads the declared locations then. That was not tried in an IDE.

## Noticed, not changed

- A catalog version declared twice is silently merged in the sync task's map. Part 4 adds the configuration error.
- The T047 line already listed `ssrCatalogIndex` as built. Part 4 makes that true.
- quickstart.md still says the offline check for a server with saved catalogs is not built. That needs the index task.

## Open questions

None.
