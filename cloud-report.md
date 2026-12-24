PASS

Review of `feat/49/catalog-part-and-bundle` at `52d52a5f`, base `fb75ea90` on `main`. No critical, major or medium finding.

## Findings

### Minor: anything else in the fragments folder stops the part step

`tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogPartStep.kt:213-228`

A `.DS_Store` in the folder gives `The fragment .DS_Store is not valid ... Compile the module again in full`. Compiling again does not remove that file. A subfolder gives a raw `java.io.FileNotFoundException (Is a directory)`, not a `StepException`. Both were shown by a throwaway test. Fix: read only regular files that end in `.fragment.json`.

### Minor: the clash between two parts does not say what to do next

`tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogBundleStep.kt:161-162`

Output of the probe: `The catalog cannot be bundled: The component Banner is in the part app and in the part pay`. The brief and the other messages of these steps also say what to do. Fix: add a sentence such as "Give one of them another name in one of the two modules". The differing choice list takes the same path.

### Minor: one point of #152 is still open and `tasks.md` does not list it

`specs/001-consumer-catalog-bridge/design/R4-fragments-and-manifest.md:61`, `specs/001-consumer-catalog-bridge/tasks.md:194`

R4 says an incremental compile of an `expect` file can remove the fragment of the `actual` file, and that only the part step can decide this. The new step reads fragments only, so it cannot bring that fragment back. The "Still open" text of T045 does not mention it. Fix: name it there.

### Nit: the bundle step's sort has no test

`CatalogBundleStep.kt:129`

With `files.sortedBy { it.path }` removed, all of `CatalogBundleTest` stays green (exit 0). The bytes stay stable because `catalog-model` sorts too. The sort only decides which file a message names first. The worker reported this.

### Nit: two overloads in one file are reported as two files

`CatalogPartStep.kt:263-266`

The message is `The component Card is in a/A.kt and in a/A.kt`.

## Questions for T047 (not proven with a real compile, not blocking)

- A source is named by package and file name, so two files can share it, such as `app/Foo.kt` in `commonMain` and in `androidMain`. If the one with marked composables is deleted, the set still holds the name. The stale components stay until the other file is compiled again. The brief asked for this naming.
- The names come from the package declaration (`MarkedComposables`, `sourcePath`), not from the folders on disk. So T047 cannot build the set from file paths alone when they differ.
- A module that never had a marked composable has no fragments folder, so the step says "compile again". T047 has to make sure the folder exists (worker's open question).

## Points to look at first

1. Names: `:a:b-c` and `:a-b:c` both give `a-b-c`, and `:App` and `:app` both give `app`. The bundle step refuses a repeated name and names both files (tested). Windows device names, empty results and names over 64 characters are refused. `:aux:home` gives `aux-home`.
2. Same bytes: fragments and part files are read in sorted order, and `catalog-model` sorts parts, choices and components. `lowercase()` does not use the machine's language. No path or time is written. The reader refuses a fragment that is not in canonical form.
3. Gone sources: the set is enough for one file per source name. See the first two questions.
4. Same component in two modules: both parts are named and the output folder is left empty. The earlier bundle is cleared, as in the font step.
5. After a failure the output is empty or partial. The manifest is written last, so a partial bundle has no manifest. A second run with fewer parts leaves only the new files (tested).
6. Size: 20,000 components in 50 parts, 10,010 fragment files, 12.0 MB of part files. 50 part steps took 1.6 s and the bundle step 0.38 s. Peak heap was 104 MiB in a test JVM with a 512 MiB limit. The bundle was read back with 20,000 components. One run.

## Checks

1. Every line of the item brief is done. Only the expected files changed (12 files, 697 lines added).
2. Callers: the steps have none yet. The two new public functions in `catalog-model` delegate to the existing reader and writer. Empty input, very large input and a second run were followed. There is no coroutine or thread code.
3. Proofs for the findings come from a throwaway test, which was removed.
4. 20 breaks, one for each behaviour, each reversed after its run. 19 turned the expected tests red. The "keep the given order" break stayed green (see the nit).
5. `./gradlew :tooling:test :tooling:detekt :catalog-model:test :catalog-model:detekt` on `f82c7e6`, `b3f2b43`, `729f5bd`, `6c583ca` and `52d52a5`: exit 0 each.
6. One line commit messages with no trailer. No `!!`, wildcard import, `@Suppress`, em dash or `java.util.concurrent` in the added lines.
7. KDoc and the two R4 items match the code. See the third minor finding.

## Commands

- `./gradlew build -x functionalTest --continue --configuration-cache` on `52d52a5f`: exit 1. Only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" failed (62 tests in that module, 1 failed), which is expected as root.
- The first try got 429 from Maven Central (exit 1). Later runs used the Google mirror through an init script outside the repository. My first version of that script failed to configure the build (exit 1) and was fixed.
- `python3 .ai/scripts/check-links.py`: exit 0.
- `python3 .ai/scripts/sync-agents.py --check`: exit 0.

## Skipped

Nothing needs a device. Windows and a file system that ignores case were not run.
