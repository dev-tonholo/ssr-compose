Crew role: worker · Dispatched by: engineering-manager · Item: #384 (repair of the drawing half of T127 on the device)

# Goal and why

A tap on a local click already shows the chosen variant of a `LocalSwitcher` over what follows it. A review found that it covers too much, and that it costs main thread time on every screen. This repair fixes both.

# Size and reason

Medium, about 250 changed lines. One rule changes and its data moves off the main thread.

# Skills

`build-and-verify`, `superpowers:test-driven-development`, `compose-state-deferred-reads`, `rafaeltonholo-skills:write-clean-code`.

# Facts and decisions

Workspace: `/Users/rtonholo/orca/workspaces/ssr-compose/384-draw`, branch `feat/384/consumer-draw`, head c30b9b789. That head was just moved to a newer base (472abfa2e), with one conflict solved by hand in `DrawnDocument.kt` (`DrawnText` puts the semantics and the click on one node, now also for a local click). First run `:consumer:jvmTest` on it. If something fails there, fix it first.

Paths start at `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/`.

What is there: `SwitcherRaising.kt` walks the whole document in composition (`rememberSwitcherRaising`, "does it hold a switcher") and again when it places (`raisedIds`), and raises the switcher and every ancestor below the root. `SwitcherChoices.kt` holds the choices. `DrawnDocument.kt` adds `raisedBy` to each node when the document holds a switcher.

## Findings to fix

1. Major, `SwitcherRaising.kt` `addWithAncestors`: an ancestor is raised even when the variant stays inside that ancestor. Case: the root holds a vertical scroll (100 x 100) with a switcher in its first row, and after it a button at y 70 over the list. The shown variant is 40 high and ends at y 40. The scroll is raised, so the button cannot be tapped.
2. Medium, `SwitcherRaising.kt` `rememberSwitcherRaising`: the walk over all nodes runs on the main thread for every new document, also on a screen with no switcher. SC-017 leaves about 0.2 ms.
3. Minor: a tap places every node of the screen again, because all of them read one set.
4. Minor: a document that gets its first switcher, or loses its last one, composes the whole screen again.
5. Minor: no test guards a switcher in a slot of an app component.
6. Minor: no test guards the reset of a choice in `SwitcherChoices.keepOnly`.
7. Minor: `it.root = document.root` writes state in composition outside the pattern this code base uses for it.
8. Nit: the raising keeps the last document with a switcher in memory.
9. Nit: the test "the node after the switcher stays where it was" passes with every break. Make it able to fail (give the switcher `largestHeight` in the parent) or remove it.

## The rule from now on

Let V be the area of the nodes of the shown variant, from the switcher's corner. Start with N = the switcher and go up. At each N:

- When V lies inside the box of N, stop. Nothing above N is raised.
- When N is a `Scroll`, stop. A scroll clips its content, so V never passes it.
- When N is the root, stop. The root is never raised.
- Raise N when V meets a later sibling of N in an area that is not inside the box of N. Without such a sibling, do not raise N, and go on.
- Then move V to the parent's coordinates with `N.x` and `N.y`. For a node in a slot, the parent is the `Component`, and the place of the slot inside it is not known. Take the slot as starting at the component's corner.

A switcher inside a variant that is not shown raises nothing. A later sibling that touches V only at an edge does not count.

## Where the data comes from

- The reconciler runs off the main thread. Build there, only when the document holds a switcher, an immutable description of each switcher and its way up to the root (which node, which later siblings, and for a switcher on the way, which variant must be shown). Screens with no switcher must not pay for a second walk: `indexNodes` in `ReconcileResultAssembly.kt` already visits every node, so it can say whether there is one.
- Another worker adds this field to `AppliedDocument` on another branch. Keep the name and the meaning, so the two join easily. It may be read from your description instead of stored:

```kotlin
/** The ids of the switchers at every depth, also inside variants that are not selected. */
val switcherIds: Set<Int>
```

- `AppliedDocument.asConfirmed` changes no place, size or order, so it hands the same description on.
- Give it to the drawing the way `ScrollIndexes` does it: one instance for the life of the screen, with one state for each node id, updated in `ShownScreen` (`SsrScreen.kt`, `scrollIndexes.update(...)`), and read by id. So a node composes again only when it starts or stops being one that can be raised, and only nodes that can be raised get the layout modifier. `DrawnDocument` gets one more optional parameter beside `scrollIndexes`.
- Whether a node is raised is one state for each node, read in the placement block only, and written only when its answer changes. `derivedStateOf` for each such node is fine.
- With no choices provided, nothing of this may run.
- The offscreen measuring tree never raises anything.

# Files to change

`SwitcherRaising.kt`, `SwitcherChoices.kt` (only if needed), `DrawnDocument.kt`, `AppliedDocument.kt`, `ReconcileResultAssembly.kt`, `SsrScreen.kt` (`ShownScreen` only), `DrawnSwitcherTest.kt`, a test of the description beside the reconciler tests, `docs/limitations.md`. A new file for the description is fine.

# Exact text or example

In `docs/limitations.md`, beside what it says about scroll containers, two short points: a variant that is taller than about one screen of a long scroll can disappear once its own row is far out of view, and a variant inside a slot is placed over later content as if the slot starts at the component's corner.

# Commands

From the workspace root, through `bash /Users/rtonholo/dev/repositories/ssr-compose/.crew/lbuild.sh <tasks> --console=plain`:

- `:consumer:jvmTest :consumer:detekt`
- `:consumer:testAndroidHostTest :consumer:compileAndroidDeviceTest`
- at the end, once: `:core:check :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :consumer:compileAndroidDeviceTest :contract-tests:check`

Then `python3 .ai/scripts/check-links.py`.

# Done

| Test | Break that must make it fail |
|---|---|
| given a switcher in a scroll and a button over the list, when a variant that stays inside the scroll shows, then the button takes the tap | raise every ancestor |
| given a card with a switcher and a later node that only overlaps the card, when the variant does not reach that node, then the node stays on top | raise when V passes the box, without looking at siblings |
| given a switcher inside a card, when its larger variant shows, then it takes a tap over the box after the card (exists) | raise the switcher only |
| given a switcher in a slot of an app component, when its larger variant shows, then it takes a tap over the node after the component | skip slots |
| given a choice, when its switcher is dropped and drawn again, then the selected variant shows | no reset in `keepOnly` |
| given 1,000 rows and one switcher, when it is tapped, then only the nodes whose answer changes are placed again | one state for all nodes |
| given a document that gets its first switcher, when shown, then the rows without it do not compose again | provide the raising only with a switcher |
| given a document with no switcher, when reconciled, then it has no description | |

Measure once, not in a committed test: the time to compute which nodes are raised for 1,000 rows, each with an open switcher that passes its box and meets no later sibling (the worst case, each looks at every later sibling). Report the median. If it is above 5 ms on the Linux machine, find a way to look at fewer siblings and say which.

Commits: fold the repair into the one commit of the branch (`feat(consumer): show the chosen variant of a switcher on a tap`), with `switcherIds` and the description in a commit of its own before it: `feat(consumer): index the switchers of a document off the main thread`. Each commit builds alone.

# What could go stale

KDoc of `rememberSwitcherRaising`, `LocalSwitcherRaising` and `SwitcherRaising`. `StableLayoutTest`, `ShownRecompositionCountTest` and `ScrollUpdateRecompositionTest` count compositions and placements: their numbers must not change. Everything that builds an `AppliedDocument` by hand in tests.

# Out of scope

`ConsumerSession.kt`, `SessionDocuments.kt`, sending `Switched`, `PlacedNodes.kt`, the producer, `contracts/`. Do not tick T127.

# When stuck

If a recomposition or layout count test fails, report it and do not change its numbers. If the rule above gives a wrong picture in a case you find, stop at that case and report it with a small example.

# Report

To `/Users/rtonholo/dev/repositories/ssr-compose/.crew/cloud/reports/384-consumer-draw-repair.md`: the commits, each command with its exit code, the red output and the break of each test, the measured time, what you skipped, and open questions with the choice you took.
