# Run report: 382-patch-messages

## Result

Both messages, `BuiltBytes` and the contract texts are on `feat/382/patch-messages`. The full check is not green: `PublicSignatureMarkerTest` fails on the base commit too (see open question 1).

## Commits

Base: `73fcb7ee8375d8736f62eff2c09f5846ecc26c83`. Last code commit: `a9dc839`. 596 lines changed in 15 files.

- `1f9cbd0` feat(core): count the bytes a document was built from
- `5184f2b` feat(core): add the PatchNotApplied message and let the producer ignore it
- `a9dc839` feat(core): add the ScreenPatch message, unreadable to the consumer for now
- the last commit of the branch: docs(spec): add the patch messages to the contract

## Commands

| Command | Exit | Note |
|---|---|---|
| `./gradlew :core:check :consumer:jvmTest :consumer:detekt :producer:test :producer:detekt :contract-tests:check --continue`, before each code commit | 1 | Only `PublicSignatureMarkerTest`, core-testing case |
| `./gradlew :contract-tests:testAndroidHostTest --tests '*PublicSignatureMarkerTest'` on the base commit, in a separate worktree | 1 | The same test fails |
| `./gradlew :producer:compileLoadTestKotlin` | 0 | |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1 | The marker test and `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache". Run with the docs commit on top of `a9dc839` |
| `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` | 0 | |
| `./gradlew -p samples/server build` | 0 | The first try failed in 1 second on a bug in my mirror script, fixed and run again |
| `python3 .ai/scripts/check-links.py` | 0 | |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | |

The Gradle plugin portal could not serve the Kotlin plugin, so every Gradle run that got past configuration used the Google mirror of Maven Central through an init script outside the repository.

## Red before the code

- `BuiltBytesTest`, all 4, against a stub: `kotlin.NotImplementedError`.
- PatchNotApplied round trip: did not compile, `Unresolved reference 'PatchNotApplied'`.
- Producer test, against a branch `error("not built")`: `IllegalStateException`.
- `ScreenPatchMessageTest`: did not compile, `Unresolved reference 'ScreenPatch'`. With the patch built in `toMessage()`, 3 tests failed with `AssertionError` (node twice, list twice, child in nodes). The other rule 18 cases rely on checks the base already had, so their only red before the code is the compile error. Their breaks are below.
- Consumer test, against a branch `-> null`: `AssertionError`.

## Red with a break

Each break was undone after its run. Every failure is an `AssertionError` unless noted.

| Break | Test that failed |
|---|---|
| Limit is 8 MiB alone | 5 MiB plus 4 MiB; twice a large Screen |
| `<` in place of `<=` | 8 MiB after a small Screen; twice a large Screen |
| Sum in an `Int` | frames of the largest Int |
| Limit is twice the Screen alone | 8 MiB after a small Screen |
| `revision` of `PatchNotApplied` not serialized | its round trip |
| Producer takes `PatchNotApplied` as `ScreenApplied(shown = true)` | producer test (`TurbineAssertionError`) |
| CBOR decode lets a too deep frame through | nested past 128 levels |
| Repeated node id check off | one node twice |
| Child check off | child in nodes |
| Repeated list check off | one list twice |
| "Changes nothing" check off | nothing to do |
| Slot and variant check off | slot and a variant |
| Order check off | splices not in order |
| "Removes or inserts" check off | removes and inserts nothing |
| Negative `at` check and order check off | negative position; splices not in order |
| Negative `remove` check off | negative count |
| Negative `from` check off | run from a negative position |
| Axis check off | run with no axis |
| Empty axis check off | run with no numbers |
| Length check off | axes of different lengths |
| `y` position check off | position no node can have |
| Node width check off | negative width |
| Patch built in `toMessage()` | node twice, list twice, child in nodes |
| `nodes` not written | ScreenPatch round trip |
| `lists` not read | ScreenPatch round trip; nodes and lists beside the revision; one list twice |
| Consumer branch returns `null` | consumer test |

A negative `at` is refused twice: by its own check and by the order check, which starts at 0. Turning off only the first one cannot turn a test red, so that break turns off both.

## Skipped

- Everything that needs a device or an emulator.
- `functionalTest`, as the full check command says.
- `IndexedDocument`, applying a patch and the rest of "Out of scope". T143 and T144 stay open.

## Noticed and not changed

What the patch will change in files left alone:

- `.ai/skills/system-architecture/SKILL.md`, first feature decisions: the `ScreenApplied` item speaks only of `Screen`. The design gives the new item for slice 5.
- `docs/limitations.md`: "one `Screen` and waits until ... `ScreenApplied`" and the rule 13 note on a waiting report will also hold for `ScreenPatch`. "Lists without keys" comes with slice 5.
- `docs/adr/0039` and `docs/adr/0019` name `Screen` and `ScreenApplied`. They are records; the new ADR of the design amends 0039.

## Open questions

1. `PublicSignatureMarkerTest` fails on the base: the public signatures of `RandomDocuments` and `RandomChange` in `core-testing` name `ScreenDocument` and `DocumentPatch`, which are marked types. Choice taken: left alone, since `core-testing` is not in this task. It needs a fix on `feat/382/document-patch` before a pull request.
2. The public type list in `data-model.md` and the "DocumentPatch" section name `IndexedDocument`, `PatchedDocument` and `PatchDoesNotFitException`, which this branch does not have. Choice taken: kept the design's words. They are true once the other work lands.
3. Rule 17 ends with "Not built yet (T144). The producer's part is not built yet (T143)." The first mark is for the consumer's part, as the brief asks.
4. The `ScreenPatch` row got a period before "Not built yet (T143)." so that it reads as two sentences.
5. Two places the brief did not list got a `ScreenPatch` branch so they compile: `LoadClient` reports it as a problem, and `DeliveryContract` in the sample server names it.
