# Design of the message that sends only what changed (#345, T143 and T144)

Mode: design, by the system-architect. Read on `main` at `0f7722c84b52efcb3db8cfb0a0e788ea550db36f`. `main` moved to `91146ab4` during the run. That move changed only documents, and the texts to land below fit it. Also read: `perf/346/show-when-queued` at `bb47e43d`, `perf/346/measure-on-arrival` at `6d4a512a`, `feat/340/viewport-route` at `f19f5ee8`, `346/design.md` on `crew/cloud-briefs`, and the sources of `org.jetbrains.compose.ui:ui-desktop` 1.13.0.

No product code changed. The condition in `tasks.md` stays: T143 and T144 start only when SC-020 still fails once SC-017 and SC-019 are met.

## Summary

- The new message is `ScreenPatch`. It names the revision it starts from, and carries two lists: nodes whose own fields changed, and child lists that changed.
- One changed text in a 1,000-row screen is a frame of about 230 bytes in place of 352,288. One row added at the top is about 15.7 KB.
- A patch always starts from the last revision the device answered with `shown = true`, in its confirmed form if it was pending. It never starts from a revision that was not shown.
- The device checks that it shows exactly that revision. If not, it says so with one new message, `PatchNotApplied`, and the producer sends the same revision again as a whole `Screen`. Until then the user keeps seeing the last correct screen.
- The base revision must be checked. On 3,877 random patches put on a wrong document, the structure alone noticed 1,007. It gave a wrong picture 2,214 times and the right one 656 times.
- A patch alone is not enough for an update with a round of app components. The 20.6 ms in the brief was measured before T149. T149 added a median of 11.0 ms to the same thread. So with free decoding a pending update still costs about 32 ms at the median. The device therefore also has to update its indexes from the patch and not walk the screen.
- Adding a row at the top is the risky case. My estimate for the phone is 33 to 63 ms, so it may miss 50 ms. The first slice measures it on the Moto G6.
- Server code must put `key(...)` around rows. Without it, one row added at the top changes every row, and the producer then sends the whole screen.

## 1. Boundaries

| Module and package | Owns | Must not know |
|---|---|---|
| `core`, `document` | What a patch is, how it changes a document, which patches do not fit, and the document rules after it. One function applies a patch, and both sides call it. | Sessions, revisions, codecs, who made the patch |
| `core`, `message` | `ScreenPatch` and `PatchNotApplied`, and their form in the JSON codec | How a patch is made |
| `producer`, `internal/session` | What the device shows, how changes are found, patch or whole screen, the answer to `PatchNotApplied` | How the device applies it |
| `producer`, `internal` (scene, measuring) | Nothing new. It still gives one whole document per revision and does not know that patches exist. | Patches |
| `consumer`, `internal/session` | Whether the base is the shown revision, and what to answer | How indexes are built |
| `consumer`, `internal/document` | The device's indexes after a patch | Sessions and messages |

The finding of changes is in `producer`, not in `core`. The contract says what a patch means. It does not say how a producer finds one, so a better way later is not a contract change. This moves part of what the text of T143 names.

## 2. Messages

### `ScreenPatch`, producer to consumer

| Field | Meaning |
|---|---|
| `revision` | The new revision. It rises like that of a `Screen`. |
| `base` | The revision the patch starts from. |
| `pending` | As in `Screen`, for the document that results. |
| `nodes` | Nodes of the base whose own fields changed. Each is a normal `DocumentNode` with every child list empty: `children` left out, each variant an empty list, each slot with its `width`, `height` and `space` and no `nodes`. Its new child lists are those of the base, changed by `lists`. |
| `lists` | The child lists that changed, each at most once. |

One entry of `lists`:

| Field | Meaning |
|---|---|
| `parent` | The node whose list it is |
| `slot` or `variant` | Which list, for a component or a switcher. Absent for a box or a scroll. |
| `splices` | Pieces cut and put in, in rising order. Each has `at` (a position in the list of the base), `remove` (how many nodes to take out, 0 by default) and `insert` (whole subtrees, empty by default). |
| `places` | Runs of children that only moved. Each has `from` (a position in the new list) and `x`, `y` or both: one number per child from there on. An absent axis stays. |

In code:

```kotlin
// core, dev.tonholo.ssrcompose.core.message
public data class ScreenPatch(
    val revision: Long,
    val base: Long,
    val pending: Boolean,
    val content: DocumentPatch,
) : ProducerMessage

public data class PatchNotApplied(val revision: Long) : ConsumerMessage

// core, dev.tonholo.ssrcompose.core.document
public data class DocumentPatch(
    val nodes: List<DocumentNode> = emptyList(),
    val lists: List<ChildListPatch> = emptyList(),
)
public data class ChildListPatch(
    val parent: Int,
    val slot: String? = null,
    val variant: Int? = null,
    val splices: List<Splice> = emptyList(),
    val places: List<Places> = emptyList(),
)
public data class Splice(val at: Int, val remove: Int = 0, val insert: List<DocumentNode> = emptyList())
public data class Places(val from: Int, val x: List<Float>? = null, val y: List<Float>? = null)

/** A document with the parent of each node, so a patch reaches a node without a walk. */
public class IndexedDocument private constructor(
    public val document: ScreenDocument,
    public val nodesById: Map<Int, DocumentNode>,
    public val parentsById: Map<Int, Int>,
) {
    public fun patched(patch: DocumentPatch): PatchedDocument
    public companion object { public fun of(document: ScreenDocument): IndexedDocument }
}
public class PatchedDocument(
    public val indexed: IndexedDocument,
    public val changedNodes: Map<Int, DocumentNode>,
    public val leftIds: Set<Int>,
    public val changesOrder: Boolean,
)
public class PatchDoesNotFitException(message: String) : Exception(message)
```

All of these carry `InternalSsrComposeApi`, and the list "What is public in `core`" in `data-model.md` gets them. On the JSON wire, `nodes` and `lists` sit at the same level as `revision`. `changesOrder` is true when a component was added, removed or put in another place among the others, or when a switcher's `selected`, its variants or a component's slots changed.

`ScreenDocument` checks its whole tree each time one is made. `patched` cannot use that. `core` therefore gets one internal way to make a `ScreenDocument` whose rules it already checked from the changes. Nothing outside `core` can call it.

A patch has no `screen` and no `fontVersion`. Revisions are unique in a session, so `base` already names the screen. A change of the font version is sent as a whole `Screen`.

### `PatchNotApplied`, consumer to producer

`revision` is the revision of a `ScreenPatch` the device could not put on what it shows. It is not an acknowledgement. The window of rule 14 stays full. The producer sends the document of that revision once more, as a whole `Screen` with the same `revision`, and the device handles that one as any `Screen`.

I did not reuse `ScreenApplied(shown = false)`. It already has two meanings (a size that differs, and a problem). With a third meaning, the producer would have to send the whole screen after every change of a size, or could stop for ever. It would stop because `FrameNumbering.frameToSend` returns null when the next read equals the last frame.

### What is one change

| Real case | How it is sent |
|---|---|
| A text, a color, a value or a size of a node changes | The node in `nodes` |
| `measured` changes, or a slot gets a size or a space | The component in `nodes`, without its slot nodes |
| A node is added | A splice with `insert` |
| A node is removed | A splice with `remove` |
| A node changes its kind and keeps its id | A splice that removes it and inserts the new one |
| A row goes to the top or the end of its list | Two splices: one removes it, one inserts it whole. The device keeps its object when it is equal, and Compose keeps its state, because the id is the same. |
| A node goes to another parent | As above, in two lists |
| The rows below a change move | `places` |
| A whole region changes | Each changed node on its own. When that is most of the screen, the whole `Screen`. |

There is no move with only an id. It would save the bytes of one row in a rare case. It would also let a hostile patch build a loop, a node that is its own parent. With whole subtrees that cannot be written down.

There is no list of changed fields in one node. A text node is about 200 bytes, and a field list needs a way to say "now absent" for each optional field.

### Example 1, complete: one text of a 1,000-row screen

Revision 42 changes the text of row 7. The other 2,001 nodes are not in the message.

```json
{"type":"ScreenPatch","revision":42,"base":41,"pending":false,"nodes":[{"type":"Text","id":1014,"x":16.0,"y":154.0,"width":83.333336,"height":19.0,"text":"Row 7 alpha 0042","style":{"size":16.0,"weight":400,"color":"#FF000000"}}]}
```

### Example 2: one row at the top of a 1,000-row screen

A row is a text and a component. The scroll gets a new content height, the row goes in at position 0, and the 2,000 nodes after it move down. This is the shape, with the 2,000 numbers cut. The complete message is in appendix A.

```json
{"type":"ScreenPatch","revision":42,"base":41,"pending":false,
 "nodes":[{"type":"Scroll","id":5,"x":0.0,"y":0.0,"width":360.0,"height":666.6667,"orientation":"Vertical","contentWidth":360.0,"contentHeight":23055.0}],
 "lists":[{"parent":5,
  "splices":[{"at":0,"insert":[
   {"type":"Text","id":3002,"x":16.0,"y":16.0,"width":83.333336,"height":19.0,"text":"Row 1001 alpha","style":{"size":16.0,"weight":400,"color":"#FF000000"}},
   {"type":"Component","id":3003,"x":107.333336,"y":16.0,"width":33.333332,"height":16.333334,"maxWidth":300.0,"maxHeight":null,"name":"Ticker","values":{"count":{"type":"WholeNumber","value":1001}}}]}],
  "places":[{"from":2,"y":[39.0,39.0,62.0,62.0,...,23016.0,23016.0]}]}]}
```

In a real session the new component has no report yet, so it carries `"measured":false` and the patch says `"pending":true`.

### The other cases, small

A component in a slot gets a value, and the device has not measured it yet:

```json
{"type":"ScreenPatch","revision":8,"base":7,"pending":true,"nodes":[{"type":"Component","id":9,"x":16.0,"y":16.0,"width":379.4,"height":160.0,"maxWidth":379.4,"maxHeight":811.4,"name":"Section","values":{"title":{"type":"Text","value":"Tomorrow"}},"slots":{"content":{"width":347.4,"height":20.0,"space":{"maxWidth":347.4,"maxHeight":null},"nodes":[]}},"measured":false}]}
```

The empty `nodes` of the slot means "as in the base". Row 500 of 1,000 is removed:

```json
{"parent":5,"splices":[{"at":998,"remove":2}],"places":[{"from":998,"y":[11493.0,11493.0,...]}]}
```

The first row goes to the end:

```json
{"parent":5,"splices":[{"at":0,"remove":2},{"at":2000,"insert":["the two nodes of the row"]}],"places":[{"from":0,"y":[16.0,16.0,...]}]}
```

Nodes are added in a slot:

```json
{"parent":9,"slot":"content","splices":[{"at":1,"insert":["the new nodes"]}]}
```

## 3. Data flow

### Producer

1. The scene gives a frame, as today: a whole document, a revision and `pending`.
2. The session asks its `HeldDocument` (new) for the base. None: go to step 6.
3. It compares the base with the new document. When it would write more than half of the nodes, it stops there and goes to step 6.
4. It applies the patch to the base with the function of `core`, and compares the result with the new document. Not equal, or an exception: step 6.
5. It encodes the patch and sends it, when the size rule of part 8 and the nesting limit allow it. Else step 6.
6. It encodes and sends the whole `Screen`, as today, with today's refusals.

All of this runs in the session's context, where encoding runs today, and never on the scene thread.

When the answer comes:

- `ScreenApplied(shown = true)`: the sent document becomes the base, in its confirmed form if it was pending.
- `ScreenApplied(shown = false)`: the base does not change. It is still the last shown one.
- `PatchNotApplied`, first time for the unacknowledged patch: there is no base, and the same document goes out as a whole `Screen` with the same revision. If the connection is still sending, this waits for it.
- `OpenScreen`, a refused or closed screen: there is no base.

`ScreenApplied` goes on to the scene as today. `PatchNotApplied` does not. The scene sees one frame that took longer.

### How changes are found

Walk both trees together from the root. Nodes are pairs when they have the same id and kind in the same list.

1. Own fields: compare the two nodes with empty child lists. When they differ, move the old one to the new `x` and `y` and compare again. Equal now means "only moved". Else the node goes to `nodes`. Comparing the data classes themselves means that a new field cannot be forgotten.
2. Child lists: skip the common start and the common end by id. In the middle, keep the longest run of ids that is in the same order on both sides. What is left on the old side is removed, and on the new side inserted.
3. Runs of kept children that only moved become `places`.
4. Go on with each kept pair.

The walk costs one visit per node, and the middle of a list costs k log k for k children in it.

### Consumer

1. Decode in the decoding context. A message that breaks a rule that needs no base is unreadable, as today.
2. Wait until the frame before is done, as today (rule 13).
3. On the main thread, look at the shown document. It must be shown with revision `base`. A document held aside does not matter: it was not shown, and the new one takes its place. If it does not fit, queue `PatchNotApplied` and take the next frame. Nothing else changes: no answer count, no state, no waiting frame.
4. In the decoding context, apply the patch to the indexes of the shown document, and make the confirmed form when the patch is pending. `PatchDoesNotFitException` goes to step 3's answer.
5. On the main thread, check that the same document is still shown, as `decode` does today with `held`. If it is not, answer `PatchNotApplied`.
6. Hold it aside or show it, as today.

Two details that a worker can get wrong:

- `SessionDocuments` adds the changes of a pending document to the ones before it. A patch counts its changes from the shown document. So the changes of the document held aside must be dropped, not added. Else a component that only the declined document had left out would lose its state.
- The place in the code where the confirm happens moves with #346. The base check reads what `ConsumerSession.shownDocument` gives, which `perf/346/measure-on-arrival` adds.

### What the user sees when a patch does not fit

The last correct screen, for one round trip and one whole decode longer. When a problem is on screen, the problem stays that much longer, and its retry button goes on working. No wrong picture is drawn, because nothing is shown from a patch that did not fit.

## 4. When the producer sends the whole screen

| Rule | Reason |
|---|---|
| No base: the first frame after `OpenScreen`, or after `PatchNotApplied` | There is nothing to start from |
| The font version differs from the base's | Every text can differ, and the patch then needs no `fontVersion` field |
| The patch would write more than half of the document's nodes | See below |
| The patch and the last whole screen together are over the size rule (part 8) | Both sides must bound the document without encoding it whole |
| The patch frame is nested deeper than 128 levels | The codec would refuse it. An inserted subtree near the root is up to 2 levels deeper in a patch. |
| The check in step 4 fails | It would be a fault in the library. The user must not see it. |

The half: on the desktop, a patch that writes half of all nodes took about 2.7 ms to decode and apply, against 6.2 ms for the whole screen in the same run. A patch that writes every node took 8.1 ms against 5.0 ms. So the two meet somewhere between, and one half is on the safe side. It is a named constant of the producer, not on the wire. The count is known while the changes are found, so a hopeless patch stops early and nothing is encoded twice.

There is no rule for a resize. A resize that changes the width of most nodes goes over the half by itself. A resize that only moves nodes gives a small patch, which is right. A new density changes nearly every number and goes over the half too. The branch `feat/340/viewport-route` needs no change for this.

What finding the changes costs, on the desktop, in ms:

| Step | 1,000 rows, one text | 1,000 rows, row on top | 10,000 rows, one text | 10,000 rows, row on top |
|---|---|---|---|---|
| Find the changes | 0.11 to 0.28 | 0.18 to 0.33 | 1.6 | 2.3 |
| Apply and compare (the check) | 0.19 to 0.31 | 0.48 to 0.74 | 3.3 | 9.1 |
| Encode the patch | 0.002 | 0.08 to 0.13 | 0.001 | 1.3 |
| For comparison, encode the whole screen | 1.2 to 2.2 | 1.1 to 2.0 | 18.8 | 18.7 |

So the producer does less work than today in each of these cases.

A list of 10,000 rows of 23 dp cannot be sent at all: its last rows are beyond the 100,000 dp limit of a position. The 10,000-row figures use rows of 9 dp.

## 5. What the device holds

The base is known for certain only after `shown = true`, and only as "the device showed it". It can lose it later. So the producer never relies on it alone: the device checks.

| Case | What the device holds | What the producer does next |
|---|---|---|
| `shown = true`, not pending | That revision as it was sent. After the round limit it can still have `measured = false`. | Patch from it, as sent |
| `shown = true`, pending | That revision in its confirmed form | Patch from the confirmed form |
| `shown = true` that the producer cannot match | The confirmed form. `FrameNumbering.lastFrame` holds another form. | Patch from the confirmed form. `HeldDocument` keeps its own base from the acknowledgement and never reads `lastFrame`. |
| The same, with a device change in between | The confirmed form | The same. The scene ignores that acknowledgement, the session does not. |
| `shown = false`, a size differs | The last shown revision on screen, and the declined one aside | Patch from the last shown revision |
| `shown = false`, a problem replaced it | Nothing | Patch from the last shown revision. The device answers `PatchNotApplied`, and the whole screen follows. |
| Shown and acknowledged, then a problem (a binding fails later) | Nothing. No message says so. | The same as the row above |
| No answer yet | Not known | Nothing. The window is full. |
| Retry (`OpenScreen` again) | Nothing | Whole screen. A patch of the old opening that is still on its way finds no base. Its `PatchNotApplied` names a revision the producer no longer waits for, and is ignored. |
| Reconnect | Nothing | A new session has no base |
| `ScreenUnavailable`, a problem in the catalog | Nothing, and the producer closed the screen | Whole screen after the next `OpenScreen` |
| The device cannot decode a message | Nothing, the conversation is over (rule 10) | Nothing |
| The producer refuses a message of the device | As before that message. A lost `ScreenApplied` keeps the window full, as today. | Nothing, as today |

### The rules that clash

Two rules make one kind of patch impossible: one that starts from a revision answered with `shown = false`. Rule 3f says that a document that did not match is answered with `shown = false`, and the device then holds it. Rule 13 says that a document replaced by a problem is answered with `shown = false` too, and the device then holds nothing. The producer cannot tell them apart, so it never starts there. This design does not bend either rule. It starts from the revision before, which the device still shows in the first case, and the device's own check finds the second.

One sentence of the contract needs an exception: "`revision` rises with each `Screen` of a session". The whole `Screen` that follows `PatchNotApplied` repeats the revision of the patch. The device never held that revision, and the reports of components that name it stay right.

### Node ids

Ids are Compose's semantics ids. Read in `LayoutNode.kt` and `SemanticsModifier.kt`, and run in a probe on the real producer (appendix D):

- An id stays when the node only changes, moves in its list, or moves to another parent inside `movableContentOf`.
- An id changes when Compose makes the node again: it left the screen and came back, or `ReusableContent` got a new key.
- Without `key(...)`, ids belong to positions. After one row was added on top, each old id showed the text of the row before it, and the new id was at the end.
- Ids come from one counter of the whole process, 32 bits wide, that only goes up. An id can come back only after 4,294,967,296 more nodes. That has no effect on the picture, because an id is only ever looked up in the base that the patch names. A returned id could give a new row the scroll position or state of an old one, and that is so today.

## 6. The consumer without a walk

`AppliedDocument` gets the `IndexedDocument` in place of `nodesById`. After a patch:

| Part | After a patch |
|---|---|
| Changed nodes | New objects for the changed nodes and for each parent up to the root. Every other object stays the same one. An inserted node that equals the held node with its id becomes the held object. |
| `nodesById`, `parentsById` | A copy of the map with the changes put in. The copy visits every entry but no node. |
| `componentsById`, `scrollIndexes`, `askedIds` | Changed entries only |
| `slotParents` | New entries for inserted components, from their parents |
| `drawOrder` | Kept when `changesOrder` is false. Else numbered again in one light walk that only counts components. |
| `measurable` | Changed nodes only, as today |
| Confirmed form | The same apply once more, with a `nodes` entry with `measured = true` for each asked component |
| `DocumentChanges` | From `changedNodes` and `leftIds` |

"Without walking" needs two honest limits. The child list that holds a change is copied, 2,000 references in the example. And the maps are copied. On the desktop the copy of one map of 2,000 entries took 0.02 to 0.03 ms, and the light walk 0.05 ms. A map that shares its entries (`PersistentMap`) would avoid the copy. It would need the immutable collections in `core` and slows down each whole screen, so I do not propose it.

The document rules after a patch:

| Rule | How it is checked |
|---|---|
| Sizes, positions, text sizes, counts of variants, minimum and maximum | By the constructors of the nodes, for each new object |
| Largest size of a switcher | The switcher is on the way up from a changed child, so its constructor runs again |
| Unique ids | An inserted id is new, or the patch removed it, and no id is inserted twice |
| A `Local` click has its switcher and variant | Checked for changed and inserted nodes. When a switcher or a variant left, all clicks are checked in one walk. |
| The nesting limit | The depth of the parent, counted up to the root, plus the depth of what goes in. It counts the levels that the whole `Screen` would have. |
| The root is a box | A patch cannot replace the root |
| Compose can measure it | As today, for changed nodes |

A patch does not fit when: the base is not shown, a node or a list is not there, a node in `nodes` has another kind than in the base, a position is past the end, a changed node is also removed, or the result breaks one of the rules above.

## 7. The gain

### What is known

| Figure | Value | Where from |
|---|---|---|
| Decode of the whole screen on the phone, median | 225.7 ms | Measured at `683103dd` |
| Reconcile on the phone, median | 20.6 ms | Measured at `683103dd`, before T149 |
| Confirmed form on the decoding thread, median and 95th percentile | 11.0 and 17.9 ms | Measured for T149, `rows-1000`. The figure in the brief does not hold it. |
| An update that a garbage collection overlaps | About 42 ms more at the median (293.1 against 251.4) | Measured at `683103dd`, with a time split that the document itself calls unverified |

So on the `main` of today I expect about 257 ms for a pending update of `rows-1000`. That sum is worked out, not measured.

### On the desktop

Five runs, the lowest and highest median, in ms:

| 1,000 rows | Decode whole | Reconcile | Decode patch | Apply patch, new indexes | Apply patch, then today's reconciler |
|---|---|---|---|---|---|
| One text | 3.8 to 5.7 | 0.35 to 0.66 | 0.002 to 0.003 | 0.09 to 0.15 | 0.37 to 0.54 |
| Row on top | 3.7 to 6.2 | 0.41 to 0.56 | 0.23 to 0.30 | 0.47 to 0.96 | 1.1 to 1.4 |
| One pending ticker, with its confirmed form | 3.7 to 6.3 | 0.62 to 1.05 | 0.002 to 0.003 | 0.14 to 0.26 | 0.74 to 1.05 |

The prototype did not number the components again in "Row on top". That is the light walk, 0.05 ms more.

### What may be left on the phone

Worked out: the desktop ratio of each step within one run, times the phone's figure for the whole screen. It shows a size, not a result.

| Step | Today | One text | One pending ticker | Row on top |
|---|---|---|---|---|
| Decode | 226 | under 1 | under 1 | 8 to 17 |
| Apply and index | 21 | 4 to 7 | 4 to 13, confirmed form included | 20 to 44 |
| Number the components again | in the step above | none | none | about 2 |
| Confirmed form | 11 when pending | none | in the step above | a second apply, not measured |
| Sum | 247, or 257 when pending | 4 to 8 | 4 to 14 | 33 to 63 |

With a patch but today's reconciler, a pending ticker would take 31 to 49 ms at the median. That leaves no room for the slow updates, so the reconciling step alone can break the limit. It needs the indexes of part 6. That is why slice 2 is not optional.

Nobody knows yet: any of these figures on the phone, how the phone's garbage collection changes when 355 KB are not decoded each second, and whether a row on top fits in 50 ms. If it does not, look first at the numbers in `places`: 2,000 numbers in one list. Two ways out are named under "Rejected ideas" (one shift for a run) and in owner decision 1.

The main thread's work does not change. The same objects change as today, so SC-017 gains nothing from a patch.

## 8. Limits and hostile sides

### Limits

| Limit | Value | Checked |
|---|---|---|
| Size of a patch frame | `documentBytes` of the producer, 8 MiB by default | Producer, before sending |
| Size of the document that patches build | The bytes of the last whole `Screen` plus the bytes of every patch after it are at most 8 MiB, or twice that `Screen` if that is more. On the producer also at most `documentBytes`. | Both. The producer sends the whole screen instead. The device answers `PatchNotApplied`. |
| Nesting | 128 levels for the patch frame, and for the document after it as a whole `Screen` | Both |
| Components and slots | 10,000 each, as today | Producer, on the whole read |
| `lists` | One entry per child list, with a splice or a run in it | Decoder |
| `nodes` | One entry per node, child lists empty | Decoder |
| `splices` | Rising, not overlapping, `at` and `remove` not negative, something removed or inserted | Decoder |
| `places` | `from` not negative, `x` or `y` given, not empty, the same length when both are | Decoder |

The size rule works because whatever a patch adds to a document is in the bytes of that patch. So the sum is never below the size of the whole screen, and nobody has to encode it to know. The rule has a side effect that is fine: after many patches one whole screen goes out. With 230 bytes per patch that is after about 35,000 of them, with 15.7 KB after about 500. The formula is in `core`, so both sides use one.

### A hostile producer

| Attempt | What happens |
|---|---|
| Many entries for one list, to copy it many times | Refused by the decoder. Each list is copied once at most, so the work is bounded by the document plus the frame. |
| A changed node very deep, many times | Each parent is built again once |
| Repeated ids, a loop, a node under itself | Inserted parts are trees by their form. A repeated id does not fit. |
| Growing the document with small patches | The size rule |
| A patch that never fits | The device answers once per patch and shows the last correct screen. A whole `Screen` costs it more. |
| A wrong `base` on purpose | Does not fit. If it fits, the picture is the one that producer wants, as with any `Screen`. |

A frame limit on the device does not exist yet (rule 8, T088). A patch makes that neither better nor worse.

### A hostile consumer

| Attempt | What happens |
|---|---|
| `PatchNotApplied` in a loop | It counts once, for the one unacknowledged patch. The check takes constant time, as for `ScreenApplied`. |
| `PatchNotApplied` for each patch | The producer finds the changes, sends a small patch and then the whole screen. That is about 1.5 times the encoding of today, and only when the screen changes. |
| `shown = true` for something it did not show | It harms its own picture only. `PatchNotApplied` is there for it. |

Nothing of another session is reachable: base and patch belong to one conversation.

## 9. Pending documents

A patch can carry a pending document. That is the common case: `rows-1000` changes an app component each second, and each of its updates is pending and confirmed. The device makes the confirmed form with it, off the main thread, as T149 asks.

A patch can start from a document that was pending and is confirmed. It then starts from the confirmed form. It never starts from a pending document that was not shown.

After a declined pending patch, the next patch starts again from the last shown revision. It holds both changes: the new value and the new size. So an update that changes a size stays small in both messages. If the producer had to send the whole screen there, each such update would cost 246 ms again.

`perf/346/show-when-queued` and `perf/346/measure-on-arrival` change when the device decides and shows. The base follows the acknowledgement, which keeps its meaning and its order. So nothing on the wire differs. In the code, two things matter: `holdAside` publishes the document as its last step, and `shownDocument` gives the base.

## 10. Old and new versions

No version of the library is released, there are no tags, and contract version 1 can still change in place ([ADR 0019](docs/adr/0019-contract-version-1-carries-the-document.md), ADR 0039). So:

- If the patch lands before the first release, it is part of contract version 1. Nothing is negotiated. A development build of the consumer from before it ends the conversation at the first patch with "answer unreadable", as after ADR 0019 and ADR 0039.
- If the first release is out by then, the patch is contract version 2. The handshake already does the rest: the app sends its version, and the producer picks the codec by it. The producer sends patches only to sessions of version 2 or later. An app of version 1 gets whole screens for as long as version 1 is served. An app of version 2 at a server that knows only version 1 is refused as "too new", which the rule "release the producer first" already covers.

In both cases a producer may always send a whole `Screen`. A field such as `understandsPatches` in the introduction is not possible after a release: the JSON codec refuses a field it does not know, so an older producer would refuse the app.

The patch does not depend on the codec (#349), with one condition: a codec must give back every number exactly. The producer's base and the device's base are equal only then. A codec that shortens numbers would need another design here.

## 11. Constraints

| Constraint | Number or check | Trade-off |
|---|---|---|
| Decoding and preparing on the phone | At most 50 ms for one changed row of 1,000 (SC-020) | More code on both sides and a second way to build a document |
| Producer time per update | Finding, checking and encoding a patch take less than encoding the whole screen, on the desktop at 1,000 and 10,000 rows | The check costs 0.2 to 0.7 ms per update at 1,000 rows and buys that a fault in finding changes is never shown |
| Reliability | A patch that does not fit costs one round trip and one whole screen, and never the session or the state of the screen | One new message |
| Producer memory | One more document per screen, only while a frame waits for its answer. Afterwards the base and the last frame share their nodes. | Not measured |
| Device memory | One more map per held document (`parentsById`) | Not measured. Slice 2 reports it. |
| Security | Part 8. The rules of `.ai/rules/security.md` that apply are 3, 5 and 7. | None |
| Largest input | 10,000 rows, 8 MiB | The copy of the maps grows with the screen: 1.1 ms against 0.09 ms on the desktop |

A patch lowers the server's encoding time, which is 1.6 to 4.7 ms of the 115 to 175 ms of CPU that #345 names per update. It does nothing for the rest of that time or for the 73 MB per session, and adds one document while a frame waits.

Constitution: principles II, III, VII, VIII and IX apply. One definition in `core`, checked before it is shown, no pixels, nothing released changes, and the size rule names its bound. No deviation is needed.

## 12. Invariants

| Number | Invariant | Held by |
|---|---|---|
| 1 | A patch put on its base gives the same document as the whole screen | Slice 1 test 1, slice 4 test 1, and the producer's check on each send |
| 2 | A patch starts only from a revision answered with `shown = true`, in the form the device holds | Slice 5 tests 1 to 4 |
| 3 | The device puts a patch only on the shown document with that revision | Slice 3 tests 1 to 3 |
| 4 | A patch that does not fit changes nothing on the device, and one whole `Screen` follows | Slice 3 test 4, slice 5 test 5 |
| 5 | A document after a patch keeps every rule of rule 3a and the nesting limit | Slice 1 tests 3 to 7 |
| 6 | A node that did not change stays the same object | Slice 1 test 2 |
| 7 | The device's indexes after a patch equal those the reconciler builds from the whole document | Slice 2 test 1 |
| 8 | The confirmed form after a patch equals that of `core` for the whole document | Slice 2 test 2 |
| 9 | After each answer both sides hold equal documents | Slice 5 test 9 |
| 10 | An app that does not know patches is never sent one | Slice 5 test 8, only when the patch is contract version 2 |

## 13. Risks

| Risk | Proven or not | What settles it |
|---|---|---|
| Finding and applying changes gives another document | Proven for the prototype: 16,793 random patches through JSON, and 19,652 steps of patches on patches, all equal | The same tests on the real code |
| A wrong base goes unnoticed | Proven that structure alone is no guard (2,214 wrong of 3,877). The revision check is by reading. | Slices 3 and 5 |
| One changed row takes over 50 ms on the phone | Not proven. Worked out: 4 to 14 ms. | Slice 1, on the Moto G6 |
| A row on top takes over 50 ms | Not proven, and open. Worked out: 33 to 63 ms. | Slice 1, on the Moto G6 |
| Server code without `key(...)` | Proven by the probe. The result is a whole screen, so as slow as today. | A line in `docs/limitations.md` |
| Rows in a plain `Column` or `Row` have no box of their own, so each row is several nodes in the scroll | Read in `ScreenReader`. It doubles the numbers in `places` in the example. | Nothing. A row with a background is one node. |
| A new field of a node is forgotten when changes are found | Cannot happen when the data classes are compared as in part 3 | Slice 4 test 2 |
| The pipeline waits for the frame before while a patch does not fit | By reading: the window stays full, and the whole screen opens it | Slice 5 test 5 |
| `shown = true` is sent and a problem follows at once | By reading | Slice 5 test 6 |

## 14. Rejected ideas

- Compressing the whole document. The phone still decodes 355 KB of JSON after it. The 226 ms are decoding, not transport.
- A binary codec instead of a patch. It may make decoding cheaper, but all 2,002 nodes are still built, reconciled and confirmed for one changed text. It is a question of its own (#349), and it must be answered first if it comes first: see part 16.
- Sending the changed rows as whole subtrees only. A changed component would bring all of its slot content, and the scroll around a list would bring the whole list each time its height changes.
- A hash of the document on every message. It needs a walk of the whole document on both sides for each update, or bookkeeping per node and a fixed definition of a hash on every platform. The revision, the one shared function and the producer's check hold the same thing.
- Starting from the declined revision. See "The rules that clash".
- Using `ScreenApplied(shown = false)` for a patch that does not fit. See part 2.
- Opening the screen again when a patch does not fit. The screen's state on the server would be lost.
- Ending the conversation when a patch does not fit. The user would see an error for something the library can repair in one round trip.
- A list of all child ids for each changed list. It covers adding, removing and moving in one form. A row on top would send 2,000 ids and 2,000 numbers in place of 2,000 numbers.
- One shift for a run of rows, such as "all 23 dp down". It makes one number of 2,000. But the numbers are pixels divided by the density. At a density of 3 the sum of two such numbers is not always the number the producer has, so the two sides would drift apart. It could come back with a rule for that, when the phone shows that `places` is too slow.
- A window of several frames, so that patches follow each other without waiting. Rule 3f is defined only at 1.
- Building patches on the scene thread, where `FrameNumbering` already compares documents. That thread serves every screen of the process ([ADR 0021](docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)).

## 15. Slices

Each slice is one pull request of at most 1,200 changed lines, tests included. My guess for the largest, slice 5, is 900 to 1,100. The consumer comes before the producer, so `main` never has a server that sends what the app does not know. Paths: `<core>`, `<consumer>` and `<producer>` as in `tasks.md`.

| Slice | Holds | Needs |
|---|---|---|
| 1 | A patch in `core`, and the phone's answer to the riskiest claim | The table of part 16 |
| 2 | The device's indexes after a patch | 1, and its phone result |
| 3 | The two messages, and the consumer side of the session | 2, both `perf/346` branches merged |
| 4 | Finding the changes | 1 |
| 5 | The producer side of the session. Patches are sent from here on. | 3, 4 |
| 6 | The acceptance on the phone, no code | 5 |

### Slice 1: a patch and how it is applied

Files: new `<core>/document/DocumentPatch.kt`, `IndexedDocument.kt`, `PatchedDocument.kt`, `PatchDoesNotFitException.kt`, `internal/PatchChecks.kt`, `internal/PatchApplication.kt`, `internal/NodeNesting.kt`. Changed: `<core>/document/ScreenDocument.kt` (a document whose rules `core` already checked). Tests: `DocumentPatchTest`, `IndexedDocumentTest`, `PatchLimitsTest` in `core/src/commonTest`. The random documents of `DocumentGenerator` in `consumer` move to a place both tests can use, or get a small copy.

| Test | Break that must turn it red |
|---|---|
| 1. `given a random document and a patch, when applied, then it equals the whole document` | Skip `places` |
| 2. `given a patch of one text, when applied, then every other node is the same object` | Copy each child while its list is copied |
| 3. `given an inserted id the base has, when applied, then the patch does not fit` | Drop the check for repeated ids |
| 4. `given a removed switcher a click names, when applied, then the patch does not fit` | Check clicks of changed nodes only |
| 5. `given an insert one level under the limit, when it adds two, then the patch does not fit` | Count from the inserted node and not from the root |
| 6. `given a document at the nesting limit, when built by a patch, then the codec can read it whole` | Count a slot as 2 levels in place of 4 |
| 7. `given a child outside its switcher's largest size, when applied, then the patch does not fit` | Do not build the parents again |
| 8. `given a node of another kind, when it is in nodes, then the patch does not fit` | Drop the comparison of kinds |
| 9. `given a splice past the end, when applied, then the patch does not fit` | Compute `at + remove` in an `Int` that can overflow. The test uses the largest `Int`. |
| 10. `given two entries for one child list, when built, then it is refused` | Drop that check |

The phone run is part of this slice's gate, with throwaway code only: decode and apply hand-made patches of the two cases on `rows-1000` data on the Moto G6, release build, 200 rounds after a warmup, next to the whole decode in the same run. Go on when one changed text is at most 30 ms at the 95th percentile. That leaves 20 ms for the indexes. Report the row on top next to it, for owner decision 1. If one changed text is over 50 ms, stop: the design is wrong.

### Slice 2: the device's indexes

Files: `<consumer>/internal/document/AppliedDocument.kt` (holds the `IndexedDocument`), new `PatchedDocumentAssembly.kt`, new `DrawOrder.kt`, `ReconcileResultAssembly.kt`, `DocumentReconciler.kt` (builds the index for a whole screen). No change in behaviour, nothing on the wire. Tests: `PatchedDocumentAssemblyTest`.

| Test | Break |
|---|---|
| 1. `given a random document and a patch, when assembled, then its indexes equal the reconciler's` | Keep the old `drawOrder` when a component was added |
| 2. `given a pending patch, when assembled, then its confirmed form equals the whole document's` | Leave one asked component out |
| 3. `given a patch of one text, when assembled, then an unchanged scroll keeps its index object` | Build all scroll indexes again |
| 4. `given a patch with a size Compose cannot hold, when assembled, then it is not measurable` | Check the base only |
| 5. `given a component that left, when assembled, then only it is in the left ids` | Take the removed ids before moved nodes are put back |

The existing reconciler tests stay as they are.

### Slice 3: the messages and the consumer's session

Files: `<core>/message/ProducerMessage.kt`, `ConsumerMessage.kt`, `internal/ProducerWireMessage.kt`; `<consumer>/internal/session/ConsumerSession.kt`, `SessionDocuments.kt`, `ReportQueue.kt` (one waiting `PatchNotApplied`, outside the limit of 20 per second, like the acknowledgement). `<producer>/internal/session/Conversation.kt` gets one branch that ignores `PatchNotApplied`. Tests: `ScreenPatchMessageTest` in `core`, `ConsumerSessionPatchTest` in `consumer`.

| Test | Break |
|---|---|
| 1. `given a shown revision, when a patch names it, then the patched screen is shown` | Look up the base in `held` in place of the shown document, with a declined document aside |
| 2. `given a problem on screen, when a patch arrives, then PatchNotApplied is sent and the problem stays` | Treat a missing base as unreadable |
| 3. `given another shown revision, when a patch arrives, then PatchNotApplied is sent` | Drop the comparison of revisions |
| 4. `given a patch that does not fit, when the whole screen follows with its revision, then it is shown and acknowledged once` | Wait for the refused revision |
| 5. `given a declined pending screen, when a patch from the shown one arrives, then a component only the declined one left out keeps its state` | Add up the changes |
| 6. `given a problem while a patch is applied, when it is ready, then it is not shown` | Drop step 5 of the data flow |
| 7. `given a pending patch, when its component measures its box, then it is shown and acknowledged` | Leave out the confirmed form |
| 8. `given a retry, when a patch of the old opening arrives, then the loading state stays` | Count the patch as an answer |
| 9. `given a patch with a child in nodes, when decoded, then it is unreadable` | Drop that check |

The text for the contract lands here, except the sentences about when the producer sends one.

### Slice 4: finding the changes

Files: new `<producer>/internal/session/DocumentDiff.kt` and `ChildListDiff.kt`. Pure functions, not called yet. Tests: `DocumentDiffTest`.

| Test | Break |
|---|---|
| 1. `given two random documents, when compared and applied, then the second one results` | Drop the common end of a list |
| 2. `given a change in each field of each kind of node, when compared, then the patch holds it` | Compare without `semantics` |
| 3. `given 1,000 rows and one more on top, when compared, then only that row and the scroll are written` | Pair children by position |
| 4. `given the first row at the end, when compared, then one row is written` | Pair greedily from the start |
| 5. `given a list where rows 3 and 900 are new, when compared, then two rows are written` | Send the whole middle |
| 6. `given a row that only moved, when compared, then it is in places and not in nodes` | Write each moved node |
| 7. `given more changed nodes than allowed, when compared, then there is no patch` | Drop the limit |
| 8. `given real rows with a key, when one is added on top, then the patch is small` | Remove `key(...)` in the test's screen. This one uses a real scene. |

### Slice 5: the producer sends patches

Files: new `<producer>/internal/session/HeldDocument.kt` and `ScreenEncoding.kt` (patch or whole screen, the check, the size rule); `Conversation.kt`, `Measurements.kt`. Tests: `HeldDocumentTest`, `ProducerSessionPatchTest`, and `ScreenPatchContractTest` in `contract-tests`. With it: the rest of the contract text, `docs/limitations.md`, the ADR, `SKILL.md`.

| Test | Break |
|---|---|
| 1. `given a shown screen, when one text changes, then a patch from it is sent` | Always send whole |
| 2. `given a confirmed pending screen, when it changes, then the patch fits the confirmed form` | Take the document as it was sent. With real apps the device would then answer `PatchNotApplied` or show `measured = false`. |
| 3. `given a shown screen the producer cannot match, when it changes, then the patch fits what the device shows` | Take the base from `FrameNumbering` |
| 4. `given a declined screen, when the next one is sent, then the patch starts from the last shown one` | Start from the declined one |
| 5. `given PatchNotApplied, when received, then the same revision is sent whole, and once` | Send it each time it is asked for |
| 6. `given a problem after a screen was acknowledged, when the server changes, then the next screen is shown` | Ignore `PatchNotApplied`. The screen then stops for ever. |
| 7. `given a second OpenScreen, when its first frame is sent, then it is whole` | Keep the base |
| 8. `given an app of a contract version without patches, when its screen changes, then it is sent whole` | Ignore the version. Only for contract version 2. |
| 9. `given random changes and reports, when each is answered, then both sides hold equal documents` | Skip `deviceShowed`'s confirmed form in `HeldDocument` |
| 10. `given a resize that changes every row, when sent, then it is whole` | Raise the limit to all nodes |
| 11. `given patches that add rows, when their bytes pass the size rule, then a whole screen is sent` | Do not add up the bytes |
| 12. `given a document over the limit reached by patches, when sent, then the screen is unavailable` | Never send whole again |

Tests 2, 3, 5, 6, 9 and 10 belong in `contract-tests`, with both libraries. The existing tests that expect a `Screen` for each update (`UpdateWindowContractTest`, `ConfirmedShowContractTest`, `DeclinedUpdateContractTest`, and the session tests that decode frames) must accept a patch where one is right. A helper that turns the frames of a session back into whole documents keeps their assertions.

### Slice 6: the phone

The SC-020 run again, with its fixture moved to the new base, on `rows-1000`, `single-row-1000` and a new case that adds a row on top each second. Report: frame bytes, decode, apply and confirmed form, their sum at the median, the 95th percentile and the maximum, garbage collection time, the count of patches, whole screens and `PatchNotApplied`, and peak heap. SC-017 and SC-019 once more, to show that they did not get worse. There must be no `PatchNotApplied` in a run without a problem.

## 16. Before the first slice starts

| Point | What must be true | Where a person checks it | State I found on 2026-12-22 |
|---|---|---|---|
| SC-017, time | Main thread per update on `single-row-1000`, release build, Moto G6: median at most 8 ms, 95th percentile at most 16 ms | `measurements.md`, the newest SC-017 section | Not met. The newest median is 27.4 ms (T150). |
| SC-017, frames | No frame over 33 ms in that run | The same | Not met in the last run that counted them. Not counted since T150. |
| SC-017, growth | A smaller screen with the same change was run, and the time does not grow with the screen | The same | Not run |
| SC-019, one document | An unchanged size needs one document | `measurements.md`, SC-019 | Met for ticks of the same size |
| SC-019, time | Drawn in under 100 ms at the median on `home-1000` over real Wi-Fi | The same | Not met. 140.6 to 160.1 ms. |
| SC-020 is newer | It ran again on the revision that met SC-017 and SC-019, after T149 and both `perf/346` branches, with the confirmed form counted | `measurements.md`, a new SC-020 section | Not done. The one run is from before T149. |
| SC-020 still fails | Decode, reconcile and confirmed form are over 50 ms for a 1,000-row screen, off the main thread | The same | Failed on the old revision: median 246.5 ms, 117 of 117 over |
| The codec | #349 is decided. If another codec became the default, the SC-020 run used it. | Issue #349 | Open |
| The task | T145 names the result, and the owner says yes to T143 and T144 | `tasks.md` | Open |
| The contract version | It is known whether a release comes first | Part 10 | No release exists |

If one row is not true, slice 1 does not start. When the last three rows change what a frame costs, read part 7 again before slice 1.

## 17. Validation checklist

1. `core` holds the only code that applies a patch, and both sides call it. `producer` holds the only code that finds changes.
2. No type outside `core` can make a `ScreenDocument` without its checks.
3. A field of a node cannot be left out when changes are found: the data classes are compared.
4. The base on the producer comes only from `ScreenApplied(shown = true)`, in the confirmed form when it was pending. Nothing reads `FrameNumbering.lastFrame` for it.
5. The base goes away with `OpenScreen`, a closed screen and `PatchNotApplied`.
6. The producer applies and compares each patch before it sends it.
7. The scene thread does no patch work. `LiveScreen`, `ReportApplier` and `FrameNumbering` did not change.
8. The consumer compares `base` with the revision of the shown state, before and after the work off the main thread.
9. A patch that does not fit changes no state, no answer count and no waiting frame.
10. `PatchNotApplied` is taken once per patch, only for the unacknowledged one, and the whole screen repeats its revision.
11. The changes of a declined document are dropped when a patch from the shown one arrives.
12. After a patch no code visits each node, except the two walks named in part 6: numbering the components again, and all clicks when a variant left.
13. The confirmed form is made off the main thread.
14. The size rule is one function in `core`, used by both sides.
15. Rule 3's refusals still happen for a document that only patches made too large or too deep.
16. Each test of part 15 has its red run and its break in the pull request.
17. The phone results of slices 1 and 6 are in `measurements.md`.
18. The texts of part 18 landed, with the ADR number filled in.

## 18. Text to land

`spec.md` needs no change for this: SC-020 already says "the producer sends only what changed". Owner decision 1 may change its wording. The links below are written for the files they go into.

### `contracts/messages.md`, table "Producer to consumer", after `Screen`

> | `ScreenPatch` | `revision`, `base`, `pending`, `nodes`, `lists` | in place of a `Screen`, when the producer knows what the consumer shows and only part of it changed (rules 15 and 16) |

### Same file, table "Consumer to producer", after `ScreenApplied`

> | `PatchNotApplied` | `revision` | for a `ScreenPatch` that the consumer cannot put on what it shows (rule 17). It does not count against the 20 messages per second of `ComponentMeasured` and `ViewportChanged`. |

### Same file, table "Producer to consumer", row `Screen`

After "`revision` rises with each `Screen` of a session and may skip numbers." add:

> A `Screen` that follows `PatchNotApplied` has the revision of that patch (rule 17).

### Same file, a new section after "Screen content"

> ## Sending only what changed
>
> A `ScreenPatch` changes the document of the revision `base`, in the form the consumer holds it: as it was sent, or in its confirmed form when it was pending (rule 3f).
>
> `nodes` holds each node of the base whose own fields changed, written like any node, with every child list empty. An empty child list there means "as in the base". A slot in it has its `width`, `height` and `space`. A slot or variant that the base has and the node does not is gone, and a new one starts empty.
>
> `lists` holds each child list that changed, once. `parent` names the node, with `slot` for a component and `variant` for a switcher. `splices` are in rising order and do not overlap: at the position `at` of the list in the base, `remove` nodes go and the subtrees of `insert` come in. `places` then moves children: from position `from` of the new list on, each child gets the next number of `x`, of `y`, or of both. An absent axis does not change.
>
> A node that moves in its list or to another parent is removed and inserted whole, with its id. A node that changes its kind is too. The root stays.
>
> One text changed:
>
> ```json
> {"type":"ScreenPatch","revision":42,"base":41,"pending":false,"nodes":[{"type":"Text","id":1014,"x":16.0,"y":154.0,"width":83.333336,"height":19.0,"text":"Row 7 alpha 0042","style":{"size":16.0,"weight":400,"color":"#FF000000"}}]}
> ```
>
> A row removed, and the two rows after it moved up:
>
> ```json
> {"type":"ScreenPatch","revision":43,"base":42,"pending":false,"nodes":[{"type":"Scroll","id":5,"x":0.0,"y":0.0,"width":360.0,"height":640.0,"orientation":"Vertical","contentWidth":360.0,"contentHeight":78.0}],"lists":[{"parent":5,"splices":[{"at":1,"remove":1}],"places":[{"from":1,"y":[39.0,62.0]}]}]}
> ```

### Same file, "Rules", after rule 14

> In rules 3 to 3f, 10, 13 and 14, what is said of a `Screen` also holds for a `ScreenPatch` and the document it gives, except where rules 15 to 18 say otherwise.
>
> 15. The producer sends a `ScreenPatch` only from the last revision of the open screen that the consumer answered with `ScreenApplied(shown = true)`, also when it could not match that answer (rule 3f). It never starts from a revision answered with `shown = false`: that answer means either that the consumer holds the document aside or that a problem replaced it, and the producer cannot tell which. The first frame after each `OpenScreen` is a `Screen`, and so is one whose `fontVersion` differs from the base's.
> 16. The producer may send a whole `Screen` at any time. It does when a patch would write more than half of the document's nodes. It puts each patch on its own copy of the base and compares the result with the new document before it sends it. The bytes of the last `Screen` and of every `ScreenPatch` after it are together at most 8 MiB, or twice that `Screen` when that is more, and at most the producer's document limit. The document after a patch keeps the limits of rule 3 and, written as a `Screen`, the 128 levels.
> 17. The consumer puts a patch only on the document it shows, when that has the revision `base`. When it shows another revision, a problem or nothing, when the patch names a node, a list or a position that is not there, or when the result would break rule 3a, the 128 levels or the sum of rule 16, it changes nothing and sends `PatchNotApplied(revision)`: `{"type":"PatchNotApplied","revision":42}`. That is not an acknowledgement. The producer then sends the document of that revision once as a `Screen` with the same revision, which the consumer handles by rule 13. `PatchNotApplied` is untrusted: one that names anything but the unacknowledged `ScreenPatch`, or comes a second time, is ignored with no report.
> 18. A `ScreenPatch` is unreadable (rule 10) when it breaks a rule that needs no base: a node twice in `nodes` or one with children, a child list twice in `lists` or one with nothing to do, splices that overlap or are not in order, a negative position or count, a run of `places` with no axis or with two of different lengths, or a value that rule 3a refuses.

When the patch lands after the first release, rule 15 also gets:

> The producer sends a `ScreenPatch` only to a session of contract version 2 or later.

### Same file, section "Release performance evidence"

Replace "the conditions in [SC-020] still govern when the producer sends only what changed" with a link to the run that opened T143.

### `data-model.md`

After "SlotContent (`core`, on the wire)":

> ### DocumentPatch (`core`, on the wire)
>
> What a `ScreenPatch` changes in a document: `nodes`, the nodes whose own fields changed, with empty child lists, and `lists`, one `ChildListPatch` per changed child list (`parent`, `slot` or `variant`, `splices`, `places`). The meaning of each field and the limits are in [contracts/messages.md](contracts/messages.md#sending-only-what-changed). `IndexedDocument` applies one and refuses one that does not fit with `PatchDoesNotFitException`.

In "Session (`producer`)", two rows and one phrase:

> | Open | the scene has a new document, and the app showed an earlier one of this screen | Open | a `ScreenPatch` from the last shown one is sent, or a `Screen` when [rule 15 or 16](contracts/messages.md#rules) asks for it |
>
> | Open | `PatchNotApplied` naming the unacknowledged `ScreenPatch` | Open | the same document is sent as a `Screen` with the same revision; named again, or any other revision, it is ignored |
>
> "the last document the app showed", added to what a session holds.

In "What is public in `core`", the second group gets `DocumentPatch`, `ChildListPatch`, `Splice`, `Places`, `IndexedDocument`, `PatchedDocument` and `PatchDoesNotFitException`.

### `docs/limitations.md`, near "Scroll containers and lazy lists"

> ### Lists without keys
>
> When a server screen changes, the producer sends only what changed. It finds a row again by the identity Compose gives it. Without `key(...)` around each row, that identity belongs to the position. A row added at the top then changes every row after it, and the whole screen is sent.
>
> Workaround: put `key(item.id) { ... }` around each row you build in a loop.

### `.ai/skills/system-architecture/SKILL.md`, "First feature decisions", after the `ScreenApplied` item

> - An update is a `ScreenPatch` from the last revision the device answered with `shown = true`, or a whole `Screen`. `core` applies a patch on both sides, the producer checks each one before it sends it, and a device that cannot use one asks for the whole `Screen` with `PatchNotApplied` ([messages.md](../../../specs/001-consumer-catalog-bridge/contracts/messages.md#rules), rules 15 to 18).

### New ADR

```markdown
# NNNN. An update carries only what changed

- Status: Proposed
- Date: YYYY-MM-DD
- Modules: `core`, `producer`, `consumer`

## Context

Every update sends the whole screen. On the Moto G6 a 1,000-row screen is a frame of about 355 KB, and decoding it took 225.7 ms at the median, against the 50 ms that SC-020 allows for decoding and preparing. SC-020 says that the producer then sends only what changed. <Link the run on the revision that met SC-017 and SC-019.>

What limits the answer:

- [ADR 0039](0039-one-frame-in-flight-and-the-device-confirms.md) keeps one frame in flight. After `shown = true` the device holds that revision, in its confirmed form if it was pending. After `shown = false` the producer does not know what the device holds.
- A problem can replace a shown screen, and no message says so.
- The document's rules must hold after each update, and a wrong picture must never be shown.
- The codec can change.

## Options

1. A patch by node id from the last shown revision, and a message with which the device asks for the whole screen. Cost: two new messages, a second way to build a document on the device, and more state on the producer.
2. A binary codec and whole screens. Cost: every node is still built and compared for each update.
3. Compression and whole screens. Cost: decoding stays.
4. Changed rows as whole subtrees. Cost: a list or a slot is sent whole whenever its own size changes.
5. A patch from the last sent revision, shown or not. Cost: after `shown = false` the producer cannot know whether the device still has it.
6. A patch with a hash of the result. Cost: a walk of the document on both sides for each update.

## Decision

Option 1. The rules are 15 to 18 of [contracts/messages.md](../../specs/001-consumer-catalog-bridge/contracts/messages.md#rules).

- `core` defines a patch and applies it, for both sides. The producer finds the changes in its own way, applies the patch to its base and compares before it sends it.
- The base is the last revision answered with `shown = true`. The device checks that it shows it.
- A patch that does not fit is answered with `PatchNotApplied`, and the whole screen follows with the same revision. Rule 14's window stays full meanwhile.
- The producer sends the whole screen when a patch would write more than half of the nodes.
- <Contract version 1 changes in place, because nothing is released. Or: this is contract version 2, and version 1 is served until <period>.>

## Consequences

- Good: one changed text in a 1,000-row screen is about 230 bytes in place of 352,288.
- Good: an update that changes a size sends two small messages in place of two whole screens.
- Good: the producer encodes less. Finding, checking and encoding a patch took less time than encoding the whole screen, on a desktop at 1,000 and 10,000 rows.
- Bad: a row added at the top still moves every row after it, about 15.7 KB for 2,000 nodes. <Add the phone's figure.>
- Bad: a list without `key(...)` is sent whole when a row is added or removed before its end.
- Bad: the device builds a document in two ways, which must give the same result. A test compares them on random documents.
- Bad: the producer holds one more document while a frame waits for its answer.
- Amends ADR 0039: after `shown = false` the next frame starts from the revision shown before, and a whole `Screen` can repeat the revision of a patch.
```

## 19. Decisions for the owner

1. Which update does SC-020 mean? It says "one update of a 1,000-row screen", with no kind and no percentile. Options: (a) one changed row, at the median and the 95th percentile, with a row on top reported next to it; (b) both kinds must pass. I recommend (a). SC-017 already speaks of one changed row. Cost of (a): adding a row on top may stay over 50 ms, off the main thread. Cost of (b): perhaps a shift for whole runs, with a rule about rounding, which is a design of its own.
2. A new message `PatchNotApplied`, or a new field in `ScreenApplied`? I recommend the new message. The acknowledgement keeps one job, and the window rule stays as it is. Cost: one more message and rule 17.
3. Before or after the first release? I recommend before it, as part of contract version 1. Cost: the release waits for SC-017 and SC-019, since the condition of T143 stands before the patch. If the release cannot wait, the patch becomes version 2, and the producer serves both.
4. Does the producer check each patch before it sends it? I recommend yes, always. Cost: 0.2 to 0.7 ms per update at 1,000 rows and about 3 to 9 ms at 10,000, on the desktop. It is still less than the encoding it saves. Without it, a fault in finding changes shows a wrong picture that nobody notices.
5. The same revision for the whole screen after `PatchNotApplied`. I recommend it. The alternative is a new revision, for which the scene must read and number the screen again, and `LiveScreen`, `ReportApplier` and `FrameNumbering` must know about patches. Cost: one exception in the sentence about rising revisions.
6. Does the server developer see an event when an app answers `PatchNotApplied`? I recommend no for now. It is normal after a problem, and an event is public API and so a change of its own. Cost: a fault in the library shows only in a test or a measurement.
7. Is slice 2 built even if slice 1 is fast on the phone? I recommend yes. With today's reconciler a pending update keeps about 32 ms of work at the median, before any garbage collection. Cost: one more slice.

## 20. What I ran

Everything ran in a throwaway worktree outside the repository's tracked files. Nothing of it is committed.

| Command | Exit code | Result |
|---|---|---|
| `./gradlew --no-daemon :consumer:jvmTest --tests '*DocumentReconcilerTest'` | 0 | The base builds |
| `./gradlew --no-daemon :consumer:jvmTest --tests '*PatchProbe' -i` | 1 | Four of five tests passed. `timings` stopped at 10,000 rows of 23 dp: `An y must be within 100000.0 dp either way, was 100020.0`. The 1,000-row figures before that are run 1. |
| `./gradlew --no-daemon :consumer:jvmTest --tests '*PatchProbe.timings' -i`, with lower rows at 10,000 | 0 | Run 2 |
| `./gradlew --no-daemon :consumer:jvmTest --tests '*PatchProbe.rounds' -i` | 0 | Runs 3 to 5 |
| `./gradlew --no-daemon :producer:test --tests '*NodeIdProbe' -i` | 1 | The producer's tests on `main` do not compile, see below |
| The same, with `ProducerSessionDeviceTest.kt` moved away in the worktree | 0 | Appendix D |

The machine has 4 cores and OpenJDK 25.0.5.1. The figures move by a factor of up to 2 between runs, so read them as sizes.

What the figures leave out: the prototype adds a switch to `ScreenDocument` that skips the tree check, as the real code would do in `core`. It does not number the components again, does not count nesting as JSON levels, and does not add up bytes. Its random documents are small, at most four levels deep.

Skipped: everything on a phone, because there is none here. The full build, because nothing is delivered as code.

## 21. What I noticed and did not change

- The tests of `producer` do not compile on `main`, at `0f7722c8` and at `91146ab4`. `ProducerSessionDeviceTest.kt` line 25 and `SessionScreenFixtures.kt` line 54 both declare `HOME` in one package. CI shows the job "Build" as failed on both commits. Removing the private one should be enough. I did not try that.
- The 20.6 ms for reconciling is from before T149, as said above. `measurements.md` could say so next to the figure.
- A list of 10,000 rows is not possible at a normal row height, because of the limit of 100,000 dp for a position. The spec names 10,000 app components as a limit, not rows, so nothing contradicts it. A line in `docs/limitations.md` may help.
- `ScreenDocument` checks its whole tree each time it is made. For one pending update that is three times today: after decoding, after reconciling and for the confirmed form.
- T143 names `<core>/document/NodePatch.kt`, and T143 and T144 are two tasks. This design has five slices with code and other file names. The engineering-manager may want to split the tasks.
- The producer sends no `fontVersion`, no click and no switcher yet (T126 to T128). The patch covers them all the same.

## 22. Open questions, with the choice I took

| Question | Choice |
|---|---|
| The brief says that a problem and a mismatch cannot be told apart. May a patch follow `shown = false` at all? | Yes, from the revision shown before, because the device checks it |
| `main` moved during the run | I kept the first commit, since only documents changed |
| Does a garbage collection still hit the update when no 355 KB are decoded? | Left open. Slice 1 and slice 6 report it. |

For the open questions of the knowledge skill: which figure of SC-020 counts, the median or a higher percentile?

What slowed me down: the tests of `producer` that do not compile, and one probe that ran into the position limit.

DONE.

## Appendix A: example 2, complete

One message of 15692 bytes. The prototype wrote it without the `type` field, 15,671 bytes, and each of its patch sizes leaves that field out.

```json
{"type":"ScreenPatch","revision":42,"base":41,"pending":false,"nodes":[{"type":"Scroll","id":5,"x":0.0,"y":0.0,"width":360.0,"height":666.6667,"orientation":"Vertical","contentWidth":360.0,"contentHeight":23055.0}],"lists":[{"parent":5,"splices":[{"at":0,"insert":[{"type":"Text","id":3002,"x":16.0,"y":16.0,"width":83.333336,"height":19.0,"text":"Row 1001 alpha","style":{"size":16.0,"weight":400,"color":"#FF000000"}},{"type":"Component","id":3003,"x":107.333336,"y":16.0,"width":33.333332,"height":16.333334,"maxWidth":300.0,"maxHeight":null,"name":"Ticker","values":{"count":{"type":"WholeNumber","value":1001}}}]}],"places":[{"from":2,"y":[39.0,39.0,62.0,62.0,85.0,85.0,108.0,108.0,131.0,131.0,154.0,154.0,177.0,177.0,200.0,200.0,223.0,223.0,246.0,246.0,269.0,269.0,292.0,292.0,315.0,315.0,338.0,338.0,361.0,361.0,384.0,384.0,407.0,407.0,430.0,430.0,453.0,453.0,476.0,476.0,499.0,499.0,522.0,522.0,545.0,545.0,568.0,568.0,591.0,591.0,614.0,614.0,637.0,637.0,660.0,660.0,683.0,683.0,706.0,706.0,729.0,729.0,752.0,752.0,775.0,775.0,798.0,798.0,821.0,821.0,844.0,844.0,867.0,867.0,890.0,890.0,913.0,913.0,936.0,936.0,959.0,959.0,982.0,982.0,1005.0,1005.0,1028.0,1028.0,1051.0,1051.0,1074.0,1074.0,1097.0,1097.0,1120.0,1120.0,1143.0,1143.0,1166.0,1166.0,1189.0,1189.0,1212.0,1212.0,1235.0,1235.0,1258.0,1258.0,1281.0,1281.0,1304.0,1304.0,1327.0,1327.0,1350.0,1350.0,1373.0,1373.0,1396.0,1396.0,1419.0,1419.0,1442.0,1442.0,1465.0,1465.0,1488.0,1488.0,1511.0,1511.0,1534.0,1534.0,1557.0,1557.0,1580.0,1580.0,1603.0,1603.0,1626.0,1626.0,1649.0,1649.0,1672.0,1672.0,1695.0,1695.0,1718.0,1718.0,1741.0,1741.0,1764.0,1764.0,1787.0,1787.0,1810.0,1810.0,1833.0,1833.0,1856.0,1856.0,1879.0,1879.0,1902.0,1902.0,1925.0,1925.0,1948.0,1948.0,1971.0,1971.0,1994.0,1994.0,2017.0,2017.0,2040.0,2040.0,2063.0,2063.0,2086.0,2086.0,2109.0,2109.0,2132.0,2132.0,2155.0,2155.0,2178.0,2178.0,2201.0,2201.0,2224.0,2224.0,2247.0,2247.0,2270.0,2270.0,2293.0,2293.0,2316.0,2316.0,2339.0,2339.0,2362.0,2362.0,2385.0,2385.0,2408.0,2408.0,2431.0,2431.0,2454.0,2454.0,2477.0,2477.0,2500.0,2500.0,2523.0,2523.0,2546.0,2546.0,2569.0,2569.0,2592.0,2592.0,2615.0,2615.0,2638.0,2638.0,2661.0,2661.0,2684.0,2684.0,2707.0,2707.0,2730.0,2730.0,2753.0,2753.0,2776.0,2776.0,2799.0,2799.0,2822.0,2822.0,2845.0,2845.0,2868.0,2868.0,2891.0,2891.0,2914.0,2914.0,2937.0,2937.0,2960.0,2960.0,2983.0,2983.0,3006.0,3006.0,3029.0,3029.0,3052.0,3052.0,3075.0,3075.0,3098.0,3098.0,3121.0,3121.0,3144.0,3144.0,3167.0,3167.0,3190.0,3190.0,3213.0,3213.0,3236.0,3236.0,3259.0,3259.0,3282.0,3282.0,3305.0,3305.0,3328.0,3328.0,3351.0,3351.0,3374.0,3374.0,3397.0,3397.0,3420.0,3420.0,3443.0,3443.0,3466.0,3466.0,3489.0,3489.0,3512.0,3512.0,3535.0,3535.0,3558.0,3558.0,3581.0,3581.0,3604.0,3604.0,3627.0,3627.0,3650.0,3650.0,3673.0,3673.0,3696.0,3696.0,3719.0,3719.0,3742.0,3742.0,3765.0,3765.0,3788.0,3788.0,3811.0,3811.0,3834.0,3834.0,3857.0,3857.0,3880.0,3880.0,3903.0,3903.0,3926.0,3926.0,3949.0,3949.0,3972.0,3972.0,3995.0,3995.0,4018.0,4018.0,4041.0,4041.0,4064.0,4064.0,4087.0,4087.0,4110.0,4110.0,4133.0,4133.0,4156.0,4156.0,4179.0,4179.0,4202.0,4202.0,4225.0,4225.0,4248.0,4248.0,4271.0,4271.0,4294.0,4294.0,4317.0,4317.0,4340.0,4340.0,4363.0,4363.0,4386.0,4386.0,4409.0,4409.0,4432.0,4432.0,4455.0,4455.0,4478.0,4478.0,4501.0,4501.0,4524.0,4524.0,4547.0,4547.0,4570.0,4570.0,4593.0,4593.0,4616.0,4616.0,4639.0,4639.0,4662.0,4662.0,4685.0,4685.0,4708.0,4708.0,4731.0,4731.0,4754.0,4754.0,4777.0,4777.0,4800.0,4800.0,4823.0,4823.0,4846.0,4846.0,4869.0,4869.0,4892.0,4892.0,4915.0,4915.0,4938.0,4938.0,4961.0,4961.0,4984.0,4984.0,5007.0,5007.0,5030.0,5030.0,5053.0,5053.0,5076.0,5076.0,5099.0,5099.0,5122.0,5122.0,5145.0,5145.0,5168.0,5168.0,5191.0,5191.0,5214.0,5214.0,5237.0,5237.0,5260.0,5260.0,5283.0,5283.0,5306.0,5306.0,5329.0,5329.0,5352.0,5352.0,5375.0,5375.0,5398.0,5398.0,5421.0,5421.0,5444.0,5444.0,5467.0,5467.0,5490.0,5490.0,5513.0,5513.0,5536.0,5536.0,5559.0,5559.0,5582.0,5582.0,5605.0,5605.0,5628.0,5628.0,5651.0,5651.0,5674.0,5674.0,5697.0,5697.0,5720.0,5720.0,5743.0,5743.0,5766.0,5766.0,5789.0,5789.0,5812.0,5812.0,5835.0,5835.0,5858.0,5858.0,5881.0,5881.0,5904.0,5904.0,5927.0,5927.0,5950.0,5950.0,5973.0,5973.0,5996.0,5996.0,6019.0,6019.0,6042.0,6042.0,6065.0,6065.0,6088.0,6088.0,6111.0,6111.0,6134.0,6134.0,6157.0,6157.0,6180.0,6180.0,6203.0,6203.0,6226.0,6226.0,6249.0,6249.0,6272.0,6272.0,6295.0,6295.0,6318.0,6318.0,6341.0,6341.0,6364.0,6364.0,6387.0,6387.0,6410.0,6410.0,6433.0,6433.0,6456.0,6456.0,6479.0,6479.0,6502.0,6502.0,6525.0,6525.0,6548.0,6548.0,6571.0,6571.0,6594.0,6594.0,6617.0,6617.0,6640.0,6640.0,6663.0,6663.0,6686.0,6686.0,6709.0,6709.0,6732.0,6732.0,6755.0,6755.0,6778.0,6778.0,6801.0,6801.0,6824.0,6824.0,6847.0,6847.0,6870.0,6870.0,6893.0,6893.0,6916.0,6916.0,6939.0,6939.0,6962.0,6962.0,6985.0,6985.0,7008.0,7008.0,7031.0,7031.0,7054.0,7054.0,7077.0,7077.0,7100.0,7100.0,7123.0,7123.0,7146.0,7146.0,7169.0,7169.0,7192.0,7192.0,7215.0,7215.0,7238.0,7238.0,7261.0,7261.0,7284.0,7284.0,7307.0,7307.0,7330.0,7330.0,7353.0,7353.0,7376.0,7376.0,7399.0,7399.0,7422.0,7422.0,7445.0,7445.0,7468.0,7468.0,7491.0,7491.0,7514.0,7514.0,7537.0,7537.0,7560.0,7560.0,7583.0,7583.0,7606.0,7606.0,7629.0,7629.0,7652.0,7652.0,7675.0,7675.0,7698.0,7698.0,7721.0,7721.0,7744.0,7744.0,7767.0,7767.0,7790.0,7790.0,7813.0,7813.0,7836.0,7836.0,7859.0,7859.0,7882.0,7882.0,7905.0,7905.0,7928.0,7928.0,7951.0,7951.0,7974.0,7974.0,7997.0,7997.0,8020.0,8020.0,8043.0,8043.0,8066.0,8066.0,8089.0,8089.0,8112.0,8112.0,8135.0,8135.0,8158.0,8158.0,8181.0,8181.0,8204.0,8204.0,8227.0,8227.0,8250.0,8250.0,8273.0,8273.0,8296.0,8296.0,8319.0,8319.0,8342.0,8342.0,8365.0,8365.0,8388.0,8388.0,8411.0,8411.0,8434.0,8434.0,8457.0,8457.0,8480.0,8480.0,8503.0,8503.0,8526.0,8526.0,8549.0,8549.0,8572.0,8572.0,8595.0,8595.0,8618.0,8618.0,8641.0,8641.0,8664.0,8664.0,8687.0,8687.0,8710.0,8710.0,8733.0,8733.0,8756.0,8756.0,8779.0,8779.0,8802.0,8802.0,8825.0,8825.0,8848.0,8848.0,8871.0,8871.0,8894.0,8894.0,8917.0,8917.0,8940.0,8940.0,8963.0,8963.0,8986.0,8986.0,9009.0,9009.0,9032.0,9032.0,9055.0,9055.0,9078.0,9078.0,9101.0,9101.0,9124.0,9124.0,9147.0,9147.0,9170.0,9170.0,9193.0,9193.0,9216.0,9216.0,9239.0,9239.0,9262.0,9262.0,9285.0,9285.0,9308.0,9308.0,9331.0,9331.0,9354.0,9354.0,9377.0,9377.0,9400.0,9400.0,9423.0,9423.0,9446.0,9446.0,9469.0,9469.0,9492.0,9492.0,9515.0,9515.0,9538.0,9538.0,9561.0,9561.0,9584.0,9584.0,9607.0,9607.0,9630.0,9630.0,9653.0,9653.0,9676.0,9676.0,9699.0,9699.0,9722.0,9722.0,9745.0,9745.0,9768.0,9768.0,9791.0,9791.0,9814.0,9814.0,9837.0,9837.0,9860.0,9860.0,9883.0,9883.0,9906.0,9906.0,9929.0,9929.0,9952.0,9952.0,9975.0,9975.0,9998.0,9998.0,10021.0,10021.0,10044.0,10044.0,10067.0,10067.0,10090.0,10090.0,10113.0,10113.0,10136.0,10136.0,10159.0,10159.0,10182.0,10182.0,10205.0,10205.0,10228.0,10228.0,10251.0,10251.0,10274.0,10274.0,10297.0,10297.0,10320.0,10320.0,10343.0,10343.0,10366.0,10366.0,10389.0,10389.0,10412.0,10412.0,10435.0,10435.0,10458.0,10458.0,10481.0,10481.0,10504.0,10504.0,10527.0,10527.0,10550.0,10550.0,10573.0,10573.0,10596.0,10596.0,10619.0,10619.0,10642.0,10642.0,10665.0,10665.0,10688.0,10688.0,10711.0,10711.0,10734.0,10734.0,10757.0,10757.0,10780.0,10780.0,10803.0,10803.0,10826.0,10826.0,10849.0,10849.0,10872.0,10872.0,10895.0,10895.0,10918.0,10918.0,10941.0,10941.0,10964.0,10964.0,10987.0,10987.0,11010.0,11010.0,11033.0,11033.0,11056.0,11056.0,11079.0,11079.0,11102.0,11102.0,11125.0,11125.0,11148.0,11148.0,11171.0,11171.0,11194.0,11194.0,11217.0,11217.0,11240.0,11240.0,11263.0,11263.0,11286.0,11286.0,11309.0,11309.0,11332.0,11332.0,11355.0,11355.0,11378.0,11378.0,11401.0,11401.0,11424.0,11424.0,11447.0,11447.0,11470.0,11470.0,11493.0,11493.0,11516.0,11516.0,11539.0,11539.0,11562.0,11562.0,11585.0,11585.0,11608.0,11608.0,11631.0,11631.0,11654.0,11654.0,11677.0,11677.0,11700.0,11700.0,11723.0,11723.0,11746.0,11746.0,11769.0,11769.0,11792.0,11792.0,11815.0,11815.0,11838.0,11838.0,11861.0,11861.0,11884.0,11884.0,11907.0,11907.0,11930.0,11930.0,11953.0,11953.0,11976.0,11976.0,11999.0,11999.0,12022.0,12022.0,12045.0,12045.0,12068.0,12068.0,12091.0,12091.0,12114.0,12114.0,12137.0,12137.0,12160.0,12160.0,12183.0,12183.0,12206.0,12206.0,12229.0,12229.0,12252.0,12252.0,12275.0,12275.0,12298.0,12298.0,12321.0,12321.0,12344.0,12344.0,12367.0,12367.0,12390.0,12390.0,12413.0,12413.0,12436.0,12436.0,12459.0,12459.0,12482.0,12482.0,12505.0,12505.0,12528.0,12528.0,12551.0,12551.0,12574.0,12574.0,12597.0,12597.0,12620.0,12620.0,12643.0,12643.0,12666.0,12666.0,12689.0,12689.0,12712.0,12712.0,12735.0,12735.0,12758.0,12758.0,12781.0,12781.0,12804.0,12804.0,12827.0,12827.0,12850.0,12850.0,12873.0,12873.0,12896.0,12896.0,12919.0,12919.0,12942.0,12942.0,12965.0,12965.0,12988.0,12988.0,13011.0,13011.0,13034.0,13034.0,13057.0,13057.0,13080.0,13080.0,13103.0,13103.0,13126.0,13126.0,13149.0,13149.0,13172.0,13172.0,13195.0,13195.0,13218.0,13218.0,13241.0,13241.0,13264.0,13264.0,13287.0,13287.0,13310.0,13310.0,13333.0,13333.0,13356.0,13356.0,13379.0,13379.0,13402.0,13402.0,13425.0,13425.0,13448.0,13448.0,13471.0,13471.0,13494.0,13494.0,13517.0,13517.0,13540.0,13540.0,13563.0,13563.0,13586.0,13586.0,13609.0,13609.0,13632.0,13632.0,13655.0,13655.0,13678.0,13678.0,13701.0,13701.0,13724.0,13724.0,13747.0,13747.0,13770.0,13770.0,13793.0,13793.0,13816.0,13816.0,13839.0,13839.0,13862.0,13862.0,13885.0,13885.0,13908.0,13908.0,13931.0,13931.0,13954.0,13954.0,13977.0,13977.0,14000.0,14000.0,14023.0,14023.0,14046.0,14046.0,14069.0,14069.0,14092.0,14092.0,14115.0,14115.0,14138.0,14138.0,14161.0,14161.0,14184.0,14184.0,14207.0,14207.0,14230.0,14230.0,14253.0,14253.0,14276.0,14276.0,14299.0,14299.0,14322.0,14322.0,14345.0,14345.0,14368.0,14368.0,14391.0,14391.0,14414.0,14414.0,14437.0,14437.0,14460.0,14460.0,14483.0,14483.0,14506.0,14506.0,14529.0,14529.0,14552.0,14552.0,14575.0,14575.0,14598.0,14598.0,14621.0,14621.0,14644.0,14644.0,14667.0,14667.0,14690.0,14690.0,14713.0,14713.0,14736.0,14736.0,14759.0,14759.0,14782.0,14782.0,14805.0,14805.0,14828.0,14828.0,14851.0,14851.0,14874.0,14874.0,14897.0,14897.0,14920.0,14920.0,14943.0,14943.0,14966.0,14966.0,14989.0,14989.0,15012.0,15012.0,15035.0,15035.0,15058.0,15058.0,15081.0,15081.0,15104.0,15104.0,15127.0,15127.0,15150.0,15150.0,15173.0,15173.0,15196.0,15196.0,15219.0,15219.0,15242.0,15242.0,15265.0,15265.0,15288.0,15288.0,15311.0,15311.0,15334.0,15334.0,15357.0,15357.0,15380.0,15380.0,15403.0,15403.0,15426.0,15426.0,15449.0,15449.0,15472.0,15472.0,15495.0,15495.0,15518.0,15518.0,15541.0,15541.0,15564.0,15564.0,15587.0,15587.0,15610.0,15610.0,15633.0,15633.0,15656.0,15656.0,15679.0,15679.0,15702.0,15702.0,15725.0,15725.0,15748.0,15748.0,15771.0,15771.0,15794.0,15794.0,15817.0,15817.0,15840.0,15840.0,15863.0,15863.0,15886.0,15886.0,15909.0,15909.0,15932.0,15932.0,15955.0,15955.0,15978.0,15978.0,16001.0,16001.0,16024.0,16024.0,16047.0,16047.0,16070.0,16070.0,16093.0,16093.0,16116.0,16116.0,16139.0,16139.0,16162.0,16162.0,16185.0,16185.0,16208.0,16208.0,16231.0,16231.0,16254.0,16254.0,16277.0,16277.0,16300.0,16300.0,16323.0,16323.0,16346.0,16346.0,16369.0,16369.0,16392.0,16392.0,16415.0,16415.0,16438.0,16438.0,16461.0,16461.0,16484.0,16484.0,16507.0,16507.0,16530.0,16530.0,16553.0,16553.0,16576.0,16576.0,16599.0,16599.0,16622.0,16622.0,16645.0,16645.0,16668.0,16668.0,16691.0,16691.0,16714.0,16714.0,16737.0,16737.0,16760.0,16760.0,16783.0,16783.0,16806.0,16806.0,16829.0,16829.0,16852.0,16852.0,16875.0,16875.0,16898.0,16898.0,16921.0,16921.0,16944.0,16944.0,16967.0,16967.0,16990.0,16990.0,17013.0,17013.0,17036.0,17036.0,17059.0,17059.0,17082.0,17082.0,17105.0,17105.0,17128.0,17128.0,17151.0,17151.0,17174.0,17174.0,17197.0,17197.0,17220.0,17220.0,17243.0,17243.0,17266.0,17266.0,17289.0,17289.0,17312.0,17312.0,17335.0,17335.0,17358.0,17358.0,17381.0,17381.0,17404.0,17404.0,17427.0,17427.0,17450.0,17450.0,17473.0,17473.0,17496.0,17496.0,17519.0,17519.0,17542.0,17542.0,17565.0,17565.0,17588.0,17588.0,17611.0,17611.0,17634.0,17634.0,17657.0,17657.0,17680.0,17680.0,17703.0,17703.0,17726.0,17726.0,17749.0,17749.0,17772.0,17772.0,17795.0,17795.0,17818.0,17818.0,17841.0,17841.0,17864.0,17864.0,17887.0,17887.0,17910.0,17910.0,17933.0,17933.0,17956.0,17956.0,17979.0,17979.0,18002.0,18002.0,18025.0,18025.0,18048.0,18048.0,18071.0,18071.0,18094.0,18094.0,18117.0,18117.0,18140.0,18140.0,18163.0,18163.0,18186.0,18186.0,18209.0,18209.0,18232.0,18232.0,18255.0,18255.0,18278.0,18278.0,18301.0,18301.0,18324.0,18324.0,18347.0,18347.0,18370.0,18370.0,18393.0,18393.0,18416.0,18416.0,18439.0,18439.0,18462.0,18462.0,18485.0,18485.0,18508.0,18508.0,18531.0,18531.0,18554.0,18554.0,18577.0,18577.0,18600.0,18600.0,18623.0,18623.0,18646.0,18646.0,18669.0,18669.0,18692.0,18692.0,18715.0,18715.0,18738.0,18738.0,18761.0,18761.0,18784.0,18784.0,18807.0,18807.0,18830.0,18830.0,18853.0,18853.0,18876.0,18876.0,18899.0,18899.0,18922.0,18922.0,18945.0,18945.0,18968.0,18968.0,18991.0,18991.0,19014.0,19014.0,19037.0,19037.0,19060.0,19060.0,19083.0,19083.0,19106.0,19106.0,19129.0,19129.0,19152.0,19152.0,19175.0,19175.0,19198.0,19198.0,19221.0,19221.0,19244.0,19244.0,19267.0,19267.0,19290.0,19290.0,19313.0,19313.0,19336.0,19336.0,19359.0,19359.0,19382.0,19382.0,19405.0,19405.0,19428.0,19428.0,19451.0,19451.0,19474.0,19474.0,19497.0,19497.0,19520.0,19520.0,19543.0,19543.0,19566.0,19566.0,19589.0,19589.0,19612.0,19612.0,19635.0,19635.0,19658.0,19658.0,19681.0,19681.0,19704.0,19704.0,19727.0,19727.0,19750.0,19750.0,19773.0,19773.0,19796.0,19796.0,19819.0,19819.0,19842.0,19842.0,19865.0,19865.0,19888.0,19888.0,19911.0,19911.0,19934.0,19934.0,19957.0,19957.0,19980.0,19980.0,20003.0,20003.0,20026.0,20026.0,20049.0,20049.0,20072.0,20072.0,20095.0,20095.0,20118.0,20118.0,20141.0,20141.0,20164.0,20164.0,20187.0,20187.0,20210.0,20210.0,20233.0,20233.0,20256.0,20256.0,20279.0,20279.0,20302.0,20302.0,20325.0,20325.0,20348.0,20348.0,20371.0,20371.0,20394.0,20394.0,20417.0,20417.0,20440.0,20440.0,20463.0,20463.0,20486.0,20486.0,20509.0,20509.0,20532.0,20532.0,20555.0,20555.0,20578.0,20578.0,20601.0,20601.0,20624.0,20624.0,20647.0,20647.0,20670.0,20670.0,20693.0,20693.0,20716.0,20716.0,20739.0,20739.0,20762.0,20762.0,20785.0,20785.0,20808.0,20808.0,20831.0,20831.0,20854.0,20854.0,20877.0,20877.0,20900.0,20900.0,20923.0,20923.0,20946.0,20946.0,20969.0,20969.0,20992.0,20992.0,21015.0,21015.0,21038.0,21038.0,21061.0,21061.0,21084.0,21084.0,21107.0,21107.0,21130.0,21130.0,21153.0,21153.0,21176.0,21176.0,21199.0,21199.0,21222.0,21222.0,21245.0,21245.0,21268.0,21268.0,21291.0,21291.0,21314.0,21314.0,21337.0,21337.0,21360.0,21360.0,21383.0,21383.0,21406.0,21406.0,21429.0,21429.0,21452.0,21452.0,21475.0,21475.0,21498.0,21498.0,21521.0,21521.0,21544.0,21544.0,21567.0,21567.0,21590.0,21590.0,21613.0,21613.0,21636.0,21636.0,21659.0,21659.0,21682.0,21682.0,21705.0,21705.0,21728.0,21728.0,21751.0,21751.0,21774.0,21774.0,21797.0,21797.0,21820.0,21820.0,21843.0,21843.0,21866.0,21866.0,21889.0,21889.0,21912.0,21912.0,21935.0,21935.0,21958.0,21958.0,21981.0,21981.0,22004.0,22004.0,22027.0,22027.0,22050.0,22050.0,22073.0,22073.0,22096.0,22096.0,22119.0,22119.0,22142.0,22142.0,22165.0,22165.0,22188.0,22188.0,22211.0,22211.0,22234.0,22234.0,22257.0,22257.0,22280.0,22280.0,22303.0,22303.0,22326.0,22326.0,22349.0,22349.0,22372.0,22372.0,22395.0,22395.0,22418.0,22418.0,22441.0,22441.0,22464.0,22464.0,22487.0,22487.0,22510.0,22510.0,22533.0,22533.0,22556.0,22556.0,22579.0,22579.0,22602.0,22602.0,22625.0,22625.0,22648.0,22648.0,22671.0,22671.0,22694.0,22694.0,22717.0,22717.0,22740.0,22740.0,22763.0,22763.0,22786.0,22786.0,22809.0,22809.0,22832.0,22832.0,22855.0,22855.0,22878.0,22878.0,22901.0,22901.0,22924.0,22924.0,22947.0,22947.0,22970.0,22970.0,22993.0,22993.0,23016.0,23016.0]}]}]}
```

## Appendix B: the raw figures

All times are medians in ms. The columns: whole frame bytes, patch bytes, decode whole, reconcile, decode patch, apply with new indexes, apply and today's reconciler, compare two equal documents, find changes, apply and compare, encode whole, encode patch. In run 1 the comparison stopped at the first difference, so that column means nothing there.

```text
run 1
1000 one text | 352288 | 209 | 3.804 | 0.656 | 0.002 | 0.150 | 0.524 | 0.001 | 0.283 | 0.243 | 1.172 | 0.001
1000 row on top | 352641 | 15671 | 3.659 | 0.475 | 0.252 | 0.468 | 1.385 | 0.000 | 0.232 | 0.575 | 1.101 | 0.082
1000 one ticker pending | 352304 | 267 | 3.687 | 0.766 | 0.003 | 0.154 | 0.842 | 0.001 | 0.184 | 0.216 | 1.147 | 0.001
1000 texts of 10% rows | 352783 | 16027 | 3.903 | 0.499 | 0.173 | 0.151 | 0.605 | 0.000 | 0.268 | 0.389 | 1.249 | 0.045
1000 texts of 25% rows | 353533 | 40007 | 5.547 | 0.660 | 0.568 | 0.150 | 0.677 | 0.000 | 0.194 | 0.459 | 1.133 | 0.116
1000 texts of 50% rows | 354783 | 79997 | 4.208 | 0.536 | 0.747 | 0.231 | 0.967 | 0.000 | 0.299 | 0.498 | 1.657 | 0.227
1000 texts of 75% rows | 356033 | 120017 | 4.330 | 0.515 | 1.180 | 0.382 | 0.713 | 0.000 | 0.182 | 0.421 | 1.099 | 0.535
1000 texts of 100% rows | 357283 | 160032 | 5.803 | 0.742 | 1.843 | 0.360 | 0.802 | 0.000 | 0.249 | 0.804 | 1.131 | 0.459

run 2
1000 one text | 352288 | 209 | 3.808 | 0.360 | 0.003 | 0.090 | 0.368 | 0.052 | 0.114 | 0.185 | 1.228 | 0.001
1000 row on top | 352641 | 15671 | 3.914 | 0.445 | 0.295 | 0.960 | 1.376 | 0.054 | 0.321 | 0.638 | 1.202 | 0.081
1000 one ticker pending | 352304 | 267 | 5.176 | 0.656 | 0.003 | 0.252 | 0.739 | 0.066 | 0.128 | 0.207 | 1.072 | 0.001
1000 texts of 10% rows | 352783 | 16027 | 3.854 | 0.405 | 0.126 | 0.153 | 0.486 | 0.054 | 0.191 | 0.462 | 1.496 | 0.045
1000 texts of 25% rows | 353533 | 40007 | 5.426 | 0.450 | 0.336 | 0.247 | 0.633 | 0.074 | 0.133 | 0.280 | 1.101 | 0.112
1000 texts of 50% rows | 354783 | 79997 | 4.334 | 0.571 | 1.102 | 0.207 | 0.635 | 0.049 | 0.130 | 0.354 | 1.062 | 0.336
1000 texts of 75% rows | 356033 | 120017 | 4.195 | 0.436 | 1.155 | 0.568 | 0.650 | 0.049 | 0.137 | 0.481 | 1.091 | 0.555
1000 texts of 100% rows | 357283 | 160032 | 5.605 | 0.564 | 2.233 | 0.503 | 0.836 | 0.047 | 0.167 | 0.693 | 1.682 | 0.727
1000 every node wider | 352283 | 352013 | 4.526 | 0.427 | 5.301 | 2.754 | 3.492 | 0.083 | 0.185 | 0.928 | 1.146 | 1.088
10000 one text | 3558086 | 208 | 78.762 | 6.548 | 0.003 | 1.132 | 6.454 | 0.717 | 1.590 | 3.255 | 18.788 | 0.001
10000 row on top | 3558433 | 158169 | 78.892 | 6.511 | 1.885 | 8.411 | 16.784 | 1.307 | 2.336 | 9.061 | 18.723 | 1.345
10000 one ticker pending | 3558102 | 266 | 81.681 | 10.863 | 0.002 | 2.079 | 11.187 | 0.992 | 2.971 | 2.676 | 14.679 | 0.001

runs 3 to 5
round 0 one text | 352288 | 209 | 4.347 | 0.364 | 0.003 | 0.095 | 0.431 | 0.042 | 0.153 | 0.306 | 2.189 | 0.002
round 0 row on top | 352641 | 15671 | 5.278 | 0.409 | 0.250 | 0.566 | 1.405 | 0.111 | 0.325 | 0.741 | 2.026 | 0.124
round 0 one ticker pending | 352304 | 267 | 5.721 | 0.617 | 0.003 | 0.257 | 0.964 | 0.080 | 0.190 | 0.279 | 1.710 | 0.001
round 0 draw order walk: 0.051
round 0 copy of the id map: 0.031
round 1 one text | 352288 | 209 | 5.736 | 0.581 | 0.003 | 0.108 | 0.542 | 0.079 | 0.202 | 0.291 | 1.694 | 0.001
round 1 row on top | 352641 | 15671 | 5.917 | 0.560 | 0.275 | 0.613 | 1.186 | 0.064 | 0.182 | 0.482 | 1.069 | 0.122
round 1 one ticker pending | 352304 | 267 | 6.012 | 1.001 | 0.003 | 0.231 | 1.049 | 0.090 | 0.156 | 0.312 | 1.440 | 0.001
round 1 draw order walk: 0.044
round 1 copy of the id map: 0.023
round 2 one text | 352288 | 209 | 5.409 | 0.347 | 0.002 | 0.113 | 0.383 | 0.049 | 0.187 | 0.238 | 1.417 | 0.001
round 2 row on top | 352641 | 15671 | 6.206 | 0.438 | 0.231 | 0.475 | 1.139 | 0.069 | 0.207 | 0.716 | 1.744 | 0.125
round 2 one ticker pending | 352304 | 267 | 6.343 | 1.047 | 0.002 | 0.140 | 1.037 | 0.212 | 0.191 | 0.315 | 1.866 | 0.001
round 2 draw order walk: 0.049
round 2 copy of the id map: 0.020

correctness
random patches equal to the whole document: 16793, edits the document rules refused: 3207
steps of patches on patches: 19652
wrong base: refused 1007, equal anyway 656, wrong picture 2214
the confirmed form made from the asked ids equals the one of core
```

## Appendix C: the prototype

In `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/`, with the serialization convention plugin added to `consumer/build.gradle.kts` and this change in `core`. It is not code to copy: it leaves out what part 20 names.

```diff
diff --git a/consumer/build.gradle.kts b/consumer/build.gradle.kts
--- a/consumer/build.gradle.kts
+++ b/consumer/build.gradle.kts
@@ -4,6 +4,7 @@ import javax.inject.Inject
 plugins {
     alias(libs.plugins.ssrcompose.conventions.kmp.library)
     alias(libs.plugins.ssrcompose.conventions.compose)
+    alias(libs.plugins.ssrcompose.conventions.serialization)
     alias(libs.plugins.ssrcompose.conventions.publishing)
 }
 
diff --git a/core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/ScreenDocument.kt b/core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/ScreenDocument.kt
--- a/core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/ScreenDocument.kt
+++ b/core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/ScreenDocument.kt
@@ -19,6 +19,9 @@ public data class ScreenDocument(
     val root: DocumentNode.Box,
 ) {
     init {
-        requireValidTree(root = root)
+        if (!ProbeSwitch.skipTreeCheck) requireValidTree(root = root)
     }
 }
+
+@InternalSsrComposeApi
+public object ProbeSwitch { public var skipTreeCheck: Boolean = false }
```

`PatchPrototype.kt`:

```kotlin
package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ProbeSwitch
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("ScreenPatch")
data class ScreenPatch(
    val revision: Long,
    val base: Long,
    val pending: Boolean,
    val nodes: List<DocumentNode> = emptyList(),
    val lists: List<ChildListPatch> = emptyList(),
)

@Serializable
data class ChildListPatch(
    val parent: Int,
    val slot: String? = null,
    val variant: Int? = null,
    val splices: List<Splice> = emptyList(),
    val places: List<Places> = emptyList(),
)

@Serializable
data class Splice(val at: Int, val remove: Int = 0, val insert: List<DocumentNode> = emptyList())

@Serializable
data class Places(val from: Int, val x: List<Float>? = null, val y: List<Float>? = null)

class DoesNotFit(message: String) : IllegalArgumentException(message)

data class ListKey(val slot: String? = null, val variant: Int? = null)

fun DocumentNode.childLists(): List<Pair<ListKey, List<DocumentNode>>> = when (this) {
    is DocumentNode.Text -> emptyList()
    is DocumentNode.Box -> listOf(ListKey() to children)
    is DocumentNode.Scroll -> listOf(ListKey() to children)
    is DocumentNode.Switcher -> variants.mapIndexed { index, nodes -> ListKey(variant = index) to nodes }
    is DocumentNode.Component -> slots.map { (name, slot) -> ListKey(slot = name) to slot.nodes }
}

fun DocumentNode.withLists(lists: Map<ListKey, List<DocumentNode>>): DocumentNode = when (this) {
    is DocumentNode.Text -> this
    is DocumentNode.Box -> copy(children = lists.getValue(ListKey()))
    is DocumentNode.Scroll -> copy(children = lists.getValue(ListKey()))
    is DocumentNode.Switcher -> copy(variants = variants.indices.map { lists.getValue(ListKey(variant = it)) })
    is DocumentNode.Component -> copy(
        slots = slots.mapValues { (name, slot) -> slot.copy(nodes = lists.getValue(ListKey(slot = name))) },
    )
}

fun DocumentNode.shell(): DocumentNode = when (this) {
    is DocumentNode.Text -> this
    is DocumentNode.Box -> if (children.isEmpty()) this else copy(children = emptyList())
    is DocumentNode.Scroll -> if (children.isEmpty()) this else copy(children = emptyList())
    is DocumentNode.Switcher -> copy(variants = variants.map { emptyList() })
    is DocumentNode.Component -> if (slots.isEmpty()) this else {
        copy(slots = slots.mapValues { (_, slot) -> slot.copy(nodes = emptyList()) })
    }
}

fun DocumentNode.placedAt(x: Float, y: Float): DocumentNode = when (this) {
    is DocumentNode.Text -> copy(x = x, y = y)
    is DocumentNode.Box -> copy(x = x, y = y)
    is DocumentNode.Scroll -> copy(x = x, y = y)
    is DocumentNode.Switcher -> copy(x = x, y = y)
    is DocumentNode.Component -> copy(x = x, y = y)
}

fun DocumentNode.sameOwnExceptPlace(other: DocumentNode): Boolean = when {
    id != other.id || width != other.width || height != other.height -> false
    this is DocumentNode.Text && other is DocumentNode.Text ->
        text == other.text && style == other.style && maxLines == other.maxLines && overflow == other.overflow &&
            click == other.click && semantics == other.semantics
    this is DocumentNode.Box && other is DocumentNode.Box ->
        decoration == other.decoration && click == other.click && semantics == other.semantics
    this is DocumentNode.Scroll && other is DocumentNode.Scroll ->
        orientation == other.orientation && contentWidth == other.contentWidth && contentHeight == other.contentHeight
    this is DocumentNode.Switcher && other is DocumentNode.Switcher ->
        selected == other.selected && largestWidth == other.largestWidth && largestHeight == other.largestHeight &&
            variants.size == other.variants.size
    this is DocumentNode.Component && other is DocumentNode.Component ->
        name == other.name && measured == other.measured && values == other.values && callbacks == other.callbacks &&
            maxWidth == other.maxWidth && maxHeight == other.maxHeight && minWidth == other.minWidth &&
            minHeight == other.minHeight && slots.size == other.slots.size && sameSlotShells(slots, other.slots)
    else -> false
}

private fun sameSlotShells(a: Map<String, SlotContent>, b: Map<String, SlotContent>): Boolean {
    val others = b.entries.iterator()
    for ((name, slot) in a) {
        val (otherName, other) = others.next()
        if (name != otherName || slot.width != other.width || slot.height != other.height) return false
        if (slot.space != other.space) return false
    }
    return true
}

fun sameKind(a: DocumentNode, b: DocumentNode) = a::class == b::class

/** Null when more than [mostNodes] nodes would be written. */
fun diff(base: ScreenDocument, next: ScreenDocument, mostNodes: Int): Pair<List<DocumentNode>, List<ChildListPatch>>? {
    val shells = ArrayList<DocumentNode>()
    val lists = ArrayList<ChildListPatch>()
    var written = 0
    if (base.root.id != next.root.id) return null
    val work = ArrayDeque<Pair<DocumentNode, DocumentNode>>()
    if (!next.root.sameOwnExceptPlace(base.root) || next.root.x != base.root.x || next.root.y != base.root.y) {
        shells += next.root.shell()
        written++
    }
    work.addLast(base.root to next.root)
    while (work.isNotEmpty()) {
        val (old, new) = work.removeLast()
        if (old === new) continue
        val oldLists = old.childLists().toMap()
        for ((key, newChildren) in new.childLists()) {
            val oldChildren = oldLists[key].orEmpty()
            val kept = keptPositions(old = oldChildren, new = newChildren)
            val splices = splicesOf(oldChildren.size, newChildren, kept)
            splices.forEach { splice -> written += splice.insert.sumOf { it.countNodes() } }
            var movedX = false
            val runs = ArrayList<IntRange>()
            var runStart = -1
            for (index in newChildren.indices) {
                val child = newChildren[index]
                val oldIndex = kept[index]
                val oldChild = if (oldIndex < 0) null else oldChildren[oldIndex]
                val sameOwn = oldChild != null && child.sameOwnExceptPlace(oldChild)
                val moved = oldChild != null && (child.x != oldChild.x || child.y != oldChild.y)
                if (oldChild != null) {
                    if (!sameOwn) {
                        shells += child.shell()
                        written++
                    }
                    if (child !is DocumentNode.Text) work.addLast(oldChild to child)
                }
                if (moved && sameOwn) {
                    if (runStart < 0) runStart = index
                } else if (oldChild != null && !moved && runStart >= 0) {
                    runs += runStart until index
                    runStart = -1
                }
                if (written > mostNodes) return null
            }
            if (runStart >= 0) runs += runStart until newChildren.size
            val places = runs.map { run ->
                val changesX = run.any { kept[it] >= 0 && newChildren[it].x != oldChildren[kept[it]].x }
                val changesY = run.any { kept[it] >= 0 && newChildren[it].y != oldChildren[kept[it]].y }
                Places(
                    from = run.first,
                    x = if (changesX) run.map { newChildren[it].x } else null,
                    y = if (changesY) run.map { newChildren[it].y } else null,
                )
            }
            if (splices.isNotEmpty() || places.isNotEmpty()) {
                lists += ChildListPatch(new.id, key.slot, key.variant, splices, places)
            }
            if (written > mostNodes) return null
        }
    }
    return shells to lists
}

private fun DocumentNode.countNodes(): Int = depthFirst { it.allChildren }.count()

/** For each new child, the position of the same node in [old], or -1 when it is written as new. */
private fun keptPositions(old: List<DocumentNode>, new: List<DocumentNode>): IntArray {
    val kept = IntArray(new.size) { -1 }
    var start = 0
    val shortest = minOf(old.size, new.size)
    while (start < shortest && old[start].id == new[start].id && sameKind(old[start], new[start])) {
        kept[start] = start
        start++
    }
    var oldEnd = old.size
    var newEnd = new.size
    while (oldEnd > start && newEnd > start && old[oldEnd - 1].id == new[newEnd - 1].id &&
        sameKind(old[oldEnd - 1], new[newEnd - 1])
    ) {
        oldEnd--
        newEnd--
        kept[newEnd] = oldEnd
    }
    if (oldEnd == start || newEnd == start) return kept
    val oldById = HashMap<Int, Int>()
    for (index in start until oldEnd) oldById[old[index].id] = index
    val tails = ArrayList<Int>()
    val previous = IntArray(new.size) { -1 }
    val position = IntArray(new.size) { -1 }
    for (index in start until newEnd) {
        val oldIndex = oldById[new[index].id] ?: continue
        if (!sameKind(old[oldIndex], new[index])) continue
        position[index] = oldIndex
        var low = 0
        var high = tails.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (position[tails[middle]] < oldIndex) low = middle + 1 else high = middle
        }
        if (low > 0) previous[index] = tails[low - 1]
        if (low == tails.size) tails += index else tails[low] = index
    }
    var at = tails.lastOrNull() ?: -1
    while (at >= 0) {
        kept[at] = position[at]
        at = previous[at]
    }
    return kept
}

private fun splicesOf(oldSize: Int, new: List<DocumentNode>, kept: IntArray): List<Splice> {
    val splices = ArrayList<Splice>()
    var oldAt = 0
    var newAt = 0
    while (newAt <= new.size) {
        val insertFrom = newAt
        while (newAt < new.size && kept[newAt] < 0) newAt++
        val nextOld = if (newAt < new.size) kept[newAt] else oldSize
        if (nextOld > oldAt || newAt > insertFrom) {
            splices += Splice(oldAt, nextOld - oldAt, new.subList(insertFrom, newAt).toList())
        }
        oldAt = nextOld + 1
        newAt++
    }
    return splices
}

/** What the prototype needs of a held document. */
class PatchIndex(val root: Int, val nodes: Map<Int, DocumentNode>, val parents: Map<Int, Int>) {
    companion object {
        fun of(document: ScreenDocument): PatchIndex {
            val nodes = HashMap<Int, DocumentNode>()
            val parents = HashMap<Int, Int>()
            val pending = ArrayDeque<DocumentNode>()
            pending.addLast(document.root)
            while (pending.isNotEmpty()) {
                val node = pending.removeLast()
                nodes[node.id] = node
                node.childLists().forEach { (_, children) ->
                    children.forEach { child ->
                        parents[child.id] = node.id
                        pending.addLast(child)
                    }
                }
            }
            return PatchIndex(document.root.id, nodes, parents)
        }
    }
}

class Patched(val index: PatchIndex, val changed: Map<Int, DocumentNode>, val removed: Set<Int>) {
    val root: DocumentNode.Box get() = index.nodes.getValue(index.root) as DocumentNode.Box
}

private const val MOST_ANCESTORS = 128

fun fits(condition: Boolean, message: () -> String) {
    if (!condition) throw DoesNotFit(message())
}

fun PatchIndex.apply(shells: List<DocumentNode>, lists: List<ChildListPatch>): Patched {
    val shellById = HashMap<Int, DocumentNode>()
    shells.forEach { shell -> fits(shellById.put(shell.id, shell) == null) { "two shells for ${shell.id}" } }
    val listsById = HashMap<Int, HashMap<ListKey, ChildListPatch>>()
    lists.forEach { list ->
        val ofParent = listsById.getOrPut(list.parent) { HashMap() }
        fits(ofParent.put(ListKey(list.slot, list.variant), list) == null) { "a list of ${list.parent} twice" }
    }
    val targets = shellById.keys + listsById.keys
    val depths = HashMap<Int, Int>()
    fun depthOf(id: Int): Int = depths[id] ?: run {
        fits(id in nodes) { "no node $id" }
        val depth = if (id == root) 0 else depthOf(parents.getValue(id)) + 1
        fits(depth < MOST_ANCESTORS) { "too deep" }
        depths[id] = depth
        depth
    }
    targets.forEach(::depthOf)
    val removed = HashSet<Int>()
    val inserted = HashMap<Int, DocumentNode>()
    val newParents = HashMap<Int, Int>()
    val changed = HashMap<Int, DocumentNode>()
    fun remove(node: DocumentNode) = node.depthFirst { it.allChildren }.forEach { removed += it.id }
    fun insert(node: DocumentNode, parent: Int): DocumentNode {
        val own = node.childLists().associate { (key, children) -> key to children.map { insert(it, node.id) } }
        val held = nodes[node.id]
        val next = if (held != null && held == node) held else if (own.isEmpty()) node else node.withLists(own)
        fits(inserted.put(node.id, next) == null) { "id ${node.id} twice" }
        newParents[node.id] = parent
        return next
    }
    for (id in depths.keys.sortedByDescending { depths.getValue(it) }) {
        val old = nodes.getValue(id)
        val own = shellById[id] ?: old
        fits(sameKind(own, old)) { "node $id changes its kind" }
        val oldLists = old.childLists().toMap()
        val edits = listsById[id].orEmpty()
        val keys = own.childLists().map { it.first }
        fits(edits.keys.all { it in keys }) { "node $id lacks a list" }
        (oldLists.keys - keys.toSet()).forEach { gone -> oldLists.getValue(gone).forEach(::remove) }
        val next = own.withLists(
            keys.associateWith { key ->
                val children = oldLists[key].orEmpty()
                val edit = edits[key]
                val spliced = if (edit == null || edit.splices.isEmpty()) children else {
                    val result = ArrayList<DocumentNode>(children.size)
                    var at = 0
                    edit.splices.forEach { splice ->
                        fits(splice.at >= at && splice.remove >= 0 && splice.remove <= children.size - splice.at) { "splice" }
                        while (at < splice.at) result += children[at++]
                        repeat(splice.remove) { remove(children[at++]) }
                        splice.insert.forEach { result += insert(it, id) }
                    }
                    while (at < children.size) result += children[at++]
                    result
                }
                var copy: ArrayList<DocumentNode>? = null
                spliced.forEachIndexed { index, child ->
                    val update = changed[child.id]
                    if (update != null && child.id !in inserted) {
                        val into = copy ?: ArrayList(spliced).also { copy = it }
                        into[index] = update
                    }
                }
                edit?.places?.forEach { places ->
                    val count = places.x?.size ?: places.y?.size ?: 0
                    fits(places.y == null || places.y.size == count) { "x and y differ" }
                    fits(places.from >= 0 && count <= spliced.size - places.from) { "places past the end" }
                    val into = copy ?: ArrayList(spliced).also { copy = it }
                    repeat(count) { offset ->
                        val child = into[places.from + offset]
                        val x = places.x?.get(offset) ?: child.x
                        val y = places.y?.get(offset) ?: child.y
                        if (x != child.x || y != child.y) {
                            val moved = child.placedAt(x, y)
                            into[places.from + offset] = moved
                            if (child.id in inserted) inserted[child.id] = moved else changed[child.id] = moved
                        }
                    }
                }
                copy ?: spliced
            },
        )
        changed[id] = next
    }
    fits(depths.keys.none { it in removed }) { "a changed node is removed" }
    fits(inserted.keys.all { it in removed || it !in nodes }) { "an id is repeated" }
    val nextNodes = HashMap(nodes)
    removed.forEach { nextNodes.remove(it) }
    nextNodes.putAll(changed.filterKeys { it !in removed })
    nextNodes.putAll(inserted)
    val nextParents = if (removed.isEmpty() && inserted.isEmpty()) parents else HashMap(parents).also { map ->
        removed.forEach { map.remove(it) }
        map.putAll(newParents)
    }
    val losesVariants = removed.any { nodes[it] is DocumentNode.Switcher } || shells.any { shell ->
        shell is DocumentNode.Switcher && shell.variants.size < (nodes.getValue(shell.id) as DocumentNode.Switcher).variants.size
    }
    val clicking = if (losesVariants) nextNodes.values else shells + inserted.values
    clicking.forEach { node ->
        val click = (node as? DocumentNode.Text)?.click ?: (node as? DocumentNode.Box)?.click
        if (click is Click.Local) {
            fits(click.variant in ((nextNodes[click.switcher] as? DocumentNode.Switcher)?.variants?.indices ?: IntRange.EMPTY)) {
                "a local click has no variant"
            }
        }
    }
    return Patched(PatchIndex(root, nextNodes, nextParents), changed + inserted, removed - inserted.keys)
}

/** The consumer's indexes after a patch, without a walk of the document. Falls back to the reconciler otherwise. */
internal class PatchedHeld(val index: PatchIndex, val applied: AppliedDocument)

internal fun PatchedHeld.applyIncrementally(patch: ScreenPatch, density: Float, pending: Boolean): Triple<PatchedHeld, AppliedDocument?, Boolean> {
    val patched = index.apply(patch.nodes, patch.lists)
    val structural = patched.removed.isNotEmpty() || patch.lists.any { it.splices.isNotEmpty() }
    val next = applied.after(patched, density)
    val held = PatchedHeld(patched.index, next)
    val confirmed = if (!pending || next.askedIds.isEmpty()) next.takeIf { pending } else {
        val shells = next.askedIds.map { id -> (patched.index.nodes.getValue(id) as DocumentNode.Component).copy(measured = true).shell() }
        next.after(patched.index.apply(shells, emptyList()), density)
    }
    return Triple(held, confirmed, structural)
}

private fun AppliedDocument.after(patched: Patched, density: Float): AppliedDocument {
    ProbeSwitch.skipTreeCheck = true
    val document = ScreenDocument(root = patched.root)
    ProbeSwitch.skipTreeCheck = false
    val components = HashMap(componentsById)
    val scrolls = HashMap(scrollIndexes)
    val asked = LinkedHashSet(askedIds)
    patched.removed.forEach { components.remove(it); scrolls.remove(it); asked.remove(it) }
    val composeDensity = androidx.compose.ui.unit.Density(density)
    var measurableNow = true
    patched.changed.forEach { (id, node) ->
        if (!composeDensity.canMeasure(node)) measurableNow = false
        if (node is DocumentNode.Component) {
            components[id] = node
            if (node.measured) asked.remove(id) else asked.add(id)
        }
        if (node is DocumentNode.Scroll) scrolls[id] = ScrollIndex.of(node)
    }
    return AppliedDocument(
        document = document,
        nodesById = patched.index.nodes,
        componentsById = components,
        slotParents = slotParents,
        askedIds = asked.toList(),
        drawOrder = drawOrder,
        scrollIndexes = scrolls,
        measurable = MeasurableCheck(density, measurableNow),
    )
}
```

`PatchProbe.kt`:

```kotlin
package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.withEveryComponentMeasured
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertSame
import kotlinx.serialization.json.Json

private const val DENSITY = 3f
private val json = Json { }
private val codec = MessageCodec.json()
private val out = File(System.getProperty("java.io.tmpdir"), "patch-probe.txt")
private fun say(line: String) { println(line); out.appendText(line + "\n") }
private var sink = 0

private fun dp(px: Int) = px / DENSITY
private val style = TextStyleSpec(size = 16f, weight = 400, color = DocumentColor(0xFF000000u))

/** Like `rows-1000`: a flat list of text and ticker, two nodes a row, in one scroll. */
private fun rows(ids: List<Int>, suffix: (Int) -> String = { "" }, pendingRow: Int? = null, wider: Int = 0): ScreenDocument {
    val step = if (ids.size > 2_000) 27 else 69
    val children = ids.flatMapIndexed { at, row ->
        listOf(
            DocumentNode.Text(
                id = 1000 + row * 2, x = dp(48), y = dp(48 + at * step), width = dp(250 + row % 7 + wider), height = dp(57),
                text = "Row $row alpha${suffix(row)}", style = style,
            ),
            DocumentNode.Component(
                id = 1001 + row * 2, x = dp(322 + row % 7), y = dp(48 + at * step), width = dp(100), height = dp(49),
                maxWidth = dp(900 + wider), maxHeight = null, name = "Ticker",
                values = mapOf("count" to DataValue.WholeNumber(if (row == pendingRow) 999_999L else row.toLong())),
                measured = row != pendingRow,
            ),
        )
    }
    val scroll = DocumentNode.Scroll(
        id = 5, x = 0f, y = 0f, width = dp(1080), height = dp(2000), orientation = DocumentNode.Scroll.Orientation.Vertical,
        contentWidth = dp(1080), contentHeight = dp(96 + ids.size * step), children = children,
    )
    return ScreenDocument(DocumentNode.Box(id = 1, x = 0f, y = 0f, width = dp(1080), height = dp(2000), children = listOf(scroll)))
}

private fun time(block: () -> Any?): Double {
    val samples = ArrayList<Long>()
    val start = System.nanoTime()
    while (samples.size < 40 || (System.nanoTime() - start < 400_000_000L && samples.size < 3000)) {
        val from = System.nanoTime()
        sink += block().hashCodeOrZero()
        samples += System.nanoTime() - from
    }
    return samples.drop(samples.size / 2).sorted().let { it[it.size / 2] } / 1e6
}
private fun Any?.hashCodeOrZero() = if (this == null) 0 else System.identityHashCode(this)
private fun f(value: Double) = "%.3f".format(value)

class PatchProbe {
    private fun measure(label: String, base: ScreenDocument, next: ScreenDocument, pending: Boolean = false) {
        val wholeFrame = codec.encode(ProducerMessage.Screen("rows", 42, pending, null, next))
        val (shells, lists) = checkNotNull(diff(base, next, Int.MAX_VALUE))
        val patch = ScreenPatch(42, 41, pending, shells, lists)
        val patchFrame = json.encodeToString(ScreenPatch.serializer(), patch).encodeToByteArray()
        fun decodePatch(): ScreenPatch = json.decodeFromJsonElement(ScreenPatch.serializer(), json.parseToJsonElement(patchFrame.decodeToString()))
        val heldBase = DocumentReconciler.reconcile(null, base, DENSITY).applied
        val held = PatchedHeld(PatchIndex.of(heldBase.document), heldBase)
        assertEquals(next, held.applyIncrementally(decodePatch(), DENSITY, pending).first.applied.document)
        val received = (codec.decodeProducerMessage(wholeFrame) as ProducerMessage.Screen).content
        val decodeWhole = time { codec.decodeProducerMessage(wholeFrame) }
        val reconcile = time { DocumentReconciler.reconcile(heldBase, received, DENSITY, pending) }
        val decodeP = time { decodePatch() }
        val apply = time { held.applyIncrementally(patch, DENSITY, pending) }
        val applyThenReconcile = time {
            DocumentReconciler.reconcile(heldBase, ScreenDocument(held.index.apply(shells, lists).root), DENSITY, pending)
        }
        val copy = (codec.decodeProducerMessage(wholeFrame) as ProducerMessage.Screen).content
        val equal = time { copy == next }
        val diffing = time { diff(base, next, Int.MAX_VALUE) }
        val check = time { PatchIndex.of(base).apply(shells, lists).root == next.root }
        val encodeWhole = time { codec.encode(ProducerMessage.Screen("rows", 42, pending, null, next)) }
        val encodeP = time { json.encodeToString(ScreenPatch.serializer(), patch).encodeToByteArray() }
        say(
            "$label | ${wholeFrame.size} | ${patchFrame.size} | ${f(decodeWhole)} | ${f(reconcile)} | ${f(decodeP)} | ${f(apply)} | " +
                "${f(applyThenReconcile)} | ${f(equal)} | ${f(diffing)} | ${f(check)} | ${f(encodeWhole)} | ${f(encodeP)}",
        )
    }

    @Test
    fun timings() {
        val warm = rows((1..1000).toList())
        repeat(400) { DocumentReconciler.reconcile(null, warm, DENSITY); codec.decodeProducerMessage(codec.encode(ProducerMessage.Screen("r", 1, false, null, warm))) }
        say("case | whole B | patch B | decode whole | reconcile | decode patch | apply | apply+reconcile | equals | diff | self check | encode whole | encode patch")
        for (count in listOf(1_000, 10_000)) {
            val ids = (1..count).toList()
            val base = rows(ids)
            measure("$count one text", base, rows(ids, suffix = { if (it == 7) " 0042" else "" }))
            measure("$count row on top", base, rows(listOf(count + 1) + ids))
            measure("$count one ticker pending", base, rows(ids, pendingRow = 7), pending = true)
            if (count == 1_000) {
                for (percent in listOf(10, 25, 50, 75, 100)) {
                    measure("$count texts of $percent% rows", base, rows(ids, suffix = { if (it % 100 < percent) " 0042" else "" }))
                }
                measure("$count every node wider", base, rows(ids, wider = 9))
            }
        }
        val ids = (1..1000).toList()
        for ((name, next) in listOf(
            "one text" to rows(ids, suffix = { if (it == 7) " 0042" else "" }),
            "row on top (cut)" to rows(listOf(1001) + ids),
            "row 500 removed (cut)" to rows(ids - 500),
            "first row to the end (cut)" to rows(ids.drop(1) + 1),
        )) {
            val (shells, lists) = checkNotNull(diff(rows(ids), next, Int.MAX_VALUE))
            say("$name: " + json.encodeToString(ScreenPatch.serializer(), ScreenPatch(42, 41, false, shells, lists)).let { if (it.length > 1500) it.take(1200) + " ... " + it.takeLast(120) else it })
        }
    }

    /** Edits a random document at random: own fields, inserts, removes, moves, reorders, a new kind under an old id. */
    private class Editor(seed: Int) {
        val random = Random(seed)
        var nextId = 100_000
        fun edit(document: ScreenDocument) = ScreenDocument(node(document.root, root = true) as DocumentNode.Box)
        private fun node(node: DocumentNode, root: Boolean = false): DocumentNode {
            var next = node.withLists(node.childLists().associate { (key, children) -> key to list(children, key.variant != null) })
            if (!root && random.nextInt(8) == 0) next = next.placedAt(random.nextInt(40).toFloat(), if (next is DocumentNode.Switcher) next.y else random.nextInt(40).toFloat())
            if (random.nextInt(8) == 0) next = when (next) {
                is DocumentNode.Text -> next.copy(text = "edited ${random.nextInt()}", click = null)
                is DocumentNode.Component -> if (random.nextBoolean()) next.copy(measured = !next.measured) else next.copy(slots = if (random.nextBoolean()) emptyMap() else next.slots + ("extra" to SlotContent(1f, 1f, null, listOf(fresh()))))
                is DocumentNode.Scroll -> next.copy(contentHeight = next.contentHeight + 1f)
                is DocumentNode.Box -> next.copy(decoration = null, width = next.width + 1f)
                is DocumentNode.Switcher -> next.copy(selected = 1 - next.selected)
            }
            return if (!root && random.nextInt(40) == 0) fresh(next.id) else next
        }
        private fun fresh(id: Int = nextId++) = DocumentNode.Text(id, 0f, 0f, 10f, 10f, "new $id", style)
        private fun list(children: List<DocumentNode>, variant: Boolean): List<DocumentNode> {
            val next = children.map(::node).toMutableList()
            if (random.nextInt(5) == 0) next.add(random.nextInt(next.size + 1), fresh())
            if (next.isNotEmpty() && random.nextInt(6) == 0) next.removeAt(random.nextInt(next.size))
            if (random.nextInt(6) == 0) next.shuffle(random)
            return next
        }
    }

    @Test
    fun `a patch gives the whole document`() {
        var tried = 0
        var refusedToEdit = 0
        repeat(20_000) { seed ->
            val base = DocumentGenerator(seed).randomDocument()
            val next = try { Editor(seed).edit(base) } catch (_: IllegalArgumentException) { refusedToEdit++; return@repeat }
            val (shells, lists) = checkNotNull(diff(base, next, Int.MAX_VALUE))
            val patch = json.decodeFromString(ScreenPatch.serializer(), json.encodeToString(ScreenPatch.serializer(), ScreenPatch(2, 1, false, shells, lists)))
            val index = PatchIndex.of(base)
            val patched = index.apply(patch.nodes, patch.lists)
            assertEquals(next, ScreenDocument(patched.root), "seed $seed")
            val fresh = PatchIndex.of(next)
            assertEquals(fresh.nodes, patched.index.nodes, "seed $seed")
            assertEquals(fresh.parents, patched.index.parents, "seed $seed")
            val reconciled = DocumentReconciler.reconcile(DocumentReconciler.reconcile(null, base, 1f).applied, next, 1f).applied
            index.nodes.forEach { (id, node) -> if (reconciled.nodesById[id] == node) assertSame(node, patched.index.nodes[id], "seed $seed id $id") }
            tried++
        }
        say("random patches equal to the whole document: $tried, edits the document rules refused: $refusedToEdit")
    }

    /** Walks 40 edits in a row, always from the patched document. */
    @Test
    fun `patches on patches give the whole document`() {
        var steps = 0
        repeat(500) { seed ->
            var document = DocumentGenerator(seed).randomDocument()
            var index = PatchIndex.of(document)
            val editor = Editor(seed)
            repeat(40) {
                val next = try { editor.edit(document) } catch (_: IllegalArgumentException) { return@repeat }
                val (shells, lists) = checkNotNull(diff(document, next, Int.MAX_VALUE))
                index = index.apply(shells, lists).index
                assertEquals(next.root, index.nodes.getValue(index.root), "seed $seed")
                document = next
                steps++
            }
        }
        say("steps of patches on patches: $steps")
    }

    /** A patch applied to another document than its base: how often is the misfit noticed by structure alone? */
    @Test
    fun `a patch on the wrong base`() {
        var refused = 0; var equal = 0; var wrong = 0
        repeat(5_000) { seed ->
            val base = DocumentGenerator(seed).randomDocument()
            val editor = Editor(seed)
            val other = try { editor.edit(base) } catch (_: IllegalArgumentException) { return@repeat }
            val next = try { editor.edit(other) } catch (_: IllegalArgumentException) { return@repeat }
            val (shells, lists) = checkNotNull(diff(other, next, Int.MAX_VALUE))
            try {
                if (ScreenDocument(PatchIndex.of(base).apply(shells, lists).root) == next) equal++ else wrong++
            } catch (_: IllegalArgumentException) { refused++ }
        }
        say("wrong base: refused $refused, equal anyway $equal, wrong picture $wrong")
    }

    @Test
    fun `a confirmed pending patch`() {
        val ids = (1..50).toList()
        val base = rows(ids)
        val next = rows(ids, pendingRow = 7)
        val held = DocumentReconciler.reconcile(null, base, DENSITY).applied
        val (shells, lists) = checkNotNull(diff(base, next, Int.MAX_VALUE))
        val confirmed = PatchedHeld(PatchIndex.of(base), held).applyIncrementally(ScreenPatch(2, 1, true, shells, lists), DENSITY, true).second
        assertEquals(next.withEveryComponentMeasured(), confirmed?.document)
        say("the confirmed form made from the asked ids equals the one of core")
    }

    private fun drawOrderOf(root: DocumentNode): Map<Int, Int> {
        val order = LinkedHashMap<Int, Int>()
        val stack = ArrayDeque<DocumentNode>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            when (val node = stack.removeLast()) {
                is DocumentNode.Text -> Unit
                is DocumentNode.Box -> for (at in node.children.indices.reversed()) stack.addLast(node.children[at])
                is DocumentNode.Scroll -> for (at in node.children.indices.reversed()) stack.addLast(node.children[at])
                is DocumentNode.Switcher -> node.variants[node.selected].asReversed().forEach(stack::addLast)
                is DocumentNode.Component -> {
                    order[node.id] = order.size
                    node.slots.values.reversed().forEach { slot -> slot.nodes.asReversed().forEach(stack::addLast) }
                }
            }
        }
        return order
    }

    /** Three rounds of the figures the design leans on, and the light walk that numbers the components again. */
    @Test
    fun rounds() {
        repeat(3) { round ->
            val ids = (1..1000).toList()
            val base = rows(ids)
            val next = rows(listOf(1001) + ids)
            measure("round $round one text", base, rows(ids, suffix = { if (it == 7) " 0042" else "" }))
            measure("round $round row on top", base, next)
            measure("round $round one ticker pending", base, rows(ids, pendingRow = 7), pending = true)
            val applied = DocumentReconciler.reconcile(null, next, DENSITY).applied
            assertEquals(applied.drawOrder.toList(), drawOrderOf(next.root).toList())
            say("round $round draw order walk: ${f(time { drawOrderOf(next.root) })}")
            say("round $round copy of the id map: ${f(time { HashMap(applied.nodesById) })}")
        }
    }
}
```

## Appendix D: the node id probe

Ids are shown relative to the root's id.

```text
with key: box=0, a=3, b=4, c=5
with key [new, a, b, c]: box=0, new=6, a=3, b=4, c=5
with key [c, new, a]: box=0, c=5, new=6, a=3
with key [c, new, a, b]: box=0, c=5, new=6, a=3, b=7
without key: box=0, a=3, b=4, c=5
without key [new, a, b, c]: box=0, new=3, a=4, b=5, c=6
without key [c, new, a]: box=0, c=3, new=4, a=5
without key [c, new, a, b]: box=0, c=3, new=4, a=5, b=7
reusable content: box=0, a=2
reusable content [b]: box=0, b=3
movable content: box=0, box=3, moved=5, box=4
movable content [out]: box=0, box=4, moved=5
decoration comes: box=0, same=3
decoration comes [yes]: box=0, box=2, same=3
```

```kotlin
package dev.tonholo.ssrcompose.producer.internal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.ReusableContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

private fun DocumentNode.ids(): List<Pair<String, Int>> = when (this) {
    is DocumentNode.Text -> listOf(text to id)
    is DocumentNode.Box -> listOf("box" to id) + children.flatMap { it.ids() }
    else -> emptyList()
}

class NodeIdProbe {
    private fun run(label: String, rows: List<List<String>>, content: @androidx.compose.runtime.Composable (List<String>) -> Unit) = runTest {
        var shown by mutableStateOf(rows.first())
        testLiveScreen { content(shown) }.frames().test {
            var previous = awaitItem().sent().document.root.ids()
            val base = previous.first().second
            fun List<Pair<String, Int>>.short() = joinToString { "${it.first}=${it.second - base}" }
            println("IDS $label: ${previous.short()}")
            rows.drop(1).forEach { next ->
                shown = next
                previous = awaitItem().sent().document.root.ids()
                println("IDS $label $next: ${previous.short()}")
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun ids() {
        val steps = listOf(listOf("a", "b", "c"), listOf("new", "a", "b", "c"), listOf("c", "new", "a"), listOf("c", "new", "a", "b"))
        run("with key", steps) { rows -> Column { rows.forEach { row -> key(row) { ShownText(row) } } } }
        run("without key", steps) { rows -> Column { rows.forEach { row -> ShownText(row) } } }
        run("reusable content", listOf(listOf("a"), listOf("b"))) { rows -> ReusableContent(rows.first()) { ShownText(rows.first()) } }
        run("movable content", listOf(listOf("in"), listOf("out"))) { rows ->
            val movable = remember { movableContentOf { ShownText("moved") } }
            Column {
                if (rows.first() == "in") Box(Modifier.background(Color.Red)) { movable() }
                Box(Modifier.background(Color.Blue)) { if (rows.first() == "out") movable() }
            }
        }
        run("decoration comes", listOf(listOf("no"), listOf("yes"))) { rows ->
            Box(if (rows.first() == "yes") Modifier.background(Color.Red) else Modifier) { ShownText("same") }
        }
    }
}
```
