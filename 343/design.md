# T151 (#343): a pool of row layers

Design, 2026-12-21, by the system-architect. Read on `main` at `411afd4e`, T152 at `b78310ff`, the T151 branch at `16eed785`, and the Compose UI 1.13.0 sources (Android and desktop jars). Nothing was built or run.

## The design in short

- Each outermost scroll of a shown screen owns one `RowLayers`: a set of graphics layers it creates itself.
- When the scroll places its near rows, a row that already has a layer keeps it. A row that left gives its layer back, and a row that entered takes it.
- The layer is stored on the row's `ChildSlot` from T152. The slot belongs to one node id, so layers are keyed by id with no map.
- The pool grows to the most rows that were near at once, never past 480 per scroll, and never shrinks while the scroll is on screen. All layers are released when the scroll leaves the composition.
- A scroll inside another scroll, and a scroll in the slot of an app component, get no layers. They draw as they do on `main`.
- The `modifier` parameter that the T151 branch added to `NodeDrawing.Draw`, `SlotHost.SlotNode` and `PlacedNodes` is not needed. That code does not land.

## 1. Boundaries

Only `consumer` changes, in `internal/document`. No public API, wire format, `core`, producer or dependency change.

| Piece | Owns | Must not know |
|---|---|---|
| `RowLayers` (new) | Its layers, which row holds each one, the limit, the release | Scroll position, geometry, document nodes |
| `ChildSlot` | The one layer its row holds now, or none | How layers are made or shared |
| `ScrollWindow` | What it takes to place near rows, now also the scroll's `RowLayers` or null | Who created them |
| `placeNear` | Which rows are near, and the order: keep, take back, place | Compose's layer internals |
| `ScrolledNodes` | Whether this scroll gets a `RowLayers`, and its life in the composition | When layers move |

## 2. Interfaces

All internal.

```kotlin
/** The layers one scroll draws its near rows in, each moved from a row that left to a row that entered. */
internal class RowLayers(private val context: GraphicsContext) : RememberObserver {
    fun beginPass()
    fun keep(row: ChildSlot)
    fun takeBackFromLeftRows()
    fun layerOf(row: ChildSlot): GraphicsLayer?
    override fun onRemembered() = Unit
    override fun onForgotten() = release()
    override fun onAbandoned() = release()
}

/** One layer of a [RowLayers], the row that holds it, and the last pass in which that row was near. */
internal class RowLayer(val graphics: GraphicsLayer) {
    var row: ChildSlot? = null
    var pass = 0
}

internal const val MAX_ROW_LAYERS = 480

@Composable
internal fun rememberRowLayers(): RowLayers {
    val context = LocalGraphicsContext.current
    return remember(context) { RowLayers(context = context) }
}
```

Behaviour of `RowLayers`, which holds two lists, `all` and `free`, and a pass counter:

| Function | What it does |
|---|---|
| `beginPass` | Adds 1 to the pass counter. |
| `keep` | Writes the current pass on the row's layer, if it has one. |
| `takeBackFromLeftRows` | For each of `all` with a row and an older pass: sets `row.layer = null` and its own `row = null`, and adds it to `free`. |
| `layerOf` | Returns the row's layer. If it has none, takes the last of `free`, or creates one while `all` holds fewer than `MAX_ROW_LAYERS`, or returns null. A layer it hands out gets the row and the current pass. |
| `release` | Clears `row.layer` on every row that holds one, calls `releaseGraphicsLayer` on all of `all`, and empties both lists. |

Changes to existing code, on top of T152:

```kotlin
internal class ChildSlot(val id: Int, node: DocumentNode) {
    var layer: RowLayer? = null   // plain field, touched only while placing
}

internal class ScrollWindow(
    val state: ScrollState,
    val orientation: DocumentNode.Scroll.Orientation,
    val index: ScrollIndex,
    val layers: RowLayers? = null,
)

internal fun Placeable.PlacementScope.placeNear(
    band: NearBand,
    placeables: List<Placeable>,
    slots: List<ChildSlot>,
    layers: RowLayers?,
)
```

- `NearBand` is a new internal class in `ScrollWindow.kt`. It takes over the band arithmetic of today's `placeNear` unchanged, right to left included, and offers one `inline fun forEachChild(action: (position: Int, x: Int, y: Int) -> Unit)` that visits the near children in document order.
- With `layers == null`, `placeNear` does one walk, calls `place(x, y)` for each near row, and never reads `slots`.
- `PlacedLayout.measure` passes its slots to `measureLaidOut` as `() -> List<ChildSlot>`, read inside the placement block like `placed`. `measurePlacedNodes`, which only tests call, passes an empty list and has no layers.
- `PlacedGeometry.hasSameWindowAs` also compares `layers` by identity. Without this, a window that gets another `RowLayers` would keep placing rows with released layers. The pool travels in the window, not in `PlacedLayout`, so a scroll that gets its index later also gets its pool.
- `DrawnNode` and `DrawnChildren` get `insideScroll: Boolean = false`. `DrawnNode` creates its `DrawnChildren` with `insideScroll || node is DocumentNode.Scroll`, and that value is one more key of its `remember`.
- `ScrolledNodes` calls `rememberRowLayers()` only when it has an index and `insideScroll` is false.

`GraphicsContext`, `LocalGraphicsContext` and `placeWithLayer(x, y, layer)` are stable public Compose API. Compose Foundation places lazy list items the same way (`LazyLayoutItemAnimation.kt:109` and `:254`).

## 3. Data flow

### One placement pass

It runs when the scroll moves, a row moves, or the children change. It does not run when one row's text changes (T150).

1. `beginPass()`.
2. First walk over the near rows: `keep(slot)`.
3. `takeBackFromLeftRows()`.
4. Second walk, in document order: `layerOf(slot)`, then `placeWithLayer(x, y, layer)`, or `place(x, y)` when it returns null.

Step 3 comes before step 4 so a jump reuses the layers of the rows that left. Taking them back afterwards would double the pool on a jump. The second walk keeps document order, because the order of placing is the order of drawing (invariant 21).

Running the pass twice with the same state gives the same result, so an extra pass from an alignment query or a lookahead does no harm. The viewport of a document's scroll comes from the document's own box, so lookahead and the normal pass see the same near rows.

### Why a near row is not drawn again

`NodeCoordinator.placeSelf` (415-477) compares the given layer with the last one by identity. The same object means nothing is recreated. A move only calls `layer.move`. A changed text makes only that row's layer dirty.

### What happens to the content when a layer moves

1. Row B is placed with the layer that row A had. Compose makes a new owner object for B, which starts dirty, sets the layer's position and tells the scroll's layer to draw again.
2. After the scroll's placement block, Compose sees that A was not placed and calls `releaseLayer()` on it (`MeasurePassDelegate.kt:276-284`). A's owner object has no graphics context, so it does not release the layer and writes nothing to it.
3. On the next draw B records its own content over A's. A's old pixels are never shown, because the dirty layer records before it draws.

A keeps a stale reference to the layer in `drawBlockParentLayer`. That is harmless now: the layer is one of the pool's.

### The rule that makes this safe

`MeasurePassDelegate.replace()` (714) can place a row again without its scroll, using the last layer the row was given. If that layer now belongs to another row, both would draw into it and the position would be overwritten.

This cannot happen inside one scroll. `replace()` runs only for a node its parent placed in the last pass (`MeasureAndLayoutDelegate.kt:610-619`), and a layer is taken only from a row the current pass does not place.

It could happen if a layer left a scroll at any other moment, for example when the scroll itself stops being placed. So a layer changes rows only inside the placement pass of its own scroll.

### Life of the pool

| Event | What happens |
|---|---|
| First placement | Layers are created, one per near row. |
| Scrolling | Layers move. New ones are made only when more rows are near than ever before. |
| Viewport or rows get smaller | Extra layers wait in `free`. The pool does not shrink. |
| A row is removed | The next pass takes its layer back. Removing a child always leads to a placement. |
| A problem hides the screen | Rows keep their layers. When the screen shows again they get the same ones. |
| Another screen, a switcher variant without the scroll, or the activity is destroyed | The composition drops the scroll, and `onForgotten` releases every layer. |
| The activity stops | Nothing. The composition lives on, and so do the layers, as for any Compose layer. Android may drop their display lists; Compose records them again on the next draw (`recreateDisplayListIfNeeded`). |
| The graphics context changes | `remember(context)` makes a new `RowLayers` and releases the old one. |

The pool must not shrink while the scroll lives. The last row that drew with a layer still refers to it, so releasing it mid-life brings the leak back: a keyboard that opens and closes at different scroll positions would leave a few more released layers each time.

## 4. Constraints and numbers

| Concern | Number or check |
|---|---|
| Draw time | `single-row-1000` on the Moto G6: `AndroidOwner:draw` down at least 4 ms, median main thread down at least 3 ms. The per-row version gave 4.8 and 4.5. |
| Memory | At most 4 MB of PSS over base after the full `rows-1000` scroll, reject above 8 MB. |
| Layers per scroll | The most rows near at once, at most 480. |
| Work per one-row update | None in the pool. The placement pass does not run. |
| Work per scroll step | Two walks over the near rows, about 155 on the Moto G6, plus one walk over the pool. |

Allocations:

| When | What | Grows with |
|---|---|---|
| One-row update | Nothing | - |
| Placement pass | One `NearBand` | Nothing |
| A row enters the band | One owner object made by Compose. It reuses these for its own layers but not for given ones. | Rows entering in that step |
| Pool growth | One layer and one `RowLayer` | The high-water mark, at most 480 |
| Per child | One field on `ChildSlot`, 40 to 80 KB for 10,000 children | Children, once |

The limit of 480 comes from the memory limit. A View based layer costs about 8.2 KB on the Galaxy S8 and 5.6 KB of native heap on the Moto G6, and a `GraphicsLayerV29` about 6.7 KB on the Pixel. 480 layers at 8.2 KB are 3.8 MB, just under 4 MB. A 1,200 dp tall tablet that shows 72 dp items with four leaves each has about 200 near rows. Rows above the limit are placed with no layer and draw into the scroll's layer, as on `main`.

Trade-offs: we own about 120 lines of layer code until Compose fixes the field, and nested scrolls do not get the gain. In return, memory depends on what is near the screen and not on what was ever shown.

## 5. Invariants

Numbers follow T152's 41. If another design takes them first, use the next free ones. T151's 33, 34 and 35 stay. Number 36 is replaced.

| No. | What must stay true | Enforced by |
|---|---|---|
| 33 | A change inside a near row draws no other near row. | Slice 1, test 1 |
| 34 | A layer changes no pixel: overflow shows, and each row is at its box after a move or a scroll. | Slice 1, tests 2, 3, 6; slice 2 |
| 35 | Every shown revision is reported handled once. | T150's tests, unchanged |
| 42 | A scroll never holds more layers than its most near rows at once, nor more than 480. | Slice 1, tests 4 and 8 |
| 43 | A row that stays near keeps its layer, also when rows are inserted before it. | Slice 1, test 5 |
| 44 | A layer has one row at a time, and changes rows only in its own scroll's placement pass. | Slice 1, tests 6 and 7 |
| 45 | When the scroll leaves the composition, all its layers are released. | Slice 1, test 9 |
| 46 | A scroll inside a scroll or a slot creates no layer. | Slice 1, test 10 |

## 6. Risks and edge cases

| Case | How it is handled |
|---|---|
| Nested scroll | No layers. When an outer row leaves, the inner scroll's placement pass stops running and would hold its layers. 100 carousels with 8 near cards each would hold 800. A change in a card draws that carousel's near cards again, not the rest of the outer scroll, because the inner scroll has its own clip layer. |
| Several scrolls side by side | One pool each, so the limit of 480 and the 4 MB behind it are per scroll, not per screen. Each pool holds only what that scroll had near at once. A screen usually has two or three such scrolls. |
| 10,000 rows of zero height, or all at one place | All are near. 480 get layers, the rest are placed plainly. |
| Scroll with unordered children | Today's pass visits all children. Two walks double that, at most 20,000 steps per scroll step. Only a document whose children go backwards along the axis hits it. |
| Horizontal and right to left | `NearBand` keeps today's mirrored band. `placeWithLayer` does not mirror `x`, the same as `place`. `ScrollWindowTest` covers both and now runs through the pool. |
| Slots of app components | `MeasuredTree` passes no scroll index, so there is no window and no layers. The two contract texts that say this costs speed only stay true. |
| Switcher | A variant without the scroll disposes it, and the pool is released. A switcher inside a row draws in that row's layer. |
| Shadows, borders and glyphs outside the row | The layer does not clip. On Android 9 the container has `clipChildren = false`, and on API 29 and later `clipToBounds = false`. Checked on desktop by test 2 and on phones by slice 2. |
| Accessibility and touch | A given layer has no clip, scale or alpha, so bounds and touch are the same as with no layer. `ScrollAccessibilityTest` must give the same result as `main`. |
| Two children that swap places with equal boxes | T152 writes a new slot list and Compose measures again, so the pass runs. The layer follows the slot, so it follows the id. |
| Layers inside a row | A nested scroll, or an app component that clips or has a shadow, has its own Compose layer. Far rows still hold those after they are released, on `main` today as well. The pool cannot help. Only the Compose fix does. |

### API levels and desktop

| Where | Layer class | State |
|---|---|---|
| API 23 to 27 | `GraphicsLayerV23`, or the View one if that fails | Unproven, see U2 |
| API 28 | View based `GraphicsViewLayer` | Prototype passed on the Galaxy S8 |
| API 29 and later | `GraphicsLayerV29` | Prototype passed on the Pixel 7 Pro, API 37 |
| Desktop | Skiko `RenderNode` | Prototype passed the JVM tests. `NodeCoordinator`, `MeasurePassDelegate` and `MeasureAndLayoutDelegate` are the same files as on Android. |

`LocalGraphicsContext` reads `LocalOwner`, which throws when there is no UI. `DrawnDocumentBindingsTest` composes a scroll that way, with no index. So the local is read only in `rememberRowLayers`, behind the index check.

### When Compose clears the field

Detection: on each Compose upgrade, look for `drawBlockParentLayer` in `NodeCoordinator.kt`. If the release branch of `updateLayerBlock` clears it, run the case `given_a_plain_layout_that_places_near_rows_with_layers__when_scrolled__then_record` of `.crew/343-t151-memory/RowLayerMemoryProbeTest.kt` on an API 28 phone. It is plain Compose, so it needs no library switch; delete the cases that set `rowLayerMode` so the file compiles. About 73 Views at the bottom means fixed, about 1,012 means not. No test in the repo should pin this, by testing rule 10.

Removal, one small pull request:

1. In `placeNear`, replace both walks with one that calls `placeWithLayer(x = x, y = y)`, the form in which Compose makes the layer.
2. Delete `RowLayers.kt`, `ChildSlot.layer`, `ScrollWindow.layers` and `insideScroll`. Nested scrolls then get layers too, since Compose frees them.
3. Drop tests 4, 8, 9 and 10. The others stay and must pass.

## 7. Rejected alternatives

| Alternative | Why not |
|---|---|
| A layer modifier per row, the T151 branch | Memory grows with every row ever shown. |
| One pool for the whole screen, where a hidden nested scroll gives its layers back in `onUnplaced` | It would give nested scrolls layers. But their rows remember their last layer, and `replace()` can use it after it went to another scroll. It is safe only if Compose always runs the inner scroll's placement first, which is true in 1.13.0 by reading but not promised. See decision 1. |
| A map from node id to layer | T152's slot already is one object per id. A map adds hashing and boxing to each step. |
| Shrinking the pool | Brings the leak back, see section 3. |
| One walk that takes layers back at the end | A jump doubles the pool. |
| Clearing the field by reflection | Breaks on any Compose release. |
| Layers on changed rows only, or one per group of rows | Measured in the report: the first change of each row draws all, or 19 other rows are drawn. |

No ADR: this is an internal drawing choice around a library bug, as the owner agreed for T151.

## 8. Slices

Both start from a `main` that has T152. A new branch, not the T151 one.

### Slice 1: the pool

Goal: rows of an outermost scroll draw in pooled layers. About 150 lines of code and 600 of tests. Depends on T152.

| File in `consumer/src/commonMain/.../internal/document/` | Change |
|---|---|
| `RowLayers.kt` | New: `RowLayers`, `RowLayer`, `MAX_ROW_LAYERS`, `rememberRowLayers` |
| `ScrollWindow.kt` | `layers` on `ScrollWindow`, new `NearBand`, `placeNear` in two walks |
| `PlacedNodes.kt` | `ChildSlot.layer`, slots passed to placement, `layers` in `hasSameWindowAs` |
| `DrawnDocument.kt` | `insideScroll`, and `rememberRowLayers()` in `ScrolledNodes` |

From the T151 branch take only `RowLayersTest.kt` and the `pixels()` and `drawNextFrame()` helpers of `ScrolledRowsScene.kt`. Its other test changes only follow the `modifier` parameter.

New test helper `CountingGraphicsContext(delegate: GraphicsContext) : GraphicsContext by delegate`, in `consumer/src/jvmTest/.../internal/document/`. It counts created layers and keeps the set that is still live. A test provides it through `LocalGraphicsContext` inside the scene's content. Compose's own layers use the scene's context, so only pool layers are counted.

Tests first. 1 to 3 are the ones in `RowLayersTest`, unchanged. 4 to 10 go in a new `RowLayerPoolTest`.

| No. | Name | Break that must make it fail |
|---|---|---|
| 1 | `given rows in a scroll, when one text changes, then the row draws new pixels and no others do` | Place with `place` only. |
| 2 | `given a row that draws below its box, when another row changes, then the overflow still shows` | Set `clip = true` on created layers. |
| 3 | `given a thousand rows scrolled away and back, when a row moves, then every row sits at its box` | Skip placing a row that kept its layer. |
| 4 | `given a thousand rows, when scrolled to the end and back twice, then there are only as many layers as rows near at once` (10 dp rows in a 100 dp viewport, first jump from the top to the middle: 30 layers) | Remove `takeBackFromLeftRows` (hundreds), or call it after the second walk (50 after the first jump). |
| 5 | `given near rows, when a row is inserted above them, then the rows that stay near are not drawn again` | Key layers by position, as the prototype does. |
| 6 | `given a thousand rows scrolled by jumps, when some rows come back, then the pixels are those of a new scene` (offsets 5,000, 200, then 100 px) | Do not clear `row.layer` when a layer is taken back. At 100 px rows 0 to 9 then share layers with rows 20 to 29. |
| 7 | `given a scrolled list hidden by a problem, when the next revision clears it, then the pixels are those of a new scene` | Release the layers when the scroll stops being placed, and leave them on the rows. |
| 8 | `given six hundred rows near at once, when shown, then 480 layers exist and every row is drawn` | Remove the limit. |
| 9 | `given a shown scroll, when the screen no longer has it, then every layer is released` | Empty `onForgotten`. |
| 10 | `given a scroll in a scroll and a scroll in a slot, when shown, then only the outer scroll's rows have layers` | Pass `insideScroll = false` from `DrawnChildren`. |

Tests 4 and 6 need exact jumps. The scene's `scrollBy` helper uses the semantics action, which animates, so on the way the band meets 31 rows and not 30. These two compose `PlacedNodes` directly, as `ScrollOfTexts` in `StableLayoutTest` does, with their own `ScrollState` and `ScrollWindow(..., layers = rememberRowLayers())`, and move it with `state.dispatchRawDelta(delta)`.

If test 7 is red with the design as written, stop and return it to the architect (see U1).

Commands: `./gradlew --no-daemon :consumer:jvmTest` while building; `./gradlew build` and `./gradlew check --configuration-cache` before the pull request.

What goes stale: the T151 part of `research.md`, one line in its T152 part, the T151 line of `tasks.md`, and the pull request text of #466. The text is under "Text to land".

### Slice 2: the same pixels on phones

Goal: prove the pool on Android layers with content that leaves its row, and after a stop. Tests only, about 200 lines. Depends on slice 1.

New `consumer/src/androidDeviceTest/.../internal/document/RowLayersDeviceTest.kt`, using `DrawnTestDocument` and `rootPixels()`:

| Name | Break that must make it fail |
|---|---|
| `given_a_row_with_a_shadow_and_a_bar_below_its_box__when_scrolled_away_and_back__then_the_pixels_are_the_same` | `clip = true` on created layers |
| `given_a_scrolled_list__when_the_activity_stops_and_starts__then_the_pixels_are_the_same` | Release the layers on `ON_STOP` and keep them assigned |

Run on the Galaxy S8 and the Pixel 7 Pro. Read the result XML, since the task can report success when the install failed. Nothing goes stale.

### Gate before the merge: the Moto G6 pair

No code. Use the T151 procedure: signed `currentRelease`, speed compiled, same server build, both arms built the same day. Base is `main` with T152, head is slice 1. The base APK already built is from `411afd4e`, without T152, so it cannot be used.

| Check | Run | Pass | Reject |
|---|---|---|---|
| Draw per update | `single-row-1000`, 3 legs per arm | down at least 4 ms | down less than 2 ms |
| Median main thread per update | same | down at least 3 ms | worse than base |
| Total PSS after the scroll | `rows-1000`, 80 swipes down and 80 up, 5 legs per arm | at most 4 MB over base | more than 8 MB over |
| Native heap after the scroll | same | at most 2 MB over base; about 0.9 expected | more than 4 MB over |
| Views, from `dumpsys meminfo` | same | at most 200, and the same at the bottom and back at the top; about 168 expected, against 2,013 before | more than 480 over base |
| Frames over 33 ms in the scroll | same | no worse than the base spread | worse |
| `rows-1000`, `home-100`, first show, acknowledgements, screens | as in T151 | no worse than the base spread, each revision handled once, same screens | otherwise |

Results between pass and reject go to the owner. This gate does not decide SC-017; T145 does.

PSS differed by about 9 MB between base legs last time, while native heap was very steady on every leg. If the 95% interval of PSS crosses 4 MB, native heap and Views decide (decision 3).

The Galaxy S8 covers API 28 memory: `probe.sh` with the `pool` case and 1,000 rows. The Pixel 7 Pro covers `GraphicsLayerV29` with the same case. The saved probe needs two edits, because the mode switch lives only in the prototype patch: remove every use of `rowLayerMode` and the cases for other modes, and repeat the trip down and up with one more `record`. Pass is at most 80 Views on the S8, the same after the second trip, and every layer held by a far row reporting `released=false` on both. Pixels on both phones come from slice 2. Neither phone gives a time result for SC-017.

## 9. Validation checklist

1. No file outside `internal/document` changes in `consumer/src/commonMain`, and `NodeDrawing.Draw` still takes one argument.
2. `RowLayers` is the only code that calls `createGraphicsLayer` or `releaseGraphicsLayer`.
3. `LocalGraphicsContext` is read only in `rememberRowLayers`, which is called only with an index and outside another scroll.
4. `placeNear` keeps, then takes back, then places, in document order.
5. The pass allocates one `NearBand` and no list, set, map or boxed number.
6. Taking a layer back clears both `row.layer` and the layer's `row`.
7. No code releases a layer while its scroll is composed, apart from a change of graphics context.
8. `hasSameWindowAs` compares `layers`.
9. `MAX_ROW_LAYERS` is 480, and rows above it are still placed.
10. Tests 1 to 10 were seen red with the breaks listed.
11. `ScrollWindowTest`, `ScrollWindowDensityTest`, `ShortChildLoopTest`, `ChildStateKeptTest`, `StableLayoutTest` and `RevisionHandledTest` pass unchanged.
12. The slot scroll sentences of `docs/limitations.md` and `consumer-api.md` are as on `main`.
13. The Moto G6 table is filled in with both revisions and APK hashes.

## Decided on 2026-12-21

1. Layers only for the outermost scroll: option A.
2. No layers for a scroll in the slot of an app component.
3. When PSS is too noisy, native heap (at most 2 MB over base) and the View count decide. The 4 MB and 8 MB limits stay.
4. At most 480 layers per scroll.

## Unproven

| No. | Fact | Settled by | Waits for it |
|---|---|---|---|
| U1 | A hidden screen that shows again places its rows with the right layers. By reading, yes. | The test below, or test 7 of slice 1 | Slice 1, only if red |
| U2 | API 23 to 27 behave the same. | The emulator run below | Nothing. A failure goes to the architect before release. |
| U3 | Compose always places a nested scroll before its rows when it comes back. | The pixel test described below | Only option B |
| U4 | The time gain and memory on the Moto G6 with T152 as base. | The gate above | The merge |
| U5 | One new owner object per entering row does not hurt a fling. | The scroll row of the gate | The merge |

### U1: throwaway test, can run today on the prototype

On `16eed785` with `01-options-switch.patch` and `02-default-pool.patch` applied, add `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/HiddenScrollProbeTest.kt`:

```kotlin
package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontFamily
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.test.Test
import kotlin.test.assertContentEquals

private const val ROWS = 200
private const val NEAR_ROW = 26
private const val OFFSET = 500f

class HiddenScrollProbeTest {
    @Test
    fun `given a scrolled list, when it is hidden, changed and shown again, then it looks like a new one`() {
        val changed = textRowsDocument(rows = ROWS, changed = mapOf(NEAR_ROW to "changed"))
        val expected = withDesktopScene { scene ->
            scene.show(document = mutableStateOf(changed), hidden = mutableStateOf(false))
            scene.scrollBy(delta = OFFSET)
            scene.pixels()
        }
        val actual = withDesktopScene { scene ->
            val document = mutableStateOf(textRowsDocument(rows = ROWS))
            val hidden = mutableStateOf(false)
            scene.show(document = document, hidden = hidden)
            scene.scrollBy(delta = 2 * OFFSET)
            scene.scrollBy(delta = -OFFSET)
            hidden.value = true
            scene.settle()
            document.value = changed
            scene.settle()
            hidden.value = false
            scene.settle()
            scene.pixels()
        }
        assertContentEquals(expected = expected, actual = actual)
    }
}

private fun ImageComposeScene.show(document: State<ScreenDocument>, hidden: State<Boolean>) {
    setContent {
        val indexes = remember { ScrollIndexes() }
        val reconciled = DocumentReconciler.reconcile(held = null, received = document.value, density = 1f)
        indexes.update(indexes = reconciled.applied.scrollIndexes)
        DrawnDocument(
            document = document.value,
            fonts = { FontFamily.SansSerif },
            scrollIndexes = indexes,
            modifier = Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints = constraints)
                layout(width = placeable.width, height = placeable.height) {
                    if (!hidden.value) placeable.place(x = 0, y = 0)
                }
            },
            component = {},
        )
    }
    settle()
}
```

Command: `./gradlew --no-daemon :consumer:jvmTest --tests '*HiddenScrollProbeTest*'`. Green means yes. Different pixels mean no.

### U2: emulator run

Create an API 26 emulator and remove it with its image afterwards. Build the device probe with both patches, install it, then run `.crew/343-t151-memory/probe.sh <serial> api26.txt pool poolPixels`. Yes means `differingPixels=0`, and every far layer reports `released=false` under `GraphicsLayerV23`. No means any `released=true` or a differing pixel. The View count says nothing here, since this class makes no View.

### U3: only for option B

Add a scroll to a prototype of option B with 30 rows, each a horizontal scroll of 20 texts. Scroll the outer one by 5 viewports and back, 10 times, and compare `pixels()` with a new scene at the same offset, as in U1. Equal means yes. This shows it for 1.13.0 only, so the test would have to stay in the repo.

## Text to land

### `specs/001-consumer-catalog-bridge/research.md`

Replace the whole subsection "A layer per scroll row (T151, #343)", from its heading up to "A short child loop (T152, #343)", with:

> #### Pooled layers for scroll rows (T151, #343)
>
> Recorded on 2026-12-21, for SC-017. It replaces the first T151 design, a `graphicsLayer` modifier on each scroll child. It changes no wire format, public API or product behaviour, and needs no ADR. It builds on [T150](#stable-layout-when-nothing-moves-t150-343) and [T152](#a-short-child-loop-t152-343).
>
> ##### Why
>
> A scroll draws into one layer, so a change in one row recorded every near row again. A layer per row saved 4.8 ms of draw time per update on the Moto G6. It failed its memory limit: after a full scroll of `rows-1000` the app held 2,013 Views against 12, and 9.5 MB more PSS.
>
> The cause is in Compose UI 1.13.0. A row's `NodeCoordinator` keeps its released layer in `drawBlockParentLayer`. A scroll keeps far rows composed ([ADR 0041](../../docs/adr/0041-a-scroll-places-only-the-children-near-its-viewport.md)), so each row ever shown held one layer. With a pool, that reference points at a layer still in use. In a prototype on an Android 9 phone, 1,000 rows ended at 73 Views against 1,012.
>
> ##### The design
>
> - The outermost scroll of a screen owns a `RowLayers`. It creates layers through `LocalGraphicsContext` and places near rows with `placeWithLayer(x, y, layer)`.
> - A layer is held by the row's `ChildSlot`, so it follows the node id. A row that stays near keeps its layer and is not drawn again.
> - Each placement pass marks the near rows, takes layers back from rows that left, then places in document order. A layer changes rows only there, because Compose can place a row again by itself with the last layer it was given.
> - The pool grows to the most rows near at once, at most 480 (about 4 MB). Rows above that are placed with no layer. It does not shrink while the scroll is composed, since a layer released early would be held again. It is released when the scroll leaves the composition.
> - A scroll inside another scroll, or in the slot of an app component, has no row layers and draws as before.
> - A one-row update runs no placement and allocates nothing here. A placement pass allocates one object, whatever the number of rows.
>
> ##### Invariants
>
> 33\. A change inside a near row of an outermost scroll draws no other near row.
>
> 34\. A row's layer changes no pixel: content outside the row's box still shows, and each row is at its document box after a move or a scroll.
>
> 35\. Every shown revision completes its first draw once and is reported handled once.
>
> 36\. Replaced by 42.
>
> 42\. A scroll holds at most as many layers as it had near rows at once, and at most 480.
>
> 43\. A row that stays near keeps its layer, also when rows are inserted before it.
>
> 44\. A layer has one row at a time and changes rows only in the placement pass of its own scroll.
>
> 45\. When the scroll leaves the composition, its layers are released.
>
> 46\. A scroll inside a scroll or a slot creates no layer.
>
> ##### Rejected
>
> - One pool for the whole screen, shared with nested scrolls: a nested scroll that comes back could draw with a layer another scroll now uses.
> - A layer only on changed rows: the first change of each row draws all near rows, and memory still grows when many rows change.
> - One layer per group of rows: a change draws the whole group.
> - Clearing the Compose field by reflection: it breaks with any release.
>
> ##### Phone check that accepts it
>
> On the Moto G6, against `main` with T152: draw time per `single-row-1000` update down at least 4 ms, median main thread down at least 3 ms, and total PSS at most 4 MB over base after a full `rows-1000` scroll. Reject on draw down less than 2 ms or PSS more than 8 MB over. The View count must be the same at the bottom and back at the top.
>
> ##### When to remove it
>
> On each Compose upgrade, check whether `NodeCoordinator` clears `drawBlockParentLayer` when it releases a layer. When it does, `placeWithLayer(x, y)` without a layer is enough and `RowLayers` can go.
>
> Layers inside a row, such as those of a nested scroll or of an app component that clips, are Compose's own. A far row still holds them until Compose is fixed.

In the T152 subsection, replace "`childModifier` is left out here; T151 adds it when it merges." with "There is no `childModifier`: T151 places rows with pooled layers and needs no modifier."

In the same subsection, invariants 37 to 41 say they continue after T151's 36. That stays true.

### `specs/001-consumer-catalog-bridge/tasks.md`

Replace the T151 line with:

> - [ ] T151 [US1] Pooled layers for scroll rows: the outermost scroll owns a `RowLayers` in `<consumer>/internal/document/RowLayers.kt` and places its near rows with layers that move from rows that left to rows that entered, through `ScrollWindow.kt`, `PlacedNodes.kt` and `DrawnDocument.kt` ([research.md](research.md#pooled-layers-for-scroll-rows-t151-343), #343). After T152. Tests first: a one-row text change draws no other row, overflow still shows, rows sit at their boxes after a move and after jumps, the number of layers stays at the most rows near at once, and all layers are released with the scroll. Phone check with the limits that subsection gives; T145 keeps SC-017.

### `docs/limitations.md` and `contracts/consumer-api.md`

No change. Do not land the edits of the T151 branch to these files.

### What this replaces in `0dc5f521`

| Part of the T151 text | Now |
|---|---|
| Option 1, one shared `Modifier.graphicsLayer()` per child | Replaced by the pool |
| `NodeDrawing.Draw(node, modifier)`, `childModifier`, and the changes to `SlotContentBox`, `SlotHost` and `MeasuredTree` | Dropped |
| Slot scrolls get a layer per child | Dropped |
| Invariants 33 to 35 and tests 1 to 3 | Kept |
| Invariant 36, "not tested on JVM" | Replaced by 42, which is tested on the JVM |
| "Compose releases a layer when its row is unplaced" | Wrong in effect: released, but still held |
| Phone limits, owner decisions 2 and 3 | Kept, with native heap and Views added |
| The T152 text | Kept, apart from the `childModifier` sentence |
