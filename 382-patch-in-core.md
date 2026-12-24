Crew role: worker · Dispatched by: engineering-manager · Item: 382-patch-in-core

# A patch in core, and how it is applied (#382, T143, slice 1)

## Goal and why

Every update sends the whole screen. On the reference phone one changed text in a screen of 1,000 rows costs 118 ms, and SC-020 allows 50 ms. The new `ScreenPatch` message will carry only what changed. This task adds the patch itself to `core`: its types, the checks of its fields, and the one function that puts a patch on a document. Producer and consumer both call that function later. Nothing goes on the wire yet and nothing outside `core` calls it.

## Size and reason

Complex. The behaviour is fully designed, but there are 14 tests with a break each, one test per limit, and rules that are easy to get wrong (kept objects, nesting count, order of slots).

## Skills

`build-and-verify` for every build and test. `system-architecture` before you judge a boundary. From the superpowers plugin: `test-driven-development` and `verification-before-completion`. From rafaeltonholo-skills: `write-clean-code`, `design-behavior-tests`, `choose-algorithms`.

## Facts and decisions

- Workspace `/Users/rtonholo/orca/workspaces/ssr-compose/382-patch`, branch `feat/382/document-patch`, base `725bf09b2` (`origin/main`). The common rules for a worker on this Mac are in `/Users/rtonholo/dev/repositories/ssr-compose/.crew/cloud/local-worker.md`. Read them first.
- The design is `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`. The owner approved it, and said yes to the code on 2026-12-24, so the section "Start condition" is met. Read these sections whole: "`ScreenPatch`, producer to consumer" (the field tables, the Kotlin signatures and the two examples), "What counts as one change", "The device's indexes" (the first table row "Changed nodes", the two paragraphs on what is visited, the table of document rules, and the list "A patch does not fit"), "Limits", "Slice 1". The design decides. Do not change a name, a signature or a rule of it. If the code cannot follow it, stop and report.
- Since the design was written, the wire became CBOR only (ADR 0042). For you this changes two things. Test 6 and test 14 read the document back through `MessageCodec.cbor()` with a `ProducerMessage.Screen`, not through JSON. The count of levels is the one in `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/NestingDepth.kt:6-12`: a list inside a list takes 2 levels, a slot 4, and the array CBOR puts around a sealed value does not count. `MAX_NESTING_DEPTH` is 128. The real count is made in `message/internal/CborFrameCheck.kt`. Your count in `NodeNesting.kt` must agree with it for each kind of node, value and slot, so prove it with a test that compares the two at the limit and one level over it.
- `ScreenDocument` (`document/ScreenDocument.kt`) checks its whole tree in `init`, through `requireValidTree` in `document/internal/DocumentTreeChecks.kt`. A patch may not walk the whole tree. Add the one internal way to build a `ScreenDocument` whose rules are already checked. It must keep `equals`, `hashCode`, `copy` and the serializer as they are for every existing caller, and nothing outside `core` may reach it.
- `requirePosition` in `document/internal/DocumentChecks.kt` is private. `Places` needs the same rule for its numbers, so make it internal and use it. Do not write the limit a second time.
- `ChildListPatch`, `Splice`, `Places` and `DocumentPatch` are `@Serializable` and `@InternalSsrComposeApi`, like `DocumentNode`. Their constructors hold the checks marked "Decoder" in "Limits". A patch with no nodes and no lists is valid.
- `IndexedDocument.patched` throws only `PatchDoesNotFitException`. It turns the `IllegalArgumentException` of a node's constructor into one. It catches nothing broader.
- Input is large: 10,000 rows is a real screen. No recursion over the tree (see how `document/MeasuredDocument.kt` and `requireValidTree` use a stack), no list that is searched once per entry, no copy of a child list more than once per patch. The maps may be copied once per patch.
- The two index maps are plain copies with the changes put in. Do not add a dependency for persistent maps.

### Random documents for both sides

Three later tasks need the same random documents and random changes, in `core`, `consumer` and `producer`. Put them in one place, the module `core-testing`, package `dev.tonholo.ssrcompose.core.testing`, next to `InMemoryConnection.kt`, public and with `@InternalSsrComposeApi`:

```kotlin
/** Makes random documents, and random changes to them, from one seed. */
public class RandomDocuments(seed: Int) {
    public fun document(): ScreenDocument
    /** A document that shares nodes and ids with [base] after a few random edits. */
    public fun changed(base: ScreenDocument): RandomChange
}
/** [result] is [patch] put on the base, built node by node from the edits and not through `core`. */
public class RandomChange(public val patch: DocumentPatch, public val result: ScreenDocument)
```

The random part of `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/DocumentGenerator.kt:30-135` is the start. Move it, do not copy it: `consumer` then takes `projects.coreTesting` in its `commonTest` and `DocumentReconcilerTest.kt:562` uses the new class. The probe documents of the same file (`rowsProbeDocument`, `nodesProbeDocument`, `homeProbeDocument`) stay in `consumer`. The edits of `changed` cover each row of the table "What counts as one change": a field, `measured`, a slot's size, two slots that change places, a slot or variant added and removed, a node added, removed, replaced by another kind with the same id, moved in its list, moved to another parent, and rows that only moved. The result must be made without calling the code under test. `core`'s `commonTest` takes `projects.coreTesting` too. Check that Gradle accepts it, since `core-testing` depends on `core`. If it does not, put the class in `core/src/commonTest` and say so in the report.

## Files to change

- New in `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/`: `DocumentPatch.kt` (`DocumentPatch`, `ChildListPatch`, `Splice`, `Places`), `IndexedDocument.kt`, `PatchedDocument.kt`, `PatchDoesNotFitException.kt`, `internal/PatchChecks.kt`, `internal/PatchApplication.kt`, `internal/NodeNesting.kt`.
- Changed there: `ScreenDocument.kt`, `internal/DocumentChecks.kt`.
- New in `core-testing/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/testing/`: `RandomDocuments.kt`, and a second file if it gets long.
- Tests in `core/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/document/`: `DocumentPatchTest.kt`, `IndexedDocumentTest.kt`, `PatchLimitsTest.kt`.
- Changed: `consumer/.../DocumentGenerator.kt`, `consumer/.../DocumentReconcilerTest.kt`, the build files of `core` and `consumer`.
- `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`: the sentence "Nothing of this is built." at the top, so that it says what `core` now has and what is still missing.

## Order of the work, with one message in the middle

1. Commit 1: the four patch types with the checks of their constructors and `PatchLimitsTest` for the "Decoder" rows.
2. Commit 2: `RandomDocuments` in `core-testing`, with `consumer` on it.
3. After commit 2, when `:core:check :core-testing:check :consumer:jvmTest :consumer:detekt` pass, send a message to `main` with SendMessage: the two commit hashes. Two other tasks start from commit 2. Then go on without waiting, and never rewrite those two commits after that.
4. The rest: `IndexedDocument`, the application, the nesting count, the rules, their tests. More than one commit, each one builds and passes detekt and its tests alone.

## Example

The base has a scroll 2 with the children 10, 11, 12 at y 0, 32, 64. The patch

```kotlin
DocumentPatch(
    nodes = listOf(scroll2.copy(children = emptyList(), contentHeight = 128f)),
    lists = listOf(
        ChildListPatch(
            parent = 2,
            splices = listOf(Splice(at = 0, insert = listOf(row13))),
            places = listOf(Places(from = 1, y = listOf(32f, 64f, 96f))),
        ),
    ),
)
```

gives the children 13, 10, 11, 12 at y 0, 32, 64, 96. The root box has the id 1. `changedNodes` holds 1, 2, 10, 11, 12, 13 and the nodes under 13, `leftIds` is empty, `changesOrder` is true when row 13 holds a component. The children of row 10 are the same objects as before. A splice with `at = 4` on the base of three children does not fit. `at = 3, remove = Int.MAX_VALUE` does not fit and does not overflow.

## Commands

From the root of the workspace, through `bash /Users/rtonholo/dev/repositories/ssr-compose/.crew/lbuild.sh`:

- `:core:jvmTest --tests '*DocumentPatchTest' --console=plain` while you work. A pass is exit 0.
- `:core:check :core-testing:check :consumer:jvmTest :consumer:detekt --console=plain` on each commit.
- `build -x functionalTest --continue --configuration-cache --console=plain` once, on the last commit.
- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`, exit 0 each.
- `git log -1 --format='%G?'` after the first commit. It must print `G`. If it does not, stop and report.

## Done

- All 14 tests of the table in "Slice 1" exist with the names of the design. Each was seen red before the code and red again with the break the table names. Give the failed assertion of each in the report.
- `PatchLimitsTest` has one case per way in which a patch does not fit inside `core` and one per check marked "Decoder", each with its own break.
- Test 1 runs at least 500 random documents with a random change each, with fixed seeds, in under 5 seconds.
- A test shows that a patch of one text in a document of 10,000 rows visits no other row. Count reads of a child list, as `FakeCountingChildren` does in `consumer/src/commonTest` (search for it), and not time.
- The delivery has at most 1,200 changed lines. If it goes over, say where to cut it in two.

## What could go stale

`specs/001-consumer-catalog-bridge/data-model.md` lists public types. Leave it: slice 3 adds the section. Search `docs/`, `specs/` and `.ai/` for `DocumentGenerator` after the move and correct what you find.

## Out of scope

`ScreenPatch`, `PatchNotApplied`, `BuiltBytes`, the codecs, `ConsumerSession`, `AppliedDocument`, the producer, and any figure from a phone. The phone run of slice 1 is done by the engineering manager. No new library. No event for the server developer. Do not open the pull request.

## When stuck

Two tries on the same problem, then stop. Write what you saw, the command and its output into the report and end with BLOCKED.

## Report

`/Users/rtonholo/dev/repositories/ssr-compose/.crew/cloud/reports/382-patch-in-core.md`, in the form the rules for a worker on this Mac name. Add how many lines the delivery changes, and how `NodeNesting` counts each kind of node.
