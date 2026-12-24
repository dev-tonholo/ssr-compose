Crew role: worker · Dispatched by: engineering-manager · Item: #343 (visit only the rows that changed)

# Goal and why

SC-017 says that an update which changes one row of a 1,000-row screen may take 8 ms (median) of the app's main thread on the slow reference phone, and that "the main thread work for an update grows with what changed, not with the size of the screen". Today the median is 10.36 ms.

`PlacedLayout.updateReplacedNodes` still compares all 1,000 rows by reference on the main thread to find the one that changed. The reconciler already made the same comparison before, off the main thread. A trial that handed the positions over took this loop from 0.87 to 0.06 ms and the whole update 0.7 ms down. Build it properly, with tests. You do not get the trial code.

# Size

Medium: one new small class and two call sites, but a wrong position list shows old content on the screen.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code. The machine has no Compose skills, so the facts below stand in for them.

# Base

Branch `main`. Your prompt names the exact commit. Your branch: `crew/343-changed-positions`, made from that commit.

# What to build

New file `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/ReconciledNodes.kt`, with one internal class: a read-only `List<DocumentNode>` with random access (extend Kotlin's `AbstractList` and `RandomAccess`) which also knows at which positions it differs from the list it was made from.

- It answers one question: the positions that changed since a given list, or null when it was not made from that list. The caller then compares every position, as today.
- It must recognise the list it was made from by identity, and it must not hold a reference to that list. Holding it would keep every older document in memory, one behind the other. The trial gave each list an identity object of its own (`Any()`), and the next list kept only that object of the list before. Do the same unless you find something simpler that also holds no old list. This is a choice a reader cannot see from the code, so the KDoc of the class says it in one sentence.
- The positions are held in an `IntArray` or in another form that makes no object per row.

`DocumentReconciler.kt`, `reconcileNodeList` (at the end of the file's list functions):

- It already walks the received and the held list together. Collect there the positions whose reconciled node is not the same object as the held node at that position.
- Return the new class only when there is a held list of the same size, at least one position changed and at least one did not. In every other case return what it returns today: the held list when all match, the received list when no node was replaced, else the plain result. When every position changed there is nothing to gain, and today's result keeps the received node object, which other code compares by identity.
- Do not make the function longer than it is easy to read. Split it if needed.

`PlacedNodes.kt`, class `PlacedLayout`, `updateReplacedNodes`:

- When the new list knows its changes since `last`, visit only those positions. Else visit all positions with the comparison by reference, as today.
- What happens at a visited position stays exactly as today: the size check, the place check, the write to `held[position].node`, and `sameIds`.
- Everything around it stays: `lastNodes` as a snapshot state, `replaceSlots`, `update`.

Facts:

- The held list of the first update after a screen opens is a plain list, so the first update makes the full walk. From the second on the short one runs. That is fine.
- `AppliedDocument.asConfirmed` and `withEveryComponentMeasured` in `core` make plain lists where something changed. Then the full walk runs. That is right and needs no change.
- The layout can miss revisions: a pending document has a layout of its own, and a composition can be abandoned. So the list the layout holds is not always the list the reconciler compared with. That is why the identity check exists.
- `DocumentNode.Box`, `Scroll` and `SlotContent` are data classes with `List<DocumentNode>`. `AbstractList` compares by content like any list, so `==` between a document with the new class and a decoded one still holds. `DocumentReconcilerTest`, "given random and probe screen documents, when reconciled, then reconciled document equals decoded", proves it. Check once with a search that no code in `consumer/src/commonMain` or `core/src/commonMain` asks for the concrete type of a node list, and say so in the report.
- A list can have 10,000 rows.

# Tests

In `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/PlacedLayoutTest.kt`, or a new file next to it if that reads better. Use the real `DocumentReconciler` to make the lists of tests 2 and 3, and check the `node` of each slot in `layout.slots`. Do not test a private field, a constant or the class name.

1. Red first: `given a thousand children, when one changed, then only the changed one is read`. Give the layout a list from the new class whose inner list counts the calls to `get`, with one changed position. The layout reads only that position. Before the change it reads 1,000. Reading that one position more than once is fine, so compare the set of positions read.
2. `given a revision the layout never got, when the next one arrives, then both changes are drawn`. Reconcile A, then B (row 0 changes), then C (row 1 changes). Give the layout A and then C. Slots 0 and 1 both hold the nodes of C. Break to run: return the changed positions without checking which list they belong to. Slot 0 then keeps the old node and the test must fail.
3. `given random revisions of which some are missed, when each arrives, then every slot holds its node`. A fixed seed, 200 steps on a list of 20 rows. Each step changes some texts, some sizes and some places, or inserts, removes or swaps rows, and the layout gets about two of three revisions. After each update every slot holds the same object as the list at its position, and `layout.slots.size` is the size of the list. Print the seed and the step in the assertion message. Breaks to run: the one of test 2, and leaving out the positions of swapped rows.

`given an update that was abandoned, ...` in the same file, and `StableLayoutTest`, `ShortChildLoopTest`, `ChildStateKeptTest`, `PlacedGeometryChangeTest`, `RowLayersTest`, `RowLayerPoolTest` and `DocumentReconcilerTest` stay green unchanged. `StableLayoutTest`, "given a box of three texts, when new texts of the same sizes arrive, then the old nodes are released", guards against holding old nodes. Add to that file, or to the new one, a fourth test only if you can show that holding the older list in the new class leaves every test green: `given many revisions of a list, when only the last is held, then the first nodes are released`, in the way of that existing test.

# Texts to change

- `specs/001-consumer-catalog-bridge/design/T152-short-child-loop.md`. The paragraph that starts with "What this design left O(n) per update of a list" ends with a sentence about 2026-12-23. Add after it: "The same day the reconciler began to hand over the positions that changed, after a trace on the Moto G6 showed 0.87 ms per update in that walk (0.06 ms after). `PlacedLayout` still compares every child when the list was not made from the one it holds." In "Owner decisions", at the end of point 2, add: "Revisited on 2026-12-23, when the trace showed it (#343)."
- Leave `tasks.md`, `measurements.md` and `research.md` alone.

# Commit

One commit: `perf(consumer): visit only the rows the reconciler changed`, with its tests and texts. It builds and passes detekt and its tests alone. Keep the whole change under 350 changed lines.

# Commands

From the root of your checkout:

- `./gradlew :consumer:jvmTest` while you build. Exit code 0, no failed test.
- `./gradlew :consumer:check :core:check :contract-tests:check` on the commit.
- The full check of the common rules, once, on the commit.

# Done

- Test 1 was red before the change with 1,000 positions read, and is green after it.
- Each break fails the test named for it. Give the assertion.
- No test that was there before is changed.

# Out of scope

`HandledEffect.kt` and `SsrScreen.kt` (another worker changes the acknowledgement), the walks of the reconciler itself (they run off the main thread), `core`, the producer, any public signature, a list in which rows were added or removed (it keeps the walk of today), measuring time. The engineering manager measures on the phone.

# When stuck

If an existing test goes red and only a change to that test would fix it, stop and report what you saw.

# Report

As in `common.md`, on `crew/report-343-changed-positions`. Also list each break with the test and the assertion that failed.
