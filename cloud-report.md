# #51 part 1 of 5, ssrCatalogPart: done

Result: done. Nothing from the brief is left.

Base: `crew/catalog-chain-4-verify` at `0c60b932a5f220377634f74c4984eaa5c43f4048`.
Branch: `feat/51/part-task`. Last code commit: `1037c06`.

## Commits

1. `ce28b79` feat(tooling): name the sources of a compilation as its fragments do
2. `731ece4` feat(tooling): take the part name a developer set
3. `1037c06` feat(gradle-plugin): write a module's catalog part with ssrCatalogPart

The diff is 683 added and 14 removed lines, over the 600 of the brief. The limit was passed inside commit 3, which was finished as the brief says. The main reason is the source name reader and its test (292 lines, the brief estimated 200). It is a small lexer in four files under `tooling/.../tooling/source/`, not only `SourceNames.kt`.

## Commands

Every Gradle command had `-I /tmp/mirror.gradle`, with `LANG` and `LC_ALL` set to `C.UTF-8`. The first try without the mirror failed to resolve `com.squareup:javapoet:1.13.0` (exit 1).

| Command | Exit |
|---|---|
| `./gradlew :tooling:test :tooling:detekt` before commits 1 and 2 | 0 |
| `./gradlew :gradle-plugin:detekt :gradle-plugin:test` before commit 3 | 0 |
| `./gradlew :gradle-plugin:functionalTest --continue` on `1037c06` | 0 (71 tests, 0 failed) |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `1037c06` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Red before the code

- The two `SourceNamesTest` tests, against a stub that returned an empty set: `AssertionFailedError` on both.
- The two new `PartNamesTest` tests, against a stub that only used the module path: `AssertionFailedError` on both.
- The eight `ConsumerTasksTest` tests: `Task 'ssrCatalogPart' not found`, and `Task 'ssrCatalogPartMain' not found` for the server module.
- `CatalogVariantPartTest`: `Task 'ssrCatalogPartAndroidFreeDebug' not found`.

The functional red output was taken again after the code, with the final tests on `731ece4`, because the first log did not keep the messages.

## Breaks, each undone after

| Test | Break | What failed |
|---|---|---|
| files with packages | package from the parent folder | `AssertionFailedError`, the names differ (the comments test failed too) |
| comments and file annotations | skip blank space only | `AssertionFailedError`, the names differ |
| invalid set part name | `PartName(value)` with no catch | `IllegalArgumentException` instead of `StepException` |
| set part name wins | ignore `partName` | `AssertionFailedError` on the name (the invalid name test failed too) |
| marked composable | empty set of sources | `no part at build/ssr/part/main/root.part.json` |
| no marked composable | no output declaration | `The fragments folder is missing or cannot be read` |
| deleted fragments folder | no output declaration | `The fragments folder is missing or cannot be read` |
| file outside its package folder | names from the path under the source folder | `no part at build/ssr/part/main/root.part.json` |
| deleted marked file | sources from the fragment file names | `expected: <[Marked]> but was: <[Marked, Other]>` |
| invalid partName | `PartName(value)` in the task | the output did not hold the expected message |
| two folders | no `@CacheableTask` | `expected: <FROM_CACHE> but was: <SUCCESS>` |
| server module | no skip | `expected: <SKIPPED> but was: <SUCCESS>` |
| two flavors | every task reads the folder of the first compilation | the paid part had no `PaidBanner` |

## Skipped

Nothing that needs a device was part of this brief.

## Noticed and not changed

- The part task depends on the compile task only in a consumer module, so `ssrCatalogPartMain` in a server module compiles nothing.
- When a compilation has no source, the part task makes the fragments folder, which is also an output of the compile task. Gradle may see this as overlapping outputs for that empty compilation. Not checked.
- The aggregate `ssrCatalogPart` was not run on an Android module in a test. The variant test runs the two variant tasks by name.

## Open questions

- `tasks.md` T045 said the set of source files was still to be made. That became false, so the sentence was removed, next to the T047 line the brief names. Choice: keep the text true.
- The part task has the module path as an input next to the set part name, because the default name comes from it. `build-tooling.md` says "its part name". Choice: leave that wording.
