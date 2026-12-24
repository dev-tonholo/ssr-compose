CHANGES REQUESTED

Review of `feat/382/document-patch`, head `ef6da199228d6e0779de5f6646e08c1d99c7ee69`, base `725bf09b2`. Two medium findings. The known hash key problem is not repeated here.

## Findings

### 1. Medium: moving children of a switcher costs runs times children

`core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/internal/RebuiltLists.kt:40-61`

Case: the list that holds a switcher has many runs of `places` that move it back and forth. Each run copies the switcher, and its constructor (`requireSwitcherSizes`) walks every direct child of every variant. No list of the patch names those children.

Proof, throwaway test, a switcher with 10,000 children in one variant, frame size from `Cbor.encodeToByteArray`:

| Runs | Patch bytes | `patched` on the desktop JVM |
|---|---|---|
| 25,000 | 425,029 | 0.72 s |
| 100,000 | 1,700,029 | 3.16 s |

With as many runs as rows, 16,000 of each took 1.44 s. The same patch with a box in place of the switcher took 1.8 ms. A frame may be 8 MiB, which is several times the second row. A phone is slower.

Fix: first collect the last x and y of each index over all runs of a list, then copy each moved child once. A switcher is then checked at most once for each list it is in. Add a test that counts reads of a variant.

### 2. Medium: test 7 stays green with the break the design names

`core/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/document/DocumentPatchTest.kt:140-150`

The patch of the test is a run of `places` on the variant of the switcher itself, so the switcher is the owner of a changed list and is built again in any case. No parent above a change is involved.

Proof: in `rebuilt`, I built only `targets.changedIds()` and no parent above them. Ten other tests of `DocumentPatchTest` and `IndexedDocumentTest` and one of `PatchLimitsTest` went red. Test 7 did not. With the patch of the test changed to `DocumentPatch(nodes = listOf(box(id = 3, y = 1f)))`, it passes on the code as it is (exit 0) and goes red with the same break.

Fix: make that change to the test.

### 3. Minor: child lists that did not change are copied and walked

`PatchApplication.kt:79` with `ChildListKey.kt:28-31` and `RebuiltLists.kt:16-37`

Every list of every node on the way up is copied and compared, also a list that no entry names. Reads counted in a list of 10,000 that the patch does not touch:

- a text changes in slot `a`, reads of slot `b`: 20,000
- only the content height of a scroll changes, reads of its children: 20,000
- a text changes in variant 0, reads of variant 1: 40,000 (two of the four passes are the switcher size check)

The design says the device visits the children of each list that changed. The cost is linear and bounded by the document. Fix: in `list`, return `base` at once when there is no entry for it and none of its children is in `updated`. Finding the second without a walk needs the dirty children of each node, which `dirtyTree` already has.

### 4. Minor: the random changes leave out a slot's space, and the documents have no click

`core-testing/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/testing/FieldEdits.kt:43-51`, `RandomNodes.kt`

The table row says "a slot gets a size or a space". `changeSlotSize` changes width and height only, and no edit touches `space`. No random node has a `click`, so test 1 and the index test can never meet a click rule. My own fuzz covered clicks and found nothing, so this is a gap in the shared test support that the next three tasks will use. Fix: edit `space`, and give some nodes a local click that stays valid.

### 5. Minor: one test of `RandomDocuments` does not protect the id rule

`core-testing/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/testing/RandomDocumentsTest.kt:71`

I removed `nodes.continueAfter(...)` (`RandomDocuments.kt:27`) and all tests of the class stayed green. One maker never reuses an id, so the call matters only when `changed` gets a base that another maker made. The assertion on the count of 200 results cannot fail. Fix: change a document of one maker with a second maker.

### 6. Note from reading, not proven by a run

`PatchApplication.kt:94`: a switcher that only moves is in `removed`, so all clicks are checked in one walk. The design says "when a switcher or a variant left". It is one linear walk and gives no wrong result.

## The points to look at first

1. Every sentence of the named sections that belongs to this slice is in the code, apart from findings 3 and 6. Not in `core` yet, and outside this item: the size rule and `BuiltBytes` (so "a patch does not fit" lacks that one case), `ScreenPatch` and `PatchNotApplied`.
2. Nothing broke `patched`. A fuzz of 360,000 hostile patches (78,299 fit, 281,701 refused) gave no other exception. Each patch that fit was equal in nodes, parents, `leftIds` and `changedNodes` to a fresh index of the result, passed the public constructor and read back through CBOR. I also wrote out the cases you listed: insert under a removed node, a node as its own child, a list under an inserted node, the largest `Int` for `at`, `remove` and `from`, overlapping runs, a changed root id or kind, a variant or switcher with a click that goes away. Each gave `PatchDoesNotFitException`, except overlapping runs, which fit with the later number. A slot in `nodes` with nodes is refused by `DocumentPatch`. The one input that costs much more than its size is finding 1. I found no other `HashMap` or `HashSet` with a key of the sender that is not an `Int` or a `String`, beside the two known ones.
3. 24,000 chained random changes gave documents equal to the constructor's and readable by the codec. `requireValidTree` has two rules, unique ids and click targets. Both are checked. Node constructors run for each new object.
4. `ofCheckedTree` is `internal`, the primary constructor is private, so no other module reaches it from Kotlin. A frame with a repeated id is still refused (`MessageDecodingException`), so the serializer still runs the checks. `equals`, `hashCode`, `copy`, `toString` and `component1` behave as the data class did.
5. The two counts agree. 500 cases with a decorated and clickable box, values with up to 6 lists in lists, and a component in a slot in a switcher in a slot: no disagreement. `NodeNestingTest` also goes red for a slot counted as 2 levels.
6. A patch of one text in 10,000 rows builds 4 nodes, copies each map once, and copies the three lists on the way up once each. No other walk over all rows, apart from the identity comparison of that one list. The test for it goes red when `patched` uses the public constructor. See finding 3 for other shapes.
7. Each row of the table is covered except the space of a slot (finding 4). The result is built from `EditableNode` and the public constructor, not through `core`.
8. 13 of the 14 tests go red with the named break. Test 7 does not (finding 2).

## The scanner

With a throwaway file in `core-testing`, `PublicSignatureMarkerTest` went red for an unmarked class, a top level function, a marked and an unmarked member of an unmarked class, and a class nested in a marked class. It skips only a class that carries the marker itself.

## The stack

The four groups are a good cut, with two changes to make it work. The commit `feat(core): apply a patch to an indexed document` is 1,437 lines, over 1,200, so the tests of the limits (`NodeNestingTest`, `NestedDocuments`, `PatchLimitsTest`, about 300 lines) must become their own commit. `refactor(core): let core build a document it already checked` (36 lines) goes with applying. Applying is then about 1,170 lines, the other groups about 430 and 970.

## Checks

1. Item brief: done, except test 7 (finding 2). No worker report is on origin (`git fetch origin crew/report-382-patch-in-core`: no such ref), so no red output and no break of the worker could be checked. Changes outside the file list are the scanner, its fixtures and three spec lines, which follow from the decisions named in the prompt.
2. What the change makes wrong: findings 1 and 3. Chained patches, empty patches, the largest numbers and deep trees behave.
3. Probes: all throwaway, none committed.
4. Breaks: each of the 14 design tests, each check in `PatchChecks` and each misfit in `core` (36 breaks in one run), and 17 more for the other new tests. All red for the reason in the test name, except test 7 and finding 5.
5. Each commit alone, `832deebfe`, `8bf8b7f1c`, `7921e9a28`, `ef6da1992`: `./gradlew :core:check :core-testing:check :consumer:jvmTest :contract-tests:jvmTest --continue --configuration-cache` exit 0, and `./gradlew :consumer:detekt :contract-tests:testAndroidHostTest --continue` exit 0.
6. Rules: no `!!`, wildcard import, `@Suppress`, `synchronized` or `java.util.concurrent` in added lines. Commit messages are one line with no trailer.
7. Documents: the status line of R20 and the lines in `plan.md`, `tasks.md` and `R20-server-rendered-content.md` match the code. No text still names `DocumentGenerator`.

## Commands on the head

| Command | Exit | Note |
|---|---|---|
| `./gradlew build --continue --configuration-cache` | 1 | Failed: `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (known, root), and all 62 tests of `:gradle-plugin:functionalTest` because its TestKit home had no mirror yet |
| `./gradlew :gradle-plugin:functionalTest --continue --configuration-cache`, mirror in the TestKit home | 0 | |
| `./gradlew -p build-logic test` | 0 | |
| `python3 .ai/scripts/check-links.py` | 0 | |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | |

Maven Central went through the Google mirror with an init script outside the repository. No device step was run. The phone run of slice 1 is not part of this item.
