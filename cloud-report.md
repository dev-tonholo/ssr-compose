# Report: #49 and #37, the catalog check and dump

Result: done. `CatalogCheck.run` and `CatalogDump.run` behave as the contract rows say. The font steps and the catalog steps share one implementation. `FontCheckDumpTest` is unchanged and green.

## Commits

Branch `feat/49/catalog-check-and-dump`, base `fb75ea90`. Last code commit `413ce8c`.

- `refactor(tooling): share the check and the dump of a saved bundle`
- `feat(tooling): check a catalog bundle against the saved one`
- `feat(tooling): save a catalog bundle`

The common part is `tooling/saved/SavedBundleKind.kt`, a small type with five names and the two steps. Each kind declares its names once, in `font/SavedFontBundles.kt` and `SavedCatalogBundles.kt`. The font code did not get harder to read.

## One mistake, fixed

My script that breaks code and undoes the break undid the `raw-version` break in the wrong place. The first push of the check commit did not validate the version and had a garbled doc line. detekt found the long line on the next run. I fixed the file, fixed the script so that it restores the original text, ran that break again, ran `:tooling:test :tooling:detekt` on that commit alone, amended it and pushed with `--force-with-lease` to my own branch. Anyone who fetched the branch before that should fetch it again.

## Commands

All Gradle commands ran with `-I <mirror init script outside the repository>`, because Maven Central answered 429 on the first run.

| Command | Exit |
|---|---|
| `./gradlew :tooling:test :tooling:detekt` without the init script | 1, HTTP 429 |
| `./gradlew :tooling:test :tooling:detekt` on the refactor commit | 0 |
| `./gradlew :tooling:test --tests '*CatalogCheckTest'` with a `TODO()` body | 1, red |
| `./gradlew :tooling:test :tooling:detekt --rerun-tasks` on the check commit as amended | 0 |
| `./gradlew :tooling:test --tests '*CatalogDumpTest'` with a `TODO()` body | 1, red |
| `./gradlew :tooling:test :tooling:detekt --rerun-tasks` on the dump commit | 0 |
| `./gradlew :gradle-plugin:detekt :gradle-plugin:test` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `413ce8c` | 1, only the ignored test |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The only failure of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which fails because the machine runs as root.

## Red output

The tests of each step were written together, not one at a time, against a public function whose body was `TODO()`.

```
CatalogCheckTest > given a composable that moved to another module, when it is checked, then it fails and names both parts() FAILED
    org.opentest4j.AssertionFailedError at CatalogCheckTest.kt:78
        Caused by: kotlin.NotImplementedError at CatalogCheckTest.kt:79
CatalogCheckTest > given a version that leaves the saved folder, when it is checked, then it fails as not valid() FAILED
    org.opentest4j.AssertionFailedError at CatalogCheckTest.kt:111
        Caused by: kotlin.NotImplementedError at CatalogCheckTest.kt:112
CatalogCheckTest > given no saved bundle, when it is checked, then it fails, names the dump step and writes nothing() FAILED
    org.opentest4j.AssertionFailedError at CatalogCheckTest.kt:95
        Caused by: kotlin.NotImplementedError at CatalogCheckTest.kt:96
CatalogCheckTest > given the saved bundle of a version, when the same bundle is checked, then it passes() FAILED
    org.opentest4j.AssertionFailedError at CatalogCheckTest.kt:39
CatalogCheckTest > given a part that changed, when it is checked, then it fails and names that part and the manifest() FAILED
    org.opentest4j.AssertionFailedError at CatalogCheckTest.kt:51
        Caused by: kotlin.NotImplementedError at CatalogCheckTest.kt:52
CatalogDumpTest > given a saved part that the manifest no longer lists, when it is dumped, then that file is gone() FAILED
    kotlin.NotImplementedError at CatalogDumpTest.kt:80
CatalogDumpTest > given the same bundle, when it is dumped twice, then the bytes are the same() FAILED
    kotlin.NotImplementedError at CatalogDumpTest.kt:80
CatalogDumpTest > given a folder with no manifest, when it is dumped, then it fails and the saved copy stays() FAILED
    kotlin.NotImplementedError at CatalogDumpTest.kt:80
CatalogDumpTest > given saved bundles of two versions, when one is dumped, then the other stays() FAILED
    kotlin.NotImplementedError at CatalogDumpTest.kt:80
```

## Breaks

Each break was made alone and undone after its run. Each run exited with 1. The line is the assertion that failed.

| Test | Break | Failed assertion |
|---|---|---|
| same bundle passes | the check reads version `1` | `CatalogCheckTest.kt:39`, expected no exception |
| a changed part | only the manifest is compared | `CatalogCheckTest.kt:57`, expected the part and the manifest |
| a moved composable | the set of component names is compared | `CatalogCheckTest.kt:78`, expected a `StepException` |
| no saved bundle | the check dumps it | `CatalogCheckTest.kt:95`, expected a `StepException` |
| a version that leaves the folder | the version is not parsed | `CatalogCheckTest.kt:116`, expected "not valid" |
| a part no longer listed | the dump copies over the old folder | `CatalogDumpTest.kt:31`, the old part file still exists |
| a folder with no manifest | replace first, check later | `CatalogDumpTest.kt:61`, the saved copy changed |
| two versions | the saved root is cleared | `CatalogDumpTest.kt:76`, the other version changed |

"Dumped twice gives the same bytes" has no break, as the brief says.

## Skipped

Nothing that needs a device applies to this change.

## Noticed and not changed

- A check of a bundle folder that was never built, with a saved bundle present, lists every saved file as different and advises a new version. It does not say to run the bundle step. The font check does the same. I kept the behaviour.

## Open questions

- I added one test that the brief did not list, for a version such as `../built`. It guards the parsing that keeps the check inside the saved folder.
- The names of each kind live in two small files next to the shared one, so there are three new internal files and not one or two. The choice keeps each kind's names in one place for both of its steps.
