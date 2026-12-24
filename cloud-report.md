PASS

# Review of feat/49/catalog-check-and-dump, head 413ce8c9, base fb75ea90

No critical, major or medium finding. Two minor findings and two nits, none blocking.

## Findings

### Minor 1: nothing tests the version check of the dump

`tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogDump.kt:18`

The code is right today. But if `catalogVersionOf` is removed from the dump, every catalog test still passes. That check protects a step that deletes folders.

Proof: with `version = version` in `CatalogDump`, `:tooling:test --tests '*Catalog*Test'` exit 0. With the same change, a probe saved version `1`, then dumped version `""`. The whole saved folder was replaced: version `1` was gone and `manifest.json` and the part files lay directly in the saved root.

Fix: add one test to `CatalogDumpTest`. Given a saved version, when `""` (or `../built`) is dumped, then it fails as not valid and the saved root is unchanged. The brief did not list this test.

### Minor 2: the check of a bundle that was never built gives wrong advice

`tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/saved/SavedBundleKind.kt:23`

With a saved version `2` and no built folder, `CatalogCheck.run` says that `feature-000.part.json, feature-001.part.json, manifest.json` differ, that a changed composable needs a new catalog version, and to run `ssrCatalogDump`. Nothing changed. A developer who follows it raises the version first, then the dump says to run `ssrCatalogBundle`. They may keep a version that was never needed. The same happens when the built folder exists but has no `manifest.json`.

It is minor and not medium: the step still fails and writes nothing, so the contract holds. In a Gradle build the check will depend on the bundle task, as the font check does (`AppFontTasks.kt`), so only a direct caller or another build tool can reach it. The Gradle catalog tasks (T047) do not exist yet, so that part is not checked.

Smallest right behaviour: the check fails with the message the dump already uses, `No catalog bundle is built in <folder>. Run ssrCatalogBundle to build it.`

Fix: call `requireBuilt(bundleFolder = bundleFolder)` in `check`, after the saved manifest test and before the comparison. I tried it: `:tooling:test :tooling:detekt` exit 0. It also changes the font check in this one case, which the item brief did not allow ("the font steps behave as before"). So the engineering-manager decides: take it for both kinds, here or in a follow-up. I advise both kinds. A test for it should come with it.

### Nit 1: a comment says why the code is safe

`saved/SavedBundleKind.kt:12`, "is already validated, so it is safe to name a folder". `common.md` forbids comments that say why code is safe. Keep only the precondition, or drop the line.

### Nit 2: the tests of a step were written together

The worker's report says so. `common.md` asks for one failing test at a time. The breaks below show that the tests do their work.

## Point 1: do the font steps behave as before

Yes. I compiled the old `FontCheck` and `FontDump` next to the new ones and ran both on the same trees: 8 tree shapes, 12 versions (empty, `..`, `../b`, upper case, dots at the ends, a device name, a space, too long, valid ones), check and dump, 192 runs. Exception type, message, cause message and the files left on disk were equal in all of them. The order is the same too: the version is parsed first, then the built or saved manifest is read. `FontCheckDumpTest` is not in the diff.

## Point 2: what is left on disk

- A copy fails in the middle (a part that gives an I/O error on read): `IOException`, the saved folder is unchanged and no staging folder stays.
- A process killed in the middle: not run. From `OutputFolder.replace`, `.2.staging` or `.2.previous` can stay in the saved root, and between the two renames the version folder is missing while `.2.previous` holds the old copy. This code is older than this change.
- Files in the saved folder that are not part of a bundle (`README.md`, `sub/note`): the dump deletes them without a word. The item brief asks for this ("replaces the whole folder of its version"). The check names such a file, for example `.DS_Store`, and advises a new version. The fonts did the same before.
- Bundle folder equal to the saved folder of the version: it stays as it was.
- Bundle folder inside the saved folder: the saved folder gets the bundle, and everything else in it, with the bundle folder, is gone.
- Saved root inside the bundle folder: no error, and a copy of the staging folder ends up inside the saved version. Bundle folder equal to `.2.staging`: the dump ends without error and both are gone. Both need a path that no build would set, and the old font code had the same code.
- A stale part file in the built folder is copied. The bundle step on `feat/49/catalog-part-and-bundle` empties its output folder first, so this does not happen with it.

## Point 3

See Minor 2.

## Point 4

Not reported.

## The checks

1. Item brief: the two steps, the public API, the step names and the refactor first are done, and only files in the brief's scope changed (three new internal files instead of one or two, which the worker's report explains). `CatalogVersions.kt` reads as the brief gives it.
2. Callers: the only callers of the changed functions outside `tooling` are the Gradle font tasks and the functional test helper, and their signatures and behaviour are unchanged. Edge cases are under points 1 to 3. Two dumps at the same time were not run; they would share one staging folder, as before.
3. Every finding above has a probe, except where it says it was not run. All probes and breaks were undone.
4. Breaks, each with `:tooling:test --tests '*Catalog*Test'`: check reads another version, compare only the manifest, compare the component names, check dumps a missing bundle, check does not parse the version, copy over the old folder, delete before the manifest test, clear the saved root. Each exit 1, and the test named for that break failed. Dump does not parse the version: exit 0 (Minor 1). "Dumped twice" has no break, as the brief says.
5. `./gradlew :tooling:test :tooling:detekt --rerun-tasks` on `d338aca` and `b9b1c9e`, exit 0 each. `./gradlew :tooling:test :tooling:detekt` on `413ce8c9`, exit 0.
6. Commit messages are one line with no trailer, and author and committer match. No `!!`, wildcard import or `java.util.concurrent` in the diff. Test names fit the line limit. See the nits.
7. I searched `specs/`, `docs/`, `.ai/` and `README.md`. Nothing is made wrong. `quickstart.md` line 128 speaks of the Gradle task, which is still not built. `tasks.md` is out of scope.

## Commands

All Gradle commands ran with `-I <init script outside the repository>` that uses the Google mirror of Maven Central.

| Command | Exit |
|---|---|
| `./gradlew :tooling:test :tooling:detekt` without the script | 1, HTTP 429 |
| the same with a first version of the script | 1, HTTP 429 through the plugin portal |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `413ce8c9` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache", ignored because the machine runs as root |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The full check ran `:gradle-plugin:detekt` and `:gradle-plugin:test`, both passed. `:tooling:test` and `:tooling:detekt` came from the cache there and had run before on the same commit.

Skipped: functional tests (the full check leaves them out) and everything that needs a device.
