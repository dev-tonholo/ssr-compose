Crew role: worker · Dispatched by: engineering-manager · Item: #382, review points on the pull requests #573 to #577

# Goal and why

Five pull requests hold one series of eight commits. A review bot left points on them. This task repairs four of the points inside the commits that made them, so that the series can be merged with no fix-up commit at its end.

# Size and reason

Small, about 150 changed lines, but the changes go into three different commits, and each commit must still build alone.

# Skills

`build-and-verify`. Follow the rules on tests and clean code in `common.md`.

# Facts and decisions

- Base: commit `1cf3dbd241d7f9b7e547a32921a1e5c5af340ed7` on `feat/382/patch-nesting` (`git fetch origin main feat/382/patch-nesting:refs/remotes/origin/feat/382/patch-nesting`). Your branch: `fix/382/stack-bots`. The series starts at `b9eaa4677` on `main`: `git log --oneline b9eaa4677..1cf3dbd241d7f9b7e547a32921a1e5c5af340ed7` lists its eight commits.
- C2 is `826be23bb` "test(core-testing): share random documents and random changes". C6 is `27fe6c469` "feat(core): apply a patch to an indexed document". C7 is `2390a04ac` "test(core): compare the nesting count of a patch with the codec".
- `TEST` is `core/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/document`. `MAIN` is `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document`.

## Point 1, C2 and C6: `core` must not use `core-testing`

Rule 4 of `.ai/rules/architecture.md` says that `core` never depends on `core-testing`. C2 adds it to the tests of `core`. The rule stays. The code changes:

- C2: `core/build.gradle.kts` stays as it is on `main`.
- C6: two tests use `RandomDocuments`. They move to `core-testing`, into a new file `core-testing/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/testing/RandomPatchTest.kt`, with their names and what they assert:
  - `given a random document and a patch, when applied, then it equals the whole document`, from `TEST/DocumentPatchTest.kt`
  - `given random changes, when patched, then the indexes are those of the whole document`, from `TEST/IndexedDocumentTest.kt`
- The first one compares `slotNames()`, which is in `TEST/PatchNodes.kt` and is internal to the tests of `core`. `RandomDocumentsTest.kt` in `core-testing` already walks a document in a similar way. Look there first, and write the smallest helper that works. When `slotNames()` has no caller left in `core`, remove it there.
- C2: `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`, "Slice 1", ends its list of files with "The random documents and random changes are `RandomDocuments` in `core-testing`, which `core`, `consumer` and `producer` tests share." It becomes "The random documents and random changes are `RandomDocuments` in `core-testing`, which the tests of `consumer` and `producer` share. `core` does not depend on `core-testing`, so the two tests of a patch that need them are in `RandomPatchTest` there." Search the other files that C2 changes in `specs/` for the same claim.

## Point 2, C2: what `changed` accepts

`RandomDocuments.changed(base)` makes edits that are only valid for documents this class made: a switcher made here has room for every size, and a document written by hand may not. No caller passes one. Do not add code for it. The KDoc says it: "A document that shares nodes and ids with [base] after a few random edits. [base] comes from [document] or from an earlier change, of any seed." Search every caller and check that this is true: `git grep -n 'changed(base'`.

## Point 3, C6 and C7: calls without argument names

The repository asks for named arguments wherever Kotlin allows them. Name them in every line the series adds. Known ones:

- C6, `MAIN/internal/InsertedNodes.kt`: `one.childList(key)` and `other.childList(key)` become `childList(key = key)`
- C6, `TEST/DocumentPatchTest.kt`: `Splice(0, ...)`, `text(4)`, `text(5)`, `slot(listOf(moving))`
- C7, `TEST/NodeNestingTest.kt`: `Decoration.Shape.Rounded(1f, 1f, 1f, 1f)`, `SlotSpace(1f, null)`, `wholeScreenReads(...)`
- C1 to C5: read each added call too, for example `requireNotNull(...)`, `maxOf(...)` of Kotlin (`a` and `b`), `fitsOnlyIf(...)`, `nodeOf(...)`, `decorationLevels(...)` and its neighbours in `NodeNesting.kt`

Calls of Java methods such as `HashMap(...)`, of function types, and varargs such as `documentOf(a, b)` or `listOf(...)` cannot or need not have a name. `require(...) { }`, `check(...) { }` and `error("...")` stay as the rest of the repository writes them. Look at the neighbours on `main` before you decide on a kind of call, and treat all calls of that kind the same way.

# How to deliver it

Make `git commit --fixup=<commit>` commits and fold them with `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash b9eaa4677`. The branch ends with the same eight subjects in the same order and no fix-up commit. A fix-up commit is allowed on the way, whatever `common.md` says about commit messages.

# Commands

- For each of the eight commits: `./gradlew :core:check :core-testing:check :consumer:jvmTest :contract-tests:check detekt --continue --configuration-cache`
- On the last one: `./gradlew build -x functionalTest --continue --configuration-cache`, `python3 .ai/scripts/check-links.py`. Known failure as root: `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache".

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Done

- `git diff b9eaa4677 HEAD -- core/build.gradle.kts` is empty, and `git grep 'core.testing' -- core` finds nothing.
- The two moved tests are red with a break each: skip `places` in `MAIN/internal/RebuiltLists.kt` for the first, keep the removed nodes in the index in `MAIN/internal/PatchApplication.kt` for the second. Give the failed assertion.
- `git diff 1cf3dbd241d7f9b7e547a32921a1e5c5af340ed7 HEAD` holds only the three points. No behaviour of `core/src/commonMain` changes.
- No pull request goes over 1,200 changed lines. They are: C1; C2; C3 to C5; C6; C7 and C8. Give `git diff --shortstat` for each.

# What could go stale

The KDoc of `core-testing` and `.ai/registry.md`, when they say who uses `RandomDocuments`.

# Out of scope

`ImmutableList` in the new types: that is #294. `.ai/rules/` and `.ai/guidelines.md`. Every other improvement you see: name it in the report.

# When stuck

Two tries on the same problem, then stop and report what you saw.

# Report

As `common.md` says, `crew/report-382-stack-bots`. Verdict: DONE, PARTLY DONE or BLOCKED. A table: old commit, new commit, its checks with exit codes.
