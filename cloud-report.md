DONE

# Repair of the drawing half of T127 (#384)

Branch `feat/384/consumer-draw`, base 472abfa2e, not pushed. Paths under `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/` unless said otherwise. Logs are in `.crew-out/` of the workspace. Nothing was run on a phone or an emulator.

## Commits (both signed, `%G?` is G)

- 65acea9a4 `feat(consumer): index the switchers of a document off the main thread`
- 4c9cc35ba `feat(consumer): show the chosen variant of a switcher on a tap`

## What changed

- New `internal/document/SwitcherDescription.kt`: the switchers and their ways to the root, in ids and numbers only, plus the raising rule of the brief. The reconciler builds it off the main thread, only when the document holds a switcher. `AppliedDocument` has `switchers` and `switcherIds`; `asConfirmed` hands the same one on.
- `SwitcherRaising.kt`: one instance for the life of the screen, updated in `ShownScreen`. One state for each node id, and one derived state for each node that can be raised, read only while placing. Only those nodes get the layout modifier.
- `DrawnDocument` has one more optional parameter. A `Scroll` never gets the modifier.
- `SwitcherChoices` can answer for a switcher known by id, selected variant and count.
- `internal/measure/WithSlotLocals.kt` (not in the brief's file list): the locals captured for a slot carry the raising of the shown screen into the measuring tree. It now provides null there, so that tree never raises. Test "given a slot of the shown screen, when its locals are replayed to measure, then nothing raises it"; its break is `offscreen-keeps-raising` below.
- `docs/limitations.md`: the two points of the brief.
- Removed the test that could not fail (finding 9).

## Red before the code

Description tests against a stub (`r-red-desc.log`), 8 run, 5 failed with `AssertionError`:

- goes up over an earlier place (line 162)
- hidden variant and slot ids listed (line 100)
- later row inside a scroll (line 130)
- before another node of a slot (line 189)
- variant that is not shown (line 177)

Drawing tests against the old rule (`r-red-draw.log`), 17 run, 3 failed with `AssertionError`:

- later node that only overlaps a card
- button over a scroll
- gains a switcher, rows do not compose again

## Tests that were green on their first real run, and the break that proves each

| Test | Break |
|---|---|
| no switcher, no description | always-a-description |
| pending screen confirmed keeps the description | confirmed-loses-it |
| touches only, rounding differs | no-slack (the first version of this test stayed green under it, and was fixed) |
| variant taller than its scroll | scroll-does-not-clip |
| switcher in a slot takes the tap (drawn) | skip-slots |
| dropped and drawn again | no-reset |
| covers a later row inside a scroll | screen-not-wired (the first version tapped below the row and could not fail; fixed) |
| 1,000 rows, only one placed again | one-state-for-all (its first run failed on repeated ids in the test itself) |
| replayed slot locals raise nothing | offscreen-keeps-raising |

## Breaks

Each was applied alone, run on `DrawnSwitcherTest` and `SwitcherDescriptionTest`, and undone with the reverse edit (`repair-breaks.py`, `repair-breaks.txt`, `breaks/`). Each failed with `AssertionError`.

| Break | Tests that failed |
|---|---|
| raise every ancestor | button over a scroll; overlapping node; scroll taller |
| raise past the box without looking at siblings | overlapping node |
| raise the switcher only | larger variant in a card; slot; 1,000 rows; goes up; not shown |
| skip slots | slot (drawn and description); ids listed |
| scroll does not clip | scroll taller |
| no slack | rounding |
| hidden variant raises | not shown |
| no reset in `keepOnly` | dropped and drawn again |
| one state for all nodes | 1,000 rows |
| raising only with a switcher | gains a switcher |
| always a description | no description |
| confirmed loses it | confirmed |
| measuring tree keeps the raising | replayed slot locals |
| shown screen not wired | card; slot; later row in a scroll; gains a wider switcher |

One run of the script stopped on a reverse edit that was not unique and left `SwitcherDescription.kt` with the break in it. I put the line back by hand, saw an empty diff for that file, fixed the script and ran all breaks again.

## Commands

| Command (through `lbuild.sh` unless said) | Exit | Log |
|---|---|---|
| `:consumer:jvmTest` on the untouched head | 0 | `r-baseline.log` |
| `:consumer:jvmTest :consumer:detekt :consumer:testAndroidHostTest :consumer:compileAndroidDeviceTest` on an export of 65acea9a4 alone | 0 | `r-commit1.log` |
| `:core:check :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :consumer:compileAndroidDeviceTest :contract-tests:check` on 4c9cc35ba | 0 | `r-final.log` |
| `python3 .ai/scripts/check-links.py` | 0 (292 links, 0 broken) | `r-links.log` |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | `r-sync.log` |

Test counts from the result files of the full run before the last one-line test fix: consumer jvm 753, consumer Android host 537, core 530, contract tests 49, none failed or skipped. The count tests (`StableLayoutTest`, `ShownRecompositionCountTest`, `ScrollUpdateRecompositionTest`) pass with their numbers unchanged.

Warnings: the final run prints none only because compile was up to date. The logs that did compile show the old ones (`ComposeDeviceValues.kt` deprecation, opt-in and unused-value warnings in test files I did not touch). I saw none in a file of this change.

## Measured time

A throwaway test (removed) on the Linux machine: 1,000 rows, each with an open switcher that passes its box and meets no later sibling. 999 nodes can be raised. Computing which are raised: median 2.3 ms, p95 2.7 ms, after warm up. Under the 5 ms limit, so I did not cut the siblings looked at. Building the description: median 5.0 ms, off the main thread.

On such a screen every new document makes a new description, so the 2.3 ms is paid again on the main thread for each one. A screen whose switchers stay inside their boxes pays almost nothing.

## Self-review

Checked: each rule of the brief against a test; callers of `DrawnDocument`, `DrawnNode`, `AppliedDocument`; writes during composition (same pattern as `ScrollIndexes`); no `!!`, wildcard import or `java.util.concurrent`; no code comment beyond short API docs; commit format and author; stale mentions in `specs/`, `docs/`, `.ai/`, `README.md` (only past design and task notes name `AppliedDocument`, none made wrong; nothing names the raising); T127 is not ticked.

## Choices I took

- The 1,000-row test draws bare boxes with the same modifier and calls `choose`, with a switcher in every row. The table asks for one switcher and a tap, but with one switcher only one node has the modifier and "one state for all nodes" could not fail. Compose gives no way to count the placements of a `DrawnNode` from a test.
- An overlap of 0.01 dp or less counts as touching. Without it, two dp values that should meet exactly differ by rounding and a node is raised. This number is mine, please confirm it.
- V is the union of the boxes of the shown variant's nodes, not one box around them.
- `SwitcherDescription.kt` holds several classes. The private ones (`Area`, `ShownIn`, `Step`, `SwitcherWay`, the walk) are only the parts of the description, and `SwitcherKey` is its one question to the caller. `Step` takes six constructor values because each is a separate fact of one node on the way up.
- A screen with choices and no switcher still gets one state for each box, switcher and component when it first composes, as the brief's design asks. No state is needed per new document. Old states are dropped once they outnumber the nodes two to one; no test covers that bound.
- With no choices, nothing runs in the drawing. The description is still built off the main thread.

## Not covered

- Losing the last switcher has no test of its own.
- A switcher nested in a switcher is tested on the description, not drawn.
- Nothing on a device.

## Noticed, not changed

From reading only: `SwitcherChoices.keepOnly` can leave a drawn switcher listening to a dropped state if it drops a switcher that is still drawn and has no choice, so the next tap on it would not show. A caller that passes all `switcherIds` of the shown document never does that.
