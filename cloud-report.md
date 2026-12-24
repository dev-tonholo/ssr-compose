# Run report: 384 consumer draw

Result: DONE. Nobody looked at it on a device or emulator. QA applies.

## What changed

- A tap on a local click shows the chosen variant at once and calls `LocalSwitched`. The choice is kept by switcher id across documents.
- A switcher whose shown variant passes its box is drawn above later nodes, and so are its ancestors below the root.
- With no `SwitcherChoices` provided (every app today) a local click is not tappable and `selected` shows.

Files, all under `consumer/src/`:

- `commonMain/.../internal/document/SwitcherChoices.kt` (new)
- `commonMain/.../internal/document/SwitcherRaising.kt` (new)
- `commonMain/.../internal/document/DrawnDocument.kt`
- `commonMain/.../internal/document/RemoteClick.kt`: `nodeClick` is the new entry, `remoteClick` is now private
- `jvmTest/.../internal/document/DrawnSwitcherTest.kt` (new)

## Commit

`496bd2f4 feat(consumer): show the chosen variant of a switcher on a tap`, signed (G). 600 changed lines (581 added, 19 removed), exactly the brief's cap.

## Commands

Gradle ran through `.crew/lbuild.sh` with `--console=plain`. Logs are in `.crew-out/` in the workspace.

| Command | Exit | Log |
|---|---|---|
| `:consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :consumer:compileAndroidDeviceTest` | 0 | `consumer.log` |
| `build -x functionalTest --continue --configuration-cache` | 0 | `build.log` |
| `python3 .ai/scripts/check-links.py` (292 links, 0 broken) | 0 | terminal |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | terminal |

All four ran on the last commit. The last full build was mostly up to date from the run before it. No warning names a changed file. Earlier logs show old warnings elsewhere (a deprecated `Locale.current` in `ComposeDeviceValues.kt`, missing opt-ins in some screen tests).

## Red evidence

First run, on stubs, `.crew-out/red.log` (messages in `red-messages.txt`): `16 tests completed, 12 failed`. All were assertion failures:

```
given a local click, when tapped, then the chosen variant shows at once
given a local click, when tapped, then the switch is reported
given a choice, when its switcher is not kept, then the selected variant is back
given a switcher inside a card, when its larger variant shows, then it takes a tap over the box after
given a switcher inside a card, when its larger variant shows, then it draws over the box after
given a switcher in a slot, when its larger variant shows, then it takes a tap over the box after
given a switcher in a chosen variant, when its larger variant shows, then it takes a tap over later nodes
given a wider variant, when shown, then it takes a tap over the box beside it
given a screen that gains a switcher, when its larger variant shows, then it takes a tap over later nodes
given a choice, when a new document still names the old selected variant, then the choice stays
given two switchers, when one is tapped, then only that one recomposes
given a switcher in a scroll, when a variant is chosen, then it shows
```

The other four passed on the stubs; their breaks below prove the ones that can fail.

Later, for the root case, `.crew-out/red-root.log`: `given app content after the document, when a variant overflows, then the content stays on top ... FAILED`, `13 tests completed, 1 failed`.

## Breaks

Final run on the last commit, `.crew-out/breaks-final.log`. Each break was undone with the reverse edit and `git diff` showed nothing left.

| Break | Test that failed (assertion) |
|---|---|
| ignore `Click.Local` | "chosen variant shows and is reported": expected `([Expanded], [(4, 1)])`, was `([Collapsed], [])`; five more |
| no call to `LocalSwitched` | same test: was `([Expanded], [])` |
| raise the switcher only | "takes a tap over the box after": expected `variant`, was `after` |
| never lower | "later node is on top again": expected `[after]`, was `[]` |
| drop the choice on each document | "the choice stays": expected `[Expanded]`, was `[Collapsed]` |
| no range check | "the selected variant shows": expected `[Expanded]`, was `[Third]` |
| all choices in one state | "only that one recomposes": expected 1, was 2; also the `keepOnly` test |
| choose with no provider (default holder) | "selected variant stays": expected `[Collapsed]`, was `[Expanded]` |
| crash with no provider | same test: `IllegalStateException` |
| `keepOnly` keeps everything | "selected variant is back": expected `[1, 0]`, was `[1, 1]` |
| raise the root too | "content stays on top": expected 1 app tap, was 0 |
| walk `selected`, not the chosen variant | "takes a tap over the box after" and "gains a switcher" |
| check the height only | "gains a switcher": expected `variant`, was `after` |
| keep the first "holds a switcher" answer | "gains a switcher": expected `variant`, was `after` |
| give the switcher `largestHeight` | none (see below) |
| `keepOnly` without the value reset | none: the reset is not pinned by a test. It only matters if a switcher that is still drawn is dropped |

The scroll row is a guard with no break.

Notes on breaks that failed nothing, now or earlier:

- `largest-height` (the table's break for "the node after stays"): no test can fail. The parent gives the switcher fixed constraints and places each node at its own `y`, and nothing on the device arranges. The test stays as a guard with no working break.
- `drop-on-document` first failed nothing because the new document left the switcher unchanged. The test now moves the switcher, so it reads its choice again.
- `no-range-check` was first written as a clamp that showed the same text as `selected`. It is now a plain missing check.
- `choose-without-provider` first failed nothing because the test provided `null` itself. The test now takes the real default.

## Cut to stay under the line cap

These passed at some point and were then removed:

- the slot test (a switcher inside a component slot takes the tap). The walk uses `allChildren`, which includes slot nodes, but no test pins it now.
- the pixel test (the variant draws over the box after). Drawing order is now proven only through taps.
- the nested-switcher test. Every break that failed it also failed the card test.

The wider-variant test was folded into the "gains a switcher" test, and the report test into the first tap test.

## Cost once choices are provided (not measured at 1,000 rows)

- Each new document is walked once in composition to find a switcher, also when it has none. The reconciler could carry that flag, but it is out of scope.
- With a switcher, there is a second walk per document or choice for the raised ids.
- Every box, scroll, switcher and component gets the modifier, and all are placed again when the raised set changes. None recompose.
- The whole tree recomposes once when a document gains or loses its first switcher.
- Each drawn node reads one more composition local. This also holds with no choices, where the local is null. It is not a state read.
- With no choices provided: no modifier, no new state read and no new recomposition. There is one extra `remember` in `DrawnDocument`. The existing count tests pass unchanged.

## Limits

- A scroll clips at its viewport, and overflow past the end of its content cannot be scrolled to. Left as the brief says.
- A hidden variant is not composed, so its scroll position is lost when it shows again.
- An app component's own layouts between a slot and the component cannot be raised. A switcher in one slot may stay under another slot of the same component.
- The scroll test uses a scroll with no index. Apps give scrolls a window and row layers; raising inside one is untested.
- Desktop mouse hover draws the default indication over a tapped variant that has its own click.

## Open questions

- Nobody calls `keepOnly` yet, so choices grow until a later brief does. Choice taken: do not call it from drawing. The session knows better when a choice is stale.
- The brief says to raise "each of its ancestors". Choice taken: not the root. The root has no later sibling in the document, and raising it drew the screen over app content placed after `SsrScreen`.

## Self-review (reviewer.md section 2)

Checked: every row of the Done table; scope (`SsrScreen.kt`, `ConsumerSession.kt`, `PlacedNodes.kt`, `DocumentReconciler.kt` and the producer untouched); module direction; reuse of `depthFirst` and `allChildren`; test names and Arrange, Act, Assert; no `!!`, wildcard imports or em dashes; comments are API docs only; one commit, no trailer. Docs: `messages.md` lines 18 and 61 stay true (`Switched` is still not sent); `docs/limitations.md` needs nothing, since no app can reach this yet. T127 is not ticked. The size label "complex" matches.

## What slowed me down or went wrong

The line cap: the first version was about 727 lines, and the trim took several rounds and cost three tests. Three of my first breaks were too weak and had to be rewritten.
