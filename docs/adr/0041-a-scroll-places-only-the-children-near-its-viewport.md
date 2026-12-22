# 0041. A scroll places only the children near its viewport

- Status: Accepted on 2026-12-16 by the owner (merged in #430)
- Date: 2026-12-16
- Modules: consumer

## Context

On the 1,000-row screen every update holds the Moto G6's main thread about 1.5 s, and scrolling the same screen with no update makes most frames janky. Most of that time is spent laying out and drawing all 2,001 children of the root `Scroll` on every update, although about 30 of them are on screen (#343, the device audit of 2026-12-16). Architecture rule 14 says the consumer "places each node where the producer put it", and R20 invariant 1 says "every node is placed by the one internal positioned layout at its `x` and `y`". Both read as "every node is placed". The design and the probes are in [research.md, "Placing only near the viewport (T141, #343)"](../../specs/001-consumer-catalog-bridge/design/T141-placing-near-the-viewport.md#placing-only-near-the-viewport-t141-343).

## Options

1. Place every child, as today. Simple. Every update and every scroll frame lays out and draws the whole content.
2. Compose and measure every child, and place a child of a `Scroll` only while its own box is within one viewport of what is visible. Nothing is disposed, so app state is kept. In probe P65 the accessibility provider gave the same nodes as today and simulated scroll actions reached a far row, since a clipped child is already left out; TalkBack itself was not run. A child that was never placed cannot be scrolled to by its position (P67), and its placement callbacks stop while it is far. The loop that composes every child stays.
3. Compose only the children near the viewport, as a lazy layout does. Bounds composition too. Disposes app components far from the viewport, so the library would decide how apps keep state. Rejected in the 2026-12-09 design.

## Decision

Option 2. A child of a `Scroll` is placed while its own box meets the band from one viewport before the visible part to one viewport after it, and then exactly at the box the document gives it. In a right-to-left layout the visible part of a horizontal scroll is taken in document coordinates, since `horizontalScroll` mirrors its content there (P68). Every child is still composed and measured, so state is kept and every app component is still measured and reported (FR-076, rule 3f). The consumer still chooses no position, size or order.

Architecture rule 14's sentence becomes: "The consumer places each node where the producer put it, a child of a scroll only while its own box is within one viewport of what is visible (a scroll inside the slot of an app component places every child), and never arranges content on its own, in its public API or inside." R20 invariant 1's check becomes: "every node is placed by the one internal positioned layout at its `x` and `y`, except a child of a scroll whose own box is more than one viewport from what is visible, which is not placed, and a scroll inside the slot of an app component places every child".

## Consequences

- Good: an update and a scroll step place and draw only the children near the viewport. Every child is still measured. P66 halved the update time of a 2,001-row probe and cut the children placed per scroll step from 2,001 to 71.
- Good: in probe P65 the accessibility provider gave the same nodes as today for text rows, and simulated scroll-forward actions reached row 250 in both modes. TalkBack itself was not run; the hand walk with TalkBack is a merge gate for T141.
- Bad: `performScrollTo` cannot reach a child that was never placed (P67). Focus moving into a far child does not reach it from more than about one viewport away and nothing scrolls to it, and it does once the user scrolls it near; this was seen on the Pixel Tablet emulator with a hardware keyboard (research.md, "Device checks, before merge"). `BringIntoViewRequester` was not checked. A far child's placement callbacks stop while it is far. The owner accepted these as limits on 2026-12-16; T141's pull request writes them into docs/limitations.md, next to "Scroll containers and lazy lists", and into consumer-api.md.
- Bad: content a child draws more than one viewport outside its own box, which needs a developer to let it escape on purpose (unbounded `wrapContentHeight` or `wrapContentWidth`, a `required` size larger than the parent allows, an `offset` or `graphicsLayer` move), is not shown while the child is outside the band. The scroll clips to its bounds, so smaller overflow such as shadows and glyphs is always inside the band. The owner accepted this on 2026-12-16 (owner decision 6 in research.md); T141's pull request writes it into docs/limitations.md and consumer-api.md with the far-child limits.
- Bad: a scroll inside the slot of an app component is not windowed, since the tree that draws slot nodes has no scroll indexes. It places every child, as before, and costs speed only.
- Bad: composing every child stays O(n) per update of a scroll's child list.
- Follow-up: T141 builds it. The device checks in research.md gate the merge, and T145 records the results.
