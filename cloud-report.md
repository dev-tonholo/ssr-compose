# Report: #382, review points on the pull requests #573 to #577

Verdict: PARTLY DONE. The three points are repaired and every check passes. One condition is not met: C6 is now 1,222 changed lines, 22 over the limit of 1,200.

Branch `fix/382/stack-bots`, last code commit `83317d2`. Base `1cf3dbd`, series start `b9eaa4677`. The same eight subjects in the same order, no fix-up commit left. Author and committer are the repository owner.

## Commits and checks

Each commit ran `./gradlew --init-script <mirror> :core:check :core-testing:check :consumer:jvmTest :contract-tests:check detekt --continue --configuration-cache`.

| Commit | Old | New | Exit |
|---|---|---|---|
| C1 feat(core): add the types of a document patch | 4b80c13 | 4df54ef | 0 |
| C2 test(core-testing): share random documents and random changes | 826be23 | 75c2032 | 0 |
| C3 refactor(core): let core build a document it already checked | 17d08bb | 0c80807 | 0 |
| C4 feat(core): count the levels a document node takes | 81c3edc | cebc06d | 0 |
| C5 feat(core): index a document by node id and parent | 37a171e | 76986a7 | 0 |
| C6 feat(core): apply a patch to an indexed document | 27fe6c4 | b3b2995 | 0 |
| C7 test(core): compare the nesting count of a patch with the codec | 2390a04 | 373f916 | 0 |
| C8 docs(spec): record that the phone run of slice 1 passed | 1cf3dbd | 83317d2 | 0 |

On `83317d2`:

- `./gradlew --init-script <mirror> build -x functionalTest --continue --configuration-cache`: exit 1. 62 tests completed in `:producer-text-layoutlib:test`, 1 failed: `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". This is the known failure as root. No other failure.
- `python3 .ai/scripts/check-links.py`: exit 0.
- `python3 .ai/scripts/sync-agents.py --check`: exit 0.

## What changed

- Point 1: `core/build.gradle.kts` is as on `main`. `git diff b9eaa4677 HEAD -- core/build.gradle.kts` is empty and `git grep 'core.testing' -- core` finds nothing. The two tests are in `RandomPatchTest` in `core-testing`, with their names and assertions. `slotNames()` there is a two line helper over `heldById`, which is now internal in `RandomDocumentsTest`. It compares the slot order of each component by id, and the whole document is compared just before. `slotNames()` in `core` stays, since another test still calls it. The sentence in R20 "Slice 1" is replaced as given. No other file that C2 changes in `specs/` makes the same claim.
- Point 2: the KDoc of `changed` says where `base` comes from. I checked every caller with `git grep -n 'changed(base'`: each passes a document from `document()` or from an earlier change.
- Point 3: calls added by the series now name their arguments. Left without names: Java and `expect` constructors (`HashMap`, `ArrayList`, `LinkedHashMap`, `Exception`, `IllegalArgumentException`), function types, varargs (also the selectors of `compareValuesBy`), `require` and `check`, and a function reference or function value passed to `let` or `count`, as `main` mostly writes it. Some lines were wrapped to stay within 120.

No behaviour of `core/src/commonMain` changes: the edits there are argument names and line wraps.

## Red output of the two moved tests

Command: `./gradlew --init-script <mirror> :core-testing:jvmTest --tests '*RandomPatchTest' --configuration-cache`. Each break was undone with the reverse edit, and the tests then passed (exit 0, 2 tests, 0 failures).

Break 1, `places` skipped in `RebuiltLists.kt`: exit 1, 2 of 2 failed.

- `given a random document and a patch, when applied, then it equals the whole document`: `java.lang.AssertionError: seed 15`, `assertEquals(expected = whole, actual = document, message = "seed ${index + 1}")` (line 31).
- `given random changes, when patched, then the indexes are those of the whole document`: `assertEquals(expected = whole.nodesById, actual = result.indexed.nodesById)` (line 54).

Break 2, removed nodes kept in `nodesById` in `PatchApplication.kt`: exit 1, 1 of 2 failed.

- `given random changes, when patched, then the indexes are those of the whole document`: `assertEquals(expected = whole.nodesById, actual = result.indexed.nodesById)` (line 54).

## Size of each pull request

| Pull request | `git diff --shortstat` |
|---|---|
| C1 | 8 files changed, 506 insertions(+), 5 deletions(-) |
| C2 | 24 files changed, 962 insertions(+), 106 deletions(-) |
| C3 to C5 | 7 files changed, 226 insertions(+), 5 deletions(-) |
| C6 | 18 files changed, 1219 insertions(+), 3 deletions(-) |
| C7 and C8 | 3 files changed, 147 insertions(+), 1 deletion(-) |

C6 was 1,190 before. The new test file has more overhead than the two tests had inside `core`, and the argument names wrap some lines.

The whole change, `git diff 1cf3dbd HEAD`: 21 files changed, 157 insertions(+), 108 deletions(-).

## Machine notes

Maven Central answered 404 for some jars. A first run of the per commit command failed with exit 1 on all eight commits for this reason, before any compilation. I used the Google mirror through an init script outside the repository. It also has to be in `pluginManagement`, because `build-logic` resolves its plugins from the plugin portal. One run used `--refresh-dependencies` to drop the failed lookups.

## Skipped

Device and emulator steps: there is none on this machine, and no rendering changed.

## Noticed and not changed

- No test of `producer` uses `RandomDocuments` today, though the new R20 sentence says `consumer` and `producer` tests share it. I kept the sentence from the brief.
- The R20 sentence comes in C2 and names `RandomPatchTest`, which comes in C6.

## Open questions

C6 is 22 lines over 1,200. I kept each file in the commit the brief gives it, since that changes less. Options:

- Accept 1,222.
- Move `PatchedDocument.kt` and `PatchDoesNotFitException.kt` (23 lines) from C6 to C5. C6 becomes 1,199.
- Move `RandomPatchTest` from C6 to C7. C6 drops to about 1,153, but the feature commit loses its random tests.
