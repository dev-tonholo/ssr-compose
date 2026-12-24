CHANGES REQUESTED

UNFINISHED

## Findings so far

major, `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/CatalogBundleTasks.kt:187`: with the configuration cache, the dump tasks of the variants of one module run at the same time into one folder. An Android library with only `debug` and `release` failed 3 of 19 `ssrCatalogDump` runs with `IOException` or `NoSuchFileException`. A multiplatform module with two flavors failed 3 of 8, and one failed run left `ssr/catalogs/1` with `manifest.json` and no part file.
