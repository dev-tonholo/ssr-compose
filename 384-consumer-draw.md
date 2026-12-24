Crew role: worker · Dispatched by: engineering-manager · Item: #384 (the drawing half of T127 on the device)

# Goal and why

The consumer draws the `selected` variant of a `Switcher` and ignores `Click.Local`. After this brief a tap on a local click shows the chosen variant at once, drawn over what follows it, moves nothing else, and keeps that choice across new documents. Telling the server is a later brief.

# Size and reason

Complex, about 500 changed lines, never more than 600. It touches the drawing of every node and must not slow large screens.

# Skills

`build-and-verify`. `system-architecture` before you write code.

# Facts and decisions

Base: commit 21caefdd, the head of `feat/387/draw-remote-click` on origin. Branch: `feat/384/consumer-draw`. It must hold `feat/387/draw-remote-click`: `git grep -n "fun Modifier.remoteClick" consumer/src/commonMain` finds it. Stop if not. It does not need the producer: tests build documents by hand.

The design is accepted (ADR 0018). Its rule, word for word: "A tap on a `Local` click shows the chosen variant at once, in a fixed box of the largest variant's size anchored at the switcher's top-left corner and drawn above the nodes after it, and sends `Switched(switcher, variant)`. ... the device moves nothing on its own. The device keeps its choice by switcher id across updates, also when a revision still names the older selected variant."

Paths below start at `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/`.

- `DrawnDocument.kt`, `DrawnNode`, on `main` lines 78 to 85:

```kotlin
is DocumentNode.Switcher -> PlacedNodes(
    nodes = node.variants[node.selected],
    width = node.width,
    height = node.height,
    modifier = modifier,
    drawing = children,
)
```

- Children of a `PlacedNodes` are measured at their own fixed size and placed at their own `x` and `y` (`PlacedNodes.kt`, `measureLaidOut`). Nothing clips them, except a scroll.
- `PlacedNodes` draws each child under `key(id)`, and recomposes a child only when its node object changes (`PlacedChild`). `PlacedLayout.update` handles a list of another size or other ids. Do not change `PlacedNodes.kt`.
- `RemoteClick.kt` (from the base): `Modifier.remoteClick(click: Click?)`, which returns `this` for `null` and `Click.Local`.
- Slot content of app components is drawn with the same `DrawnNode` (`internal/measure/MeasuredTree.kt`), so a composition local above `DrawnDocument` reaches it.
- `DocumentReconciler.kt` reconciles all variants and keeps unchanged nodes.

Decisions:

- New `SwitcherChoices`, `@Stable`, main thread: `fun variantOf(node: DocumentNode.Switcher): Int` gives the choice when there is one and it is in `node.variants.indices`, else `node.selected`. `fun choose(switcher: Int, variant: Int)`. `fun keepOnly(switchers: Set<Int>)`. One state object for each switcher id, so that a tap recomposes that switcher only, not every switcher of a 1,000-row screen.
- `internal val LocalSwitcherChoices = staticCompositionLocalOf<SwitcherChoices?> { null }`. With `null`, the switcher draws `selected`, as today. `DrawnDocument` and `DrawnNode` keep their signatures. Nobody provides it in an app yet. The off-screen measuring tree never needs it.
- The `Switcher` branch reads `variantOf(node)` in a small composable of its own.
- `Click.Local` is made clickable beside `Click.Remote`, with Compose's default indication, no label and no role. The tap calls `choices.choose(switcher, variant)` and then `LocalSwitched.current`, a `staticCompositionLocalOf<(switcher: Int, variant: Int) -> Unit> { { _, _ -> } }` that a later brief provides. A tap with no choices provided does nothing.
- The switcher's own layout keeps the size the parent gives it. Nothing else is measured or placed again because of a choice.
- "Drawn above the nodes after it": the nodes after it are also the later siblings of its parents. A `zIndex` only orders siblings. So while a switcher shows a variant whose extent (`max(x + width)`, `max(y + height)` of its nodes) passes its own box, that switcher and each of its ancestors are placed with `zIndex = 1`, all other nodes with 0. Keep the set of raised ids in one state, computed when a choice or the document changes, and read it in the placement block of a small layout modifier, so that no node recomposes for it. Add the modifier only when the document holds a switcher. Find ancestors with an explicit stack.
- A scroll clips its content at its viewport, and overflow past the end of the content cannot be scrolled to. Leave both. Say so in the report.
- A hidden variant is not composed, so its scroll position is lost when it is shown again. Leave it.

# Files to change

- add `SwitcherChoices.kt`, `SwitcherRaising.kt`
- change `DrawnDocument.kt`, `RemoteClick.kt`
- add `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/DrawnSwitcherTest.kt`

# Exact text or example

Tests use `withDesktopScene` (`jvmTest/.../consumer/testing/DesktopScene.kt`), provide `LocalSwitcherChoices` around `DrawnDocument`, render, and tap with `scene.sendPointerEvent` (press, then release). `documentOf` is in `sharedTest/.../testing/DocumentBuilders.kt`, `switcherNode` in `commonTest/.../testing/TextNodes.kt`.

The case that matters: a root box holds a card box (0, 0, 100 x 20) and, after it, a second box (0, 20, 100 x 40). The card holds a switcher of 100 x 20 whose second variant is 100 x 60 with a background. After the tap, a tap at (50, 40) reaches the switcher's second variant, not the second box, and the second box is still at y 20.

# Commands

```
./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt
./gradlew :consumer:compileAndroidDeviceTest
./gradlew build -x functionalTest --continue --configuration-cache
python3 .ai/scripts/check-links.py
python3 .ai/scripts/sync-agents.py --check
```

# Done

| Test | Break that must make it fail |
|---|---|
| given a local click, when tapped, then the chosen variant shows at once | ignore `Click.Local` |
| given a larger variant, when shown, then the node after the switcher stays where it was | give the switcher `largestHeight` in the parent |
| given a switcher inside a card, when its larger variant shows, then it takes a tap over the box after the card | raise the switcher only, not its ancestors |
| given a raised switcher, when a smaller variant is chosen, then the later node is on top again | never lower |
| given a choice, when a new document still names the old selected variant, then the choice stays | drop the choice on each document |
| given a choice out of range in a new document, when drawn, then `selected` shows | no range check |
| given two switchers, when one is tapped, then only that one recomposes | hold all choices in one state |
| given no choices provided, when drawn, then `selected` shows and a tap does nothing | crash or choose |
| given a switcher in a scroll, when a variant is chosen, then it shows | |

The last row is a guard and needs no break. If a tap outside the parent's bounds does not reach the child even when raised, stop: see "When stuck".

One commit or two, each green alone: `feat(consumer): show the chosen variant of a switcher on a tap`.

# What could go stale

`specs/001-consumer-catalog-bridge/contracts/messages.md:61` stays true: no producer sends a switcher to this code yet in an app, and nothing provides the choices. KDoc of `remoteClick`. The device test `androidDeviceTest/.../DocumentSwitcherTest.kt` must still compile. Do not tick T127.

# Out of scope

`SsrScreen.kt`, `ConsumerSession.kt`, sending `Switched`, `PlacedNodes.kt`, `DocumentReconciler.kt`, the producer.

# When stuck

If Compose does not deliver the tap to content outside its parents, stop after what works and report which of the two fails, drawing or tapping. Do not make any node larger than the producer said. If a recomposition or layout count test fails, report it and do not change its numbers.

# Report

As `common.md` says, on `crew/report-384-consumer-draw`. Say that nobody looked at it on a device.
