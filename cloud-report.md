# #51 part 2 of 5, bundle, check and dump: done

Result: done. Nothing from the brief is left.

Base: `feat/51/part-task` at `1037c06`.
Branch: `feat/51/bundle-check-dump`. Last code commit: `545c186`.

## Commits

1. `0f9a157` feat(gradle-plugin): bundle the catalog of an app with ssrCatalogBundle
2. `545c186` feat(gradle-plugin): check and save the catalog bundle

The diff is 423 added and 29 removed lines.

## Where this differs from the brief

- The registration is in a new file, `CatalogBundleTasks.kt`.
- The tests are in a new file, `CatalogBundleTasksTest.kt`, not in `ConsumerTasksTest.kt`. With all of them in one class, detekt fails with `TooManyFunctions`. The shared fixture function moved to `testing/ConsumerFixture.kt`. So `--tests '*ConsumerTasksTest'` runs only the tests of part 1.
- The test name ends in `defaults to ssr catalogs`, because a JVM method name cannot hold `/`.
- `quickstart.md` says that `samples/app` does not apply the plugin, so its dump commands still do not work.

## Commands

Every Gradle command had `-I /tmp/mirror.gradle`, with `LANG` and `LC_ALL` set to `C.UTF-8`.

| Command | Exit |
|---|---|
| `./gradlew :gradle-plugin:detekt :gradle-plugin:test` before commit 1 | first 1 (`TooManyFunctions` and a long line), 0 on the run after the fix |
| `./gradlew :tooling:test :tooling:detekt :gradle-plugin:detekt :gradle-plugin:test` before commit 2 | 0 |
| `./gradlew :gradle-plugin:functionalTest --continue` on `545c186` | 0 (79 tests, 0 failed) |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `545c186` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Red before the code

- The two bundle tests: `Task 'ssrCatalogBundle' not found`.
- The six check and dump tests: four failed with `Task 'ssrCatalogDump' not found` or `Task 'ssrCatalogCheck' not found`. "no saved bundle" and "check is planned" failed on `Expected the char sequence to contain the substring`.

## Breaks, each undone after

| Test | Break | What failed |
|---|---|---|
| manifest lists no part | skip the bundle with no part file | `no manifest at build/ssr/bundle/main/manifest.json` |
| no saved bundle | the check dumps when nothing is saved | `UnexpectedBuildSuccess` |
| catalogDir defaults | another default folder for the dump only | the check fails with `No catalog bundle is saved for the catalog version 3` |
| set catalogDir | always `ssr/catalogs` | `expected: <[manifest.json, root.part.json]> but was: <[]>` |
| changed composable | the check takes the bundle folder from a path with no task dependency | `UnexpectedBuildSuccess` |
| check is planned | no `addToCheck` | the plan did not hold `ssrCatalogCheckMain` |
| no catalogVersion | no skip | `ssrCatalogBundleMain` fails with `The catalog version "" is not valid` |
| two folders | no `@CacheableTask` | `expected: <FROM_CACHE> but was: <SUCCESS>` |

## Skipped

Nothing that needs a device was part of this brief.

## Noticed and not changed

- `check` of an app module with a `catalogVersion` now compiles every compilation that is not a test, all variants included, and fails until a bundle is saved.
- `ssrCatalogCheck` and `ssrCatalogDump` asked for in one command have no order between them.
- The aggregates were not run on an Android module in a test.

## Open questions

- None new. The two of part 1 are in its report.
