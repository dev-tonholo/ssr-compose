# Report: 49 part and bundle

## Result

`CatalogPartStep`, `CatalogBundleStep`, `PartNames` and `catalogVersionOf` are in `tooling`. `CatalogBundleReader.readPartFile` and `CatalogBundleWriter.writePartFile` are the two new public functions in `catalog-model`. A bundle written by the step is read by `CatalogBundleReader`. About 700 changed lines.

Branch `feat/49/catalog-part-and-bundle`, base `fb75ea90`. Commits:

- `f82c7e6` feat(catalog-model): read and write one part file
- `b3f2b43` feat(tooling): merge the fragments of a module into its part
- `729f5bd` feat(tooling): name a part after its module path
- `6c583ca` feat(tooling): bundle the parts of an app with a manifest
- `52d52a5` docs(spec): record what the part and bundle steps settle

Last code commit: `6c583ca`.

## Commands

- `./gradlew :tooling:test :tooling:detekt :catalog-model:test :catalog-model:detekt` on each commit: exit 0.
- `python3 .ai/scripts/check-links.py`: exit 0.
- `python3 .ai/scripts/sync-agents.py --check`: exit 0.
- Full check on the last commit, `./gradlew build -x functionalTest --continue --configuration-cache`: exit 1. 62 tests ran in `:producer-text-layoutlib:test` and one failed, `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache", which fails because the run is root. No other task failed.
All Gradle commands ran with an init script outside the repository that puts the Google mirror of Maven Central first. Without it the first run failed to resolve Kotlin artifacts of `build-logic` (exit 1).

The first push of the part commit had one line over 120 characters, so detekt failed on it (exit 1). I fixed it in that commit and pushed this branch again with `--force-with-lease`.

## Choices

- Two files of one part name: the message names both files, since the step only gets files.
- Every file in the fragments folder is read. A file that is not a fragment fails the step and is named.
- The part step reads fragments in file name order and the bundle step reads parts in path order, so messages are stable.
- `CatalogVersions.kt` has exactly the content of the brief.

## Skipped

- Nothing needs a device. The check, the dump, the sync, the Gradle tasks, the source list and the renderer entries are out of scope.
- `docs/limitations.md` is unchanged: no task calls these steps yet.
- The part step's message for a part over 16 MiB has no test of its own.

## Noticed and not changed

- `FragmentWriter` in the compiler plugin makes the fragments folder only when it writes a fragment. A module that never had a marked composable has no folder, so the part step fails it with "compile again". The brief asks for that failure on a missing folder. T047 has to make sure the folder exists after a compile, for example as a declared output folder that Gradle creates.
- A developer-set `partName` that is not valid still throws `IllegalArgumentException` from `PartName`. `PartNames` only covers the default name. T047 has to report the other case.
- The part and bundle steps use the default 16 MiB cap. `catalogFileSizeLimit` is not wired to them.

## Open questions

- Should T047 create the fragments folder for a module with no marked composable, or should the plugin write it? I changed neither.
- The "keep the given order" break cannot turn the test red in the step alone. I kept the test and showed it red with all three sorts broken.

## Red output of the new tests, before the code

`:catalog-model:test` or `:tooling:test` with `--tests` for the new class, exit 1 each. First lines:

PartFileTest:

```
e: catalog-model/src/test/kotlin/dev/tonholo/ssrcompose/catalog/bundle/PartFileTest.kt:13:40 Unresolved reference 'readPartFile'.
e: catalog-model/src/test/kotlin/dev/tonholo/ssrcompose/catalog/bundle/PartFileTest.kt:13:81 Unresolved reference 'writePartFile'.
```

CatalogPartTest:

```
e: tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogPartTest.kt:44:9 Unresolved reference 'CatalogPartStep'.
e: tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogPartTest.kt:44:25 Cannot infer type for type parameter 'T'. Specify it explicitly.
e: tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogPartTest.kt:44:25 Cannot infer type for type parameter 'R'. Specify it explicitly.
```

PartNamesTest:

```
e: tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/PartNamesTest.kt:12:42 Unresolved reference 'PartNames'.
e: tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/PartNamesTest.kt:29:32 Cannot infer type for type parameter 'V'. Specify it explicitly.
e: tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/PartNamesTest.kt:29:56 Unresolved reference 'PartNames'.
e: tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/PartNamesTest.kt:32:9 Cannot infer type for type parameter 'T'. Specify it explicitly.
```

CatalogBundleTest:

```
e: tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogBundleTest.kt:40:9 Unresolved reference 'CatalogBundleStep'.
e: tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogBundleTest.kt:40:27 Cannot infer type for type parameter 'T'. Specify it explicitly.
e: tooling/src/test/kotlin/dev/tonholo/ssrcompose/tooling/CatalogBundleTest.kt:40:27 Cannot infer type for type parameter 'R'. Specify it explicitly.
```

## Breaks

Each break was applied, the test run (exit 1 unless said), and the edit reversed.

- `writePartFile` writes no components (PartFileTest): `AssertionFailedError at PartFileTest.kt:16`, the read part differs.
- Take only the last fragment: `assertEquals(listOf("Banner", "Card", "Zebra"), names)` failed.
- Ignore the set of sources: `assertEquals(listOf("Banner"), ...)` failed.
- Skip the check of a repeated component name: expected `StepException`, but the step completed.
- Keep the first choice list: expected `StepException`, but the step completed.
- Treat a missing folder as empty: expected `StepException`, but the step completed.
- Do not clear the output (part): `assertFalse(partFile.exists())` failed.
- Refuse the same choice list twice: `StepException: The choice list Style has other entries ...`.
- Do not turn a fragment read error into `StepException`: expected `StepException`, was `IllegalStateException`.
- Replace each character on its own: `assertEquals(table, names)` failed.
- Lowercase with the default locale: `assertEquals(PartName("profile"), name)` failed under `tr-TR`.
- Do not catch the `PartName` error (long, empty and device name tests): expected `StepException`, was `IllegalArgumentException`, in all three.
- Write the bundle without the cross-part checks of `Catalog`: expected `StepException`, but the step completed.
- Drop the same part name check of the step: the message is only `must not repeat the part name app`, without the files.
- Refuse an empty list of parts: `StepException: The catalog cannot be bundled: Failed requirement.`
- Keep the given order, in the step alone: **stayed green (exit 0)**, because `CatalogBundleWriter` and the manifest mapping sort by name too.
- Keep the given order in the step, the writer and the manifest mapping: `AssertionFailedError at CatalogBundleTest.kt:112`.
- Do not clear the output (bundle): `assertEquals(expected, filesOf(folder).keys)` failed.
- Add a limit of 10,000 components: `StepException: The catalog cannot be bundled: Failed requirement.`
- Do not turn a part read error into `StepException`: expected `StepException`, was `CatalogFileException`.
- Do not use `catalogVersionOf`: expected `StepException`, was `IllegalArgumentException`.
