# Pooled layers for scroll rows (T151, #343)

Details of [T151](../research.md#pooled-layers-for-scroll-rows-t151-343).

Recorded on 2026-12-21, for SC-017. It replaces the first T151 design, a `graphicsLayer` modifier on each scroll child. It changes no wire format, public API or product behaviour, and needs no ADR. It builds on [T150](T150-stable-layout.md#stable-layout-when-nothing-moves-t150-343) and [T152](T152-short-child-loop.md#a-short-child-loop-t152-343).

## Why

A scroll draws into one layer, so a change in one row recorded every near row again. A layer per row saved 4.8 ms of draw time per update on the Moto G6. It failed its memory limit: after a full scroll of `rows-1000` the app held 2,013 Views against 12, and 9.5 MB more PSS.

The cause is in Compose UI 1.13.0. A row's `NodeCoordinator` keeps its released layer in `drawBlockParentLayer`. A scroll keeps far rows composed ([ADR 0041](../../../docs/adr/0041-a-scroll-places-only-the-children-near-its-viewport.md)), so each row ever shown held one layer. With a pool, that reference points at a layer still in use. In a prototype on an Android 9 phone, 1,000 rows ended at 73 Views against 1,012.

## The design

- The outermost scroll of a screen owns a `RowLayers`. It creates layers through `LocalGraphicsContext` and places near rows with `placeWithLayer(x, y, layer)`.
- A layer is held by the row's `ChildSlot`, so it follows the node id. A row that stays near keeps its layer and is not drawn again.
- Each placement pass marks the near rows, takes layers back from rows that left, then places in document order. A layer changes rows only there, because Compose can place a row again by itself with the last layer it was given. A lookahead pass places the rows without layers and leaves the pool as it is. A pass that only computes alignment lines, where `coordinates` is null, also leaves the pool as it is, and places each row in the layer it already holds, so a later draw does not record it again.
- The pool grows to the most rows near at once, at most 480 (about 4 MB). Rows above that are placed with no layer ([limitations](../../../docs/limitations.md#scroll-containers-and-lazy-lists)). It does not shrink while the scroll is composed, since a layer released early would be held again. It is released when the scroll leaves the composition. A placement pass that draws ends by emptying each layer that no row took, so a waiting layer keeps no bitmap and no child layer of the row that left.
- A scroll inside another scroll, or in the slot of an app component, has no row layers and draws as before.
- A one-row update runs no placement and allocates nothing here. A placement pass allocates the list of near rows and one object of the pool, whatever the number of rows. Compose adds one for each row that enters the band.

## Invariants

33\. A change inside a near row of an outermost scroll draws no other near row.

34\. A row's layer changes no pixel: content outside the row's box still shows, and each row is at its document box after a move or a scroll.

35\. Every shown revision completes its first draw once and is reported handled once.

36\. Replaced by 42.

42\. A scroll holds at most as many layers as it had near rows at once, and at most 480.

43\. A row that stays near keeps its layer, also when rows are inserted before it.

44\. A layer has one row at a time and changes rows only in the placement pass of its own scroll.

45\. When the scroll leaves the composition, its layers are released.

46\. A scroll inside a scroll or a slot creates no layer.

## Rejected

- One pool for the whole screen, shared with nested scrolls: a nested scroll that comes back could draw with a layer another scroll now uses.
- A layer only on changed rows: the first change of each row draws all near rows, and memory still grows when many rows change.
- One layer per group of rows: a change draws the whole group.
- Clearing the Compose field by reflection: it breaks with any release.

## Phone check that accepts it

On the Moto G6, against `main` with T152, with the procedure and workloads of [T152](T152-short-child-loop.md#a-short-child-loop-t152-343): draw time per `single-row-1000` update down at least 4 ms, median main thread down at least 3 ms, and total PSS at most 4 MB over base after a full `rows-1000` scroll. Native heap is at most 2 MB over base, and there are at most 200 Views, the same number at the bottom and back at the top. When the 95% interval of PSS crosses 4 MB, native heap and the View count decide. Reject on draw down less than 2 ms, a median main thread worse than base, PSS more than 8 MB over, native heap more than 4 MB over, or more than 480 Views over base. Results between the two sets of limits go to the owner.

## When to remove it

On each Compose upgrade, check whether `NodeCoordinator` clears `drawBlockParentLayer` when it releases a layer. When it does, `placeWithLayer(x, y)` without a layer is enough and `RowLayers` can go.

Layers inside a row, such as those of a nested scroll or of an app component that clips, are Compose's own. A far row still holds them until Compose is fixed.
