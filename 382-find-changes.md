Crew role: worker · Dispatched by: engineering-manager · Item: 382-find-changes

# Find what changed between two documents (#382, T143, slice 4)

## Goal and why

The producer sends the whole screen for each update. With `ScreenPatch` it will send only what changed. This task adds the pure function that compares the document the phone shows with the new one and gives the patch, or says that the whole screen is cheaper. Nothing calls it yet.

## Size and reason

Complex. Ten tests with a break each. The pairing of children has to give a small patch for a row that moves, in time that grows with the document and not with its square.

## Skills

`build-and-verify` for every build and test, `system-architecture` before you judge a boundary. Follow the rules in `common.md` on tests first, clean code and coroutines.

## Facts and decisions

- Base: commit 73fcb7ee8375d8736f62eff2c09f5846ecc26c83 on branch `feat/382/document-patch`. Your branch: `feat/382/find-changes`. That base already has the patch types in `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/DocumentPatch.kt` and the random documents in `core-testing/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/testing/RandomDocuments.kt`. The function that applies a patch is written by somebody else at this moment, in `core`. Do not write it there.
- The design is `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`. The owner approved it and said yes to the code on 2026-12-24. Read whole: "`ScreenPatch`, producer to consumer", "What counts as one change" with "Node ids", "Data flow", "Producer" from "To find the changes" on, "When the whole screen is sent" and "Slice 4". The design decides. If the code cannot follow it, stop and report.
- Two nodes are a pair when they have the same id and the same kind in the same child list. Own fields are compared with the data classes and empty child lists, so that a new field cannot be forgotten, and the names of the slots are compared in order too, since `equals` of a map ignores order.
- A node that only got another `x` or `y` goes to `places` and not to `nodes`. Runs next to each other become one entry of `places`. An axis that no child of the run changes is absent.
- In the middle of a list, keep the longest run in the same order on both sides (longest increasing subsequence, k log k). Everything else is removed on the old side and inserted whole on the new side.
- The limit: when more than half of the nodes of the new document would be written, the answer is null. A node is written when it is in `nodes` or inside an `insert`. The share is a named constant of this file. Stop as soon as the count goes over it.
- The root is a pair always. When the roots have different ids, the answer is null.
- Input is large: 10,000 rows is a real screen. No recursion over the tree, no list that is searched once per child.
- Signature: `internal fun changesBetween(base: ScreenDocument, next: ScreenDocument): DocumentPatch?` in `DocumentDiff.kt`. The child list part is in `ChildListDiff.kt`.

### The test's own way to apply a patch

Tests 1 and 9 apply the patch. Write a small, slow and plain function for it in the test sources, `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/testing/PlainPatch.kt`: it builds the whole tree again from the base, node by node, following the field tables of the design. The engineering manager replaces it with `IndexedDocument.patched` from `core` when both are joined, so keep it behind one function, `internal fun ScreenDocument.withPatch(patch: DocumentPatch): ScreenDocument`.

## Files to change

- New: `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/DocumentDiff.kt` and `ChildListDiff.kt`.
- New: `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/DocumentDiffTest.kt` and `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/testing/PlainPatch.kt`.

## Example

The base has a scroll 2 with the children 10, 11, 12 at y 0, 32, 64. In the new document the children are 13, 10, 11, 12 at y 0, 32, 64, 96, and the scroll's `contentHeight` went from 96 to 128. The patch:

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

When row 12 goes to the top instead, there are two splices: `at = 0` inserts row 12 whole, and `at = 2, remove = 1` takes it away. Two equal documents give a patch with no nodes and no lists, not null.

## Commands

- `./gradlew :producer:test --tests '*DocumentDiffTest'` while you work. A pass is exit 0.
- `./gradlew :producer:test :producer:detekt` on each commit.
- The full check of `common.md` once, on the last code commit.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

- The ten tests of the table in "Slice 4" exist with the names of the design. Each was seen red before the code and red again with the break the table names. Give the failed assertion of each in the report.
- Test 1 runs at least 500 pairs, with fixed seeds: a random document and `RandomDocuments.changed(base).result`, and also two documents that have nothing to do with each other. It runs in under 5 seconds.
- Test 2 fails when a new field of a node is not compared. Go through the constructor parameters of each kind of node, and say in the report how a field that somebody adds later is caught.
- Test 8 uses a real scene of the producer, as the tests under `producer/src/test/.../internal/scene` do.
- One more test: 10,000 rows with one changed text give a patch of one node, and 10,000 rows in reversed order finish without a walk per child. Count comparisons or reads, not time.
- At most 1,200 changed lines.

## What could go stale

Nothing names these files yet. Leave `tasks.md` as it is: T143 stays open.

## Out of scope

`HeldDocument`, `ScreenEncoding`, `Conversation`, the messages, the size rule, the check before sending, and every file of `core` and `core-testing`.

## When stuck

Two tries on the same problem, then stop and write what you saw into the report.

## Report

As `common.md` says, `crew/report-382-find-changes`.
