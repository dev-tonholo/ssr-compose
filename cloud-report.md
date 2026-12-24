PASS

# Review of 382-device-indexes, second look

Branch `feat/383/device-indexes`, head `d73796d`, base `92b72f10`. No critical, major or medium finding. Three minor findings and some nits. The repair of the first finding holds.

## Findings

### 1. Minor: an unchanged node can be a new object after a patch

Where: `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/internal/PatchApplication.kt:48` (under the base), read by identity at `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/AppliedDocument.kt:29`.

Case: a row holds a component and a text. A patch moves the row and changes the text. The component is equal to the held one but is a new object. This goes against invariant 6 and the sentence "Every other object stays the same one" of the table. The same happens for a `nodes` entry that changes nothing.

Proof (probe):

```
differing: patch=[3] reconciler=[] same object false
composed=[3] offscreen patch=[] reconciler=[]
composed=[]  offscreen patch=[3] reconciler=[]
```

What each reader by identity pays:

| Reader | Cost |
|---|---|
| `componentIdsDifferingFrom`, pending only | The id is named. For a composed component `ComponentOwners` keeps the shown tree, so nothing. For a component on the draw path that the screen does not compose (a slot that the binding does not draw), one off-screen composition and measurement too many. This is the worst case, and the probe shows it. |
| `PlacedNodes`, `ChildSlot` (`referentialEqualityPolicy`) | One recomposition too many for each such node in the moved row. No new measure or place pass when geometry is equal. Read from the code, not run. |
| `ComponentSlots.update` (`!==`) | One state write and a slot recomposition too many. Read from the code, not run. |
| `ReconciledNodes` | Nothing. A patch builds none. |
| `remember` keys, such as `MeasuredComponent` | No new object is made, because `remember` compares with `equals`. It pays one deep compare. |
| `MeasureCollector` | Nothing. It uses `changes`, which is equal to the reconciler's. |

No wrong picture. Nothing calls the assembly yet.

Fix: in `core`, not in the assembly. Keep the held object at every depth of an inserted subtree, with the same slot order rule, before slice 3 connects the assembly. The assembly cannot swap objects without building the parents and both maps again. A change of the rule also touches the design table, so it is the owner's choice.

### 2. Minor: a KDoc says something else than the code

`AppliedDocument.kt:11` says "Only the reconciler builds instances." `PatchedDocumentAssembly` builds them too. Fix: name both, or remove the sentence.

### 3. Minor: no test protects the slot order line

`PatchedDocumentAssembly.kt:79`, `slotNames() != held.slotNames()`. Without it, `PatchedDocumentAssemblyTest` and `DocumentReconcilerTest` still pass (exit 0). The line matters when two slots with equal child id lists change places, for example two empty slots: the reconciler lists the component in `changes` and the assembly would not. The code is right today. Fix: one test that reorders two empty slots and compares `changes`.

### Nits

- `PatchedDocumentAssembly.kt:12` has a fully qualified name in KDoc. An import does the same.
- `DocumentReconciler.kt:8` says a `ReconcileResult` is the result of a received `ScreenDocument`. The patch assembly returns it too.
- `ReconcileResultAssembly.kt:128`: a held document that was not measurable makes every node be checked. The design names only the density case. The worker noted it.
- `design/R20-working-by-change.md:94` and `:98` still name `asConfirmed`. It reads as history.

## The seven points

1. Own fuzz, with my own patch builder that replaces the middle or the whole of a changed list: 600 seeds, chains of 50 patches on the held result or its confirmed form, 30,000 compares. It had slots in switchers in slots, moves between slot, variant, scroll and draw path, slot reorder, selected variant, kind change with the same id, reused ids, empty patches, density changes, `pending` true and false. Each step compared with `reconcile` on the same held document and with a chain that only the reconciler built: document, `nodesById`, `parentsById`, `componentsById`, slot order, `drawOrder`, `slotParents`, `askedIds` as a set, `scrollIndexes`, `measurable`, `changes` and the confirmed form. No difference.
2. See finding 1.
3. In both ways to confirm, every entry of `componentsById` and `nodesById` is the node of its own document (`assertSame` in the fuzz, also for the reconciler's form). The reconciler reindexes and the assembly patches. No other caller. A patch with very many asked components takes the slower way: at 10,000 rows, patching against reindexing was 1.9 against 6.7 ms with 1 asked, 4.1 against 5.8 with 1,000, 5.4 against 7.9 with 3,000 and 17.3 against 9.8 with 10,000. The producer sends a whole screen above half of the nodes, so I do not ask for a change. See finding 2 for the KDoc.
4. Desktop JVM, one changed text, median of 61 after 150 warm-up runs, one JVM. Rows are a box with a text and a component in one scroll.

| Rows | `IndexedDocument.of` | reconcile on head | reconcile on base `92b72f10` | patch assembly |
|---|---|---|---|---|
| 1,000 | 0.28 to 0.40 ms | 0.97 ms | 0.98 ms | 0.34 to 0.40 ms |
| 10,000 | 2.8 ms | 12.2 ms | 9.3 ms | 2.8 ms |

The machine is noisy, so read the 10,000 difference as about 3 ms, off the main thread. The reconciler cannot hand over its maps safely as `core` is now. One way without open maps: `core` does the walk itself and takes a function that gives the reconciled node for each received one, leaves first. `core` then fills both maps and checks that the id and the child ids are the same. I did not build or measure it. It can wait.

5. A patched list is a plain `ArrayList`. For one changed text in 10,000 rows the scroll's `PlacedNodes` compares 10,000 positions on the main thread, against 1 for a whole screen that follows a reconciled list. The first change after a fresh screen compares all positions in both ways. 10,000 identity compares took 0.015 ms on the desktop JVM. It was not measured on a phone. Slice 3 can connect this as it is and measure it on the phone. If it must be 1, `core` has to report the changed positions of each rebuilt list, so that the list can be a `ReconciledNodes`. The assembly cannot replace a list without new parent objects.
6. No recursion over the tree. For one changed text in 10,000 rows, the held child list of the scroll got 40,002 reads (about four passes: rebuild, id compare, stayed set) and the child list of another box got 0. These are children of a changed list, which the design allows. The walks over every node are the draw order, the clicks after a lost variant, and `measurable` as in the design and the nit above.
7. Rows of the table: "Changed nodes" has finding 1. `nodesById` and `parentsById`, `componentsById` and `askedIds`, `scrollIndexes`, `slotParents`, `drawOrder`, `measurable`, confirmed form and `DocumentChanges` do what the row says. A subtree that is cut and put back in the same list is not visited again, which gives the same entries. Invariant 6 has finding 1. Invariants 7 and 8 held in the fuzz.

## Checks of the review task

1. The 9 tests of slice 2 exist. Test 5 says "in leftIds" where the design says "in the left ids", as the worker said. Test 1 took 1.5 s. Nothing outside the scope changed. The memory figure of `parentsById` was not measured again.
2. Callers and readers: points 2, 3 and 5.
3. Proofs are in the findings.
4. Breaks, each run on `PatchedDocumentAssemblyTest` and `DocumentReconcilerTest` and undone. Each of these failed (exit 1) in the test named for it or in the random test: held `drawOrder` kept, one asked id dropped, scroll indexes all rebuilt, held `measurable` kept, kind change not in left ids, a walk over all nodes, moved held subtree skipped, scroll index kept in a slot, asked ids of changed nodes kept, old component objects in the confirmed map. The one that passed is finding 3.
5. `6abeed6` and `87b8f05` alone: `:consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt`, exit 0 each. `d73796d` changes a document only.
6. Commit messages are one line with no trailer. No `!!` or wildcard import seen. See the first nit.
7. See finding 2 and the nits.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :consumer:check :contract-tests:check --configuration-cache` on `d73796d`, no mirror | 1, plugins did not resolve, no task of this work ran |
| the same with an init script outside the repository for the Maven Central mirror | 0 |
| the three consumer tasks on `6abeed6` and on `87b8f05` | 0, 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

Skipped: the full build (the run brief says not to), and everything that needs a device. All probes and breaks were removed.
