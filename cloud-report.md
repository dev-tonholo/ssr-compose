PASS

# Review of 50-catalog-verify (head e00831f9, base fb75ea90)

No critical, major or medium finding.

## Findings

1. Minor, `specs/001-consumer-catalog-bridge/tasks.md:181`. It still says "Still open: `CatalogVerifyTest.kt`". The file now exists. The item brief puts `tasks.md` out of scope, so update T035 when the branches are joined.
2. Nit, `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogVerify.kt:61`. An invalid manifest prints "The manifest.json of catalog version 1 is not valid: The manifest is not valid: ...". Proof: probe case "manifest invalid". The font message has the same shape on the base. Fix: keep only the detail after the second prefix, or leave it.
3. Nit, `CatalogVerify.kt:27`. A version declared twice prints each of its problems twice. Proof: probe case "duplicate versions". `FontVerify` does the same on the base, and `FontResourcesStep` uses `distinct()`. Fix: add `distinct()`.
4. Nit, `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/saved/SavedBundleCheck.kt:45`. When the version folder is a file, or `manifest.json` is a folder, the message says "has no saved copy in ..." and does not say what is in the way. It fails and names the path. Whether `ssrCatalogSync --update` repairs it is a question for the sync delivery (not verified, the sync is not on this branch).
5. Nit, `SavedBundleCheck.kt:5`. The new `saved` package imports from `font`. The worker's report says so. Fix later: move `LinkSafeFiles.kt`.
6. Question, `CatalogVerify.kt:27`. A saved folder, or a lock entry, of a version that is not declared passes. Probe cases "undeclared folder" and "lock names undeclared without folder". The contract row and the item brief ask only about declared catalogs, and the fonts do the same, so I did not count it.
7. Noticed, older code, `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/lock/LockFile.kt:43`. A lock path that is a folder gives a raw `FileNotFoundException`. A broken lock file gives "is not valid" with no next step.

## Points to look at first

1. Wrong bundles, probed through `CatalogVerify.run`:

| Case | Result |
|---|---|
| changed manifest, changed part, missing part, extra file | fails, names the file and version, says to run the sync |
| declared version with a folder and no lock entry | fails, names the version |
| declared version in the lock with no folder | fails, names the folder path |
| no lock file | fails, "has no entry in the lock file" |
| empty version folder, empty saved root | fails, "has no saved copy" |
| file where the version folder or saved root is expected, folder where the manifest is expected | fails, "has no saved copy" (finding 4) |
| empty lock file | fails, names the lock file, no next step (finding 7) |
| undeclared folder, lock entry of an undeclared version, empty sub folder | passes (finding 6) |

2. Font messages: a throwaway test ran 19 cases through `FontVerify.run` and `FontResourcesStep.run` on base and head (clean, changed, invalid, huge and at cap manifest, changed, missing, huge and folder font, extra files, empty, file and absent folder, no lock, other version, bad label, duplicate, linked folder and manifest). The two outputs are identical (`diff` exit 0).
3. Network and writes: the new code imports nothing that fetches or writes. In all catalog probe cases, the paths, sizes and modification times under the project were the same before and after.
4. `CatalogVersions.kt`, `CatalogLock.kt`, `CatalogStepNames.kt`: accepted by the prompt. The first two match the text in the item brief.

## Checks

1. Scope: every line of the item brief is done. 11 files changed, all in scope. 515 changed lines.
2. Callers: `FontVerify` and `FontResourcesStep` are the only other users of `SavedBundleCheck`, covered by point 2 above. No concurrency or cancellation applies.
3. Probes: all in throwaway files, removed. Nothing on the work branch changed.
4. Tests: 15 breaks of my own, each run with `./gradlew :tooling:test --tests '*CatalogVerifyTest'`. Each exited 1 and failed the test named for that check (no saved copy, no lock entry, lock fingerprint, other version, missing part, part fingerprint, unlisted file, linked part, linked folders, part cap, manifest cap, only first version, fix hint, version label, invalid manifest). `CatalogBundleReader.readManifest` has no test in `catalog-model`; it is covered through `tooling`.
5. Commits: `ea82e27` alone passed the four module tasks (exit 0), with no change to any test file. `e00831f9` passed the same (exit 0).
6. Rules: no `!!`, wildcard import, fully qualified name in code or `java.util.concurrent` seen in the diff. Both commit messages are one line with no trailer.
7. Documents: a search of the Markdown and Kotlin files found no mention of the old place of `SavedBundleCheck`. The only stale text found is finding 1.

## Commands

Gradle ran with `-I <mirror.gradle>`, an init script outside the repository that points Maven Central to its Google mirror. Without it the build could not resolve plugins (exit 1). Two earlier forms of the script also exited 1 before any check ran.

| Command | Exit |
|---|---|
| `./gradlew :tooling:test :tooling:detekt :catalog-model:test :catalog-model:detekt` on `ea82e27` | 0 |
| the same on `e00831f9` | 0 |
| `./gradlew :gradle-plugin:detekt :gradle-plugin:test` on `e00831f9` | 0 |
| `./gradlew :tooling:test --tests '*Probe*'` on head and on base | 0 and 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `e00831f9` | failed, one test (the exit code was not captured, Gradle printed `BUILD FAILED`) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The one failure of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", the known failure when run as root.

Skipped: device checks (no device, nothing here draws) and `functionalTest`.
