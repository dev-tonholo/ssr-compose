# Sending only what changed (#345, T143 and T144)

Details of [Sending only what changed](../research.md#sending-only-what-changed-t143-t144-345).

Built: `core` has `DocumentPatch`, `IndexedDocument` and the rules of a patch ([slice 1](#slice-1-a-patch-and-how-it-is-applied)), the consumer builds its indexes from a patch ([slice 2](#slice-2-the-devices-indexes)), `core` has the messages `ScreenPatch` and `PatchNotApplied`, the consumer applies a patch ([slice 3](#slice-3-the-messages-and-the-consumers-session)), the producer finds the changes ([slice 4](#slice-4-finding-the-changes)) and sends patches ([slice 5](#slice-5-the-producer-sends-patches)). The [phone run](../measurements.md#sc-017-to-sc-021-with-patches-on-the-moto-g6-382-and-383) of [slice 6](#slice-6-the-phone) meets SC-020, and not SC-017. The [phone run](../measurements.md#decoding-and-applying-a-patch-moto-g6-382) of slice 1 passed. The system-architect wrote the design on 2026-12-22. The owner approved its seven choices the same day. Facts about the code were checked on `main` at `9aaa610a`.

No slice starts before the [start condition](#start-condition) holds.

## Why

Every update sends the whole screen. On the reference phone, decoding a 1,000-row screen took 225.7 ms at the median, and [SC-020](../spec.md#success-criteria-mandatory) allows 50 ms for decoding and preparing. SC-020 says that the producer then sends only what changed.

The new message is `ScreenPatch`. It names the revision it starts from, the base, and carries two lists: the nodes whose own fields changed, and the child lists that changed. A patch starts only from the last revision the device answered with `shown = true`, in its confirmed form if it was pending. The device checks that it shows exactly that revision. If it does not, it answers `PatchNotApplied`, and the producer sends the same revision again as a whole `Screen`. Until then the user keeps seeing the last correct screen.

The base revision must be checked. On 3,877 random patches put on a wrong document on a desktop, the structure alone refused 1,007, gave the right picture by chance 656 times and a wrong one 2,214 times.

SC-020 is about an update that changes one row of a 1,000-row screen, at the median and at the 95th percentile. A row added on top is measured in the same run and reported next to it. It does not decide the result. SC-017 already speaks of one changed row. The cost is that a row added on top may stay over 50 ms, off the main thread.

## Boundaries

| Module and package | Owns | Must not know |
|---|---|---|
| `core`, `document` | What a patch is, how it changes a document, which patches do not fit, and the document rules after it. One function applies a patch, and both sides call it. | Sessions, revisions, codecs, who made the patch |
| `core`, `message` | `ScreenPatch` and `PatchNotApplied`, their form in the codecs, and the [size rule](#the-size-rule) | How a patch is made |
| `producer`, `internal/session` | What the device shows, how changes are found, patch or whole screen, the answer to `PatchNotApplied` | How the device applies it |
| `producer`, scene and measuring | Nothing new. It still gives one whole document per revision. | Patches |
| `consumer`, `internal/session` | Whether the base is the shown revision, whether the patch keeps the size rule, and what to answer | How indexes are built |
| `consumer`, `internal/document` | The device's indexes after a patch | Sessions and messages |

Finding the changes is in `producer`, not in `core`. The contract says what a patch means, not how a producer finds one, so a better way later is not a contract change.

## The two messages

The patch is part of contract version 1, before the first release. No version is released, so the contract can change in place ([ADR 0019](../../../docs/adr/0019-contract-version-1-carries-the-document.md)), and nothing is negotiated. The cost is that the release waits for SC-017 and SC-019, which come before the patch. A development build of the consumer from before the patch ends the conversation at the first one, with "answer unreadable". A producer may always send a whole `Screen`.

### `ScreenPatch`, producer to consumer

| Field | Meaning |
|---|---|
| `revision` | The new revision. It rises like that of a `Screen`. |
| `base` | The revision the patch starts from. |
| `pending` | As in `Screen`, for the document that results. |
| `nodes` | Nodes of the base whose own fields changed. Each is a normal `DocumentNode` with every child list empty: `children` left out, each variant an empty list, each slot with its `width`, `height` and `space` and no `nodes`. The slots after the patch are in the order written here. The node's new child lists are those of the base, or empty for a slot or a variant the base does not have, changed by `lists`. |
| `lists` | The child lists that changed, each at most once. |

One entry of `lists`:

| Field | Meaning |
|---|---|
| `parent` | The node whose list it is |
| `slot` or `variant` | Which list, for a component or a switcher. Absent for a box or a scroll. |
| `splices` | Pieces cut out and put in, in rising order. Each has `at` (a position in the list of the base), `remove` (how many nodes to take out, 0 by default) and `insert` (whole subtrees, empty by default). |
| `places` | Runs of children that only moved. Each has `from` (a position in the new list) and `x`, `y` or both: one number per child from there on. An absent axis stays. |

A patch has no `screen` and no `fontVersion`. Revisions are unique in a session, so `base` already names the screen. A change of the font version is sent as a whole `Screen`.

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

/** The bytes of the frames a document was built from: its whole `Screen`, and each `ScreenPatch` put on it since. */
public data class BuiltBytes(val screen: Long, val patches: Long = 0) {
    public val total: Long get() = screen + patches
    public val isWithinLimit: Boolean // total is at most 8 MiB, or twice screen when that is more
    public fun plusPatch(frameBytes: Int): BuiltBytes
}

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

All of these carry `InternalSsrComposeApi`. On the wire, `nodes` and `lists` sit at the same level as `revision`. `changesOrder` is true when a component was added, removed or put in another place among the others, or when a switcher's `selected`, its variants, a component's slots or their order changed.

`ScreenDocument` checks its whole tree each time one is made, and `patched` cannot use that. So `core` gets one internal way to make a `ScreenDocument` whose rules it already checked from the changes. Nothing outside `core` can call it.

### `PatchNotApplied`, consumer to producer

`revision` is the revision of a `ScreenPatch` the device could not put on what it shows. It is not an acknowledgement, and the window of rule 14 stays full. The producer sends the document of that revision once more, as a whole `Screen` with the same `revision`, and the device handles it as any `Screen`.

It is a new message and not a new meaning of `ScreenApplied(shown = false)`, which already has two: a size that differs, and a problem. The acknowledgement keeps one job, and the window rule stays as it is.

The whole `Screen` keeps the revision of the patch. The device never held that revision, and the reports of components that name it stay right. A new revision would need the scene to read and number the screen again, and `LiveScreen`, `ReportApplier` and `FrameNumbering` would have to know about patches.

No public event tells the server developer about a refused patch, for now. It is normal after a problem, and an event is public API and so a change of its own. The cost is that a fault in the library shows only in a test or a measurement.

### Example 1: one text of a 1,000-row screen

Revision 42 changes the text of row 7. The other 2,001 nodes are not in the message.

```json
{"type":"ScreenPatch","revision":42,"base":41,"pending":false,"nodes":[{"type":"Text","id":1014,"x":16.0,"y":154.0,"width":83.333336,"height":19.0,"text":"Row 7 alpha 0042","style":{"size":16.0,"weight":400,"color":"#FF000000"}}]}
```

### Example 2: one row at the top of a 1,000-row screen

A row is a text and a component. The scroll gets a new content height, the row goes in at position 0, and the 2,000 nodes after it move down. Most of the 2,000 numbers are cut here. In a real session the new component has no report yet, so it carries `"measured":false` and the patch says `"pending":true`.

```json
{"type":"ScreenPatch","revision":42,"base":41,"pending":false,
 "nodes":[{"type":"Scroll","id":5,"x":0.0,"y":0.0,"width":360.0,"height":666.6667,"orientation":"Vertical","contentWidth":360.0,"contentHeight":23055.0}],
 "lists":[{"parent":5,
  "splices":[{"at":0,"insert":[
   {"type":"Text","id":3002,"x":16.0,"y":16.0,"width":83.333336,"height":19.0,"text":"Row 1001 alpha","style":{"size":16.0,"weight":400,"color":"#FF000000"}},
   {"type":"Component","id":3003,"x":107.333336,"y":16.0,"width":33.333332,"height":16.333334,"maxWidth":300.0,"maxHeight":null,"name":"Ticker","values":{"count":{"type":"WholeNumber","value":1001}}}]}],
  "places":[{"from":2,"y":[39.0,39.0,62.0,62.0,...,23016.0,23016.0]}]}]}
```

## What counts as one change

| Real case | How it is sent |
|---|---|
| A text, a color, a value or a size of a node changes | The node in `nodes` |
| `measured` changes, or a slot gets a size or a space | The component in `nodes`, without its slot nodes |
| Two slots change places | The component in `nodes`, with its slots in the new order. The order says which component comes first when a problem is named. As today, nothing is sent when only the order changed. |
| A slot or a variant with nodes is added | The component or the switcher in `nodes`, and an entry in `lists` that inserts at 0 of the new, empty list |
| A slot or a variant is removed | The component or the switcher in `nodes`, without it. `lists` has no entry for it. |
| A node is added | A splice with `insert` |
| A node is removed | A splice with `remove` |
| A node changes its kind and keeps its id | A splice that removes it and inserts the new one |
| A row goes to the top or the end of its list | Two splices: one removes it, one inserts it whole. The device keeps its object when it is equal and has its slots in the same order, and Compose keeps its state, because the id is the same. |
| A node goes to another parent | As above, in two lists. The device keeps its object, but its components start with new state, because the consumer keys a component inside its parent. A whole `Screen` does the same today. |
| The rows below a change move | `places` |
| A whole region changes | Each changed node on its own. When that is most of the screen, the whole `Screen`. |

An empty slot list in `nodes` means "as in the base":

```json
{"type":"ScreenPatch","revision":8,"base":7,"pending":true,"nodes":[{"type":"Component","id":9,"x":16.0,"y":16.0,"width":379.4,"height":160.0,"maxWidth":379.4,"maxHeight":811.4,"name":"Section","values":{"title":{"type":"Text","value":"Tomorrow"}},"slots":{"content":{"width":347.4,"height":20.0,"space":{"maxWidth":347.4,"maxHeight":null},"nodes":[]}},"measured":false}]}
```

### Node ids

Ids are Compose's semantics ids. A probe on the real producer showed:

- An id stays when the node only changes, moves in its list, or moves to another parent inside `movableContentOf`.
- An id changes when Compose makes the node again: it left the screen and came back, or `ReusableContent` got a new key.
- Without `key(...)`, ids belong to positions. After one row is added on top, each old id shows the text of the row before it, and the new id is at the end. The patch is then large, and the producer sends the whole screen.

Ids come from one 32-bit counter of the whole process that only goes up. An id can come back only after 4,294,967,296 more nodes. That has no effect on the picture, because an id is only looked up in the base that the patch names.

Rows in a plain `Column` or `Row` have no box of their own, so each row is several nodes in the scroll, and `places` carries one number for each.

## Data flow

### Producer

1. The scene gives a frame, as today: a whole document, a revision and `pending`.
2. The session asks its `HeldDocument` (new) for the base. None: go to step 6.
3. It compares the base with the new document. When the patch would write more than half of the nodes, it stops there and goes to step 6.
4. It applies the patch to the base with the function of `core`, and compares the result with the new document, with the names of the slots in order for each component. Not equal, or an exception: step 6.
5. It encodes the patch, and adds the length of the frame to the bytes of the base. It sends the patch when the sum keeps the [size rule](#the-size-rule) and the frame keeps the nesting limit. Else step 6.
6. It encodes and sends the whole `Screen`, as today, with today's refusals. The bytes of that document are the length of this frame.

The producer checks every patch before it sends it, so a fault in finding changes is never shown. The check costs under 1 ms per update at 1,000 rows on a desktop, which is less than the encoding it saves.

All of this runs in the session's context, where encoding runs today, and never on the scene thread, which serves every screen of the process ([ADR 0021](../../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)). `LiveScreen`, `ReportApplier` and `FrameNumbering` do not change.

When the answer comes:

- `ScreenApplied(shown = true)`: the sent document becomes the base, in its confirmed form if it was pending.
- `ScreenApplied(shown = false)`: the base does not change. It is still the last shown one.
- `PatchNotApplied`, the first time for the unacknowledged patch: there is no base, and the same document goes out as a whole `Screen` with the same revision. If the connection is still sending, this waits for it.
- `OpenScreen`, a refused or closed screen: there is no base.

`ScreenApplied` goes on to the scene as today. `PatchNotApplied` does not. The scene sees one frame that took longer.

To find the changes, walk both trees together from the root. Nodes are pairs when they have the same id and kind in the same list.

1. Own fields: compare the two nodes with empty child lists. When they differ, move the old one to the new `x` and `y` and compare again. Equal now means "only moved". Else the node goes to `nodes`. Comparing the data classes means that a new field cannot be forgotten. It ignores the order of the slots, which is the order of a map, so the names of the slots are also compared in order.
2. Child lists: skip the common start and the common end. In the middle, keep the longest run that is in the same order on both sides. In all three, two children match when they have the same id and the same kind. What is left on the old side is removed, and on the new side inserted.
3. Runs of kept children that only moved become `places`.
4. Go on with each kept pair.

The walk costs one visit per node, and the middle of a list costs k log k for k children in it.

#### What the producer holds more

Today a session keeps the document it sent last. `HeldDocument` adds the base with its two maps, which have one entry per node, and at times a second document:

- While an update waits for its answer, the base and the sent document are both there.
- After `shown = false` both stay until a later update is shown. A screen whose updates are declined again and again holds two all that time.
- After `shown = true` the sent document becomes the base, and the old base goes away.

On a 50-row screen that costs at most 60 KB of heap per session ([the measurement](../measurements.md#memory-per-session-with-patches-382)), and a session stays under the budget of [2,867 KB](R20-waking-and-fonts.md) that comes from SC-011.

### Consumer

1. Decode in the decoding context, and keep the length of the frame next to the message. A message that breaks a rule that needs no base is unreadable, as today.
2. Wait until the frame before is done, as today (rule 13).
3. On the main thread, look at the shown state. It must show a document with revision `base`. A document held aside does not matter: it was not shown, and the new one takes its place. The bytes of the shown document plus the length of this frame must keep the [size rule](#the-size-rule). If one of the two does not hold, queue `PatchNotApplied` and take the next frame. Nothing else changes: no answer count, no state, no waiting frame.
4. In the decoding context, apply the patch to the indexes of the shown document, and make the confirmed form when the patch is pending. `PatchDoesNotFitException` leads to the answer of step 3.
5. On the main thread, check that the same document is still shown, as `ConsumerSession.decode` does today with the held one. If it is not, answer `PatchNotApplied`.
6. Hold it aside or show it, as today, with the sum of step 3 as its bytes.

The changes of a document held aside are easy to get wrong. `SessionDocuments` keeps them in `pendingChanges`, and both `holdAside` and `replace` add them to the changes of the next document. That is right for a whole `Screen`, which is compared with the document aside. A patch counts its changes from the shown document, so neither function may add them for a patch. Else a component that only the declined document had left out would lose its state.

One part is still needed: a component that only a declined document had must be forgotten. So the left component ids of a patch are its own, the ones in `pendingChanges` and the component ids of the document aside, without each id that is a component in the new document.

When a patch does not fit, the user sees the last correct screen for one round trip and one whole decode longer. A problem on screen stays that much longer, and its retry button goes on working.

#### While `PatchNotApplied` waits

`ReportQueue` holds at most one waiting `PatchNotApplied`. It goes out before the waiting reports and the acknowledgement, outside the limit of 20 messages per second. It gets no number in `QueueProgress`, so `awaitSent` does not wait for it. The producer sends nothing for the screen until it arrives, so it may be dropped only when something else opens the window.

| What happens while it waits | The waiting message | Reason |
|---|---|---|
| A problem replaces the shown screen: a mismatch or `ScreenUnavailable` (`clearKeepingAcknowledgement`) | Stays | After a mismatch, nothing else opens the window. After `ScreenUnavailable` the producer ignores it. |
| The waiting reports are dropped because their revision is not current (`dropWaiting`) | Stays | It is not a report |
| The user retries (`replace` with `Connecting`, then `clear`) | Dropped | `OpenScreen` follows and starts an empty window. A patch refused after the retry queues a new one, and the producer ignores it when `OpenScreen` came first. |
| The conversation ends or a new one starts (`replace`, then `clear`) | Dropped | The new session knows nothing of that revision |
| A new document is shown or held aside (`clear`) | Dropped | The producer sends one only after it got the message, or after a new `OpenScreen` |
| Another patch is refused | The newer one takes its place | Only a producer that breaks rule 14 sends one |

## When the whole screen is sent

| Rule | Reason |
|---|---|
| No base: the first frame after `OpenScreen`, or after `PatchNotApplied` | There is nothing to start from |
| The font version differs from the base's | Every text can differ, and the patch then needs no `fontVersion` field. Until T128 no frame has a font version, so this never happens. |
| The patch would write more than half of the document's nodes | See below |
| The last whole `Screen` the base was built from and every patch since, this one included, are over the [size rule](#the-size-rule) | Both sides must bound the document without encoding it whole |
| The patch frame is nested deeper than 128 levels | The codec would refuse it. An inserted subtree near the root is up to 2 levels deeper in a patch. |
| The check before sending fails | It is a fault in the library. The user must not see it. |

A node is written when it is in `nodes` or inside an `insert`. A node that is only in `places` is not. The limit is half the count of nodes in the new document. The half is a named constant of the producer, not on the wire. On a desktop, a patch that writes half of all nodes took about 2.7 ms to decode and apply, against 6.2 ms for the whole screen in the same run. A patch that writes every node took 8.1 ms against 5.0 ms. The count is known while the changes are found, so a hopeless patch stops early and nothing is encoded twice.

There is no rule for a resize. A resize that changes the width of most nodes goes over the half by itself, and so does a new density. A resize that only moves nodes gives a small patch, which is right.

## What the device holds

The producer never relies on its base alone, because the device can lose it later.

| Case | What the device holds | What the producer does next |
|---|---|---|
| `shown = true`, not pending | That revision as it was sent. After the round limit it can still have `measured = false`. | Patch from it, as sent |
| `shown = true`, pending | That revision in its confirmed form | Patch from the confirmed form |
| `shown = true` that the producer cannot match | The confirmed form. `FrameNumbering` holds another form. | Patch from the confirmed form. `HeldDocument` keeps its own base from the acknowledgement and never reads the last frame of `FrameNumbering`. |
| The same, with a device change in between | The confirmed form | The same. The scene ignores that acknowledgement, the session does not. |
| `shown = false`, a size differs | The last shown revision on screen, and the declined one aside | Patch from the last shown revision |
| `shown = false`, a problem replaced it | Nothing | Patch from the last shown revision. The device answers `PatchNotApplied`, and the whole screen follows. |
| Shown and acknowledged, then a problem (a binding fails later) | Nothing. No message says so. | The same as the row above |
| No answer yet | Not known | Nothing. The window is full. |
| Retry (`OpenScreen` again) | Nothing | Whole screen. A patch of the old opening that is still on its way finds no base. Its `PatchNotApplied` is ignored when `OpenScreen` came first. Else the whole screen that follows answers the retry. |
| Reconnect | Nothing | A new session has no base |
| `ScreenUnavailable`, a problem in the catalog | Nothing, and the producer closed the screen | Whole screen after the next `OpenScreen` |
| The device cannot decode a message | Nothing, the conversation is over (rule 10) | Nothing |
| The producer refuses a message of the device | As before that message. A lost `ScreenApplied` keeps the window full, as today. | Nothing, as today |

A patch never starts from a revision answered with `shown = false`. Rule 3f answers that way when a document did not match, and the device then holds it. Rule 13 answers that way when a problem replaced a document, and the device then holds nothing. The producer cannot tell them apart. It starts from the revision before, which the device still shows in the first case, and the device's own check finds the second. So an update that changes a size stays small: the next patch holds both the new value and the new size.

A patch can carry a pending document, which is the common case on a screen with an app component that changes. It can start from a document that was pending and is confirmed, and then starts from the confirmed form. The device shows a confirmed document once its report is queued (rule 3f), and the base still follows the acknowledgement.

### The device's indexes

`AppliedDocument` gets the `IndexedDocument` in place of `nodesById`. These indexes are built even when slice 1 is fast on the phone. With today's reconciler, a pending update keeps about 32 ms of work at the median off the main thread, worked out from phone figures, before any garbage collection.

| Part | After a patch |
|---|---|
| Changed nodes | New objects for the changed nodes and for each parent up to the root. Every other object stays the same one. The exception is an inserted subtree that is not equal to the held one: all its nodes are new objects. An inserted subtree becomes the held object when it equals the held one with its id and every component in it has its slots in the same order. Equal nodes alone are not enough, since they compare the slots as a map. |
| `nodesById`, `parentsById` | A copy of the map with the changes put in. The copy visits every entry but no node. |
| `componentsById`, `askedIds` | Changed entries only |
| `scrollIndexes` | An unchanged scroll that stays outside slots keeps its index object. For every scroll in an inserted subtree the entry is worked out again, also when the subtree becomes the held object: only a scroll outside slots has one, so it goes away when the scroll moves into a slot and is built when the scroll moves out. |
| `slotParents` | Worked out again for every component in an inserted subtree, from its new parents, also when the subtree becomes the held object. The entry goes away for a component that left or that is in no slot any more. |
| `drawOrder` | Kept when `changesOrder` is false. Else numbered again in one light walk that only counts components. |
| `measurable` | Changed nodes only, as today. After a change of the density every node is checked once, also as today. |
| Confirmed form | The same apply once more, with a `nodes` entry with `measured = true` for each asked component |
| `DocumentChanges` | From `changedNodes` and `leftIds` |

The child list that holds a change is still copied, 2,000 references in example 2, and so are the maps. On a desktop, the copy of one map of 2,000 entries took 0.02 to 0.03 ms and the light walk 0.05 ms. A patch does not change the main thread's work, so SC-017 gains nothing from it.

After a patch, the device visits the changed and inserted nodes, their parents up to the root, and the children of each list or scroll that changed. No code visits every node, except two walks: the one that numbers the components again, and the one that checks all clicks when a switcher or a variant left. The check after a change of the density is the only other one, and it does not come from the patch.

The order of `askedIds` has no meaning, so it may differ from the order the reconciler gives.

The document rules after a patch:

| Rule | How it is checked |
|---|---|
| Sizes, positions, text sizes, counts of variants, minimum and maximum | By the constructors of the nodes, for each new object |
| Largest size of a switcher | The switcher is on the way up from a changed child, so its constructor runs again |
| Unique ids | An inserted id is new, or the patch removed it, and no id is inserted twice |
| A `Local` click has its switcher and variant | Checked for changed and inserted nodes. When a switcher or a variant left, all clicks are checked in one walk. |
| The nesting limit | The depth of the place, counted from the root, plus the depth of what goes there: an inserted subtree, or the own fields of a node in `nodes`, since a component's values can hold lists in lists. It counts the levels that the whole `Screen` would have. |
| The root is a box | A patch cannot replace the root |

A patch does not fit in each of these cases, and the device answers `PatchNotApplied`:

- the base is not shown
- a node is not in the base
- a list is neither in the base nor added by its node in `nodes`, or its node in `nodes` takes it away
- a node in `nodes` has another kind than in the base
- a position of a splice or of `places` is past the end of its list
- the patch also removes a changed node, or the parent of a changed list
- the result breaks a rule of the table above or the [size rule](#the-size-rule)

`IndexedDocument.patched` throws only `PatchDoesNotFitException`. It turns the `IllegalArgumentException` of a node's constructor into one.

A patch that gives a document Compose cannot measure does fit. The device treats that document like such a whole `Screen` today: it holds or shows it with a false `measurable`, `SsrScreen` draws nothing of it and calls `reportUnreadable`, and the conversation ends with `ScreenProblem.AnswerUnreadable` (rule 10). `PatchNotApplied` would only bring the same document whole, with the same end one round trip later.

## Limits

| Limit | Value | Checked |
|---|---|---|
| Size of a patch frame | `documentBytes` of the producer, 8 MiB by default | Producer, before sending |
| Size of the document that patches build | The [size rule](#the-size-rule) | Both. The producer sends the whole screen instead. The device answers `PatchNotApplied`. |
| Nesting of the patch frame | 128 levels | Producer, before sending, and decoder |
| Nesting of the document after it, as a whole `Screen` | 128 levels | Both, when the patch is applied |
| Components and slots | 10,000 each, as today | Producer, on the whole read |
| `lists` | One entry per child list, with a splice or a run in it, and not both a `slot` and a `variant` | Decoder |
| `nodes` | One entry per node, child lists empty | Decoder |
| `splices` | Each starts at or after the end of the one before, `at` and `remove` not negative, something removed or inserted | Decoder |
| `places` | `from` not negative, `x` or `y` given, not empty, the same length when both are, each number a valid position, in rising order, no overlap | Decoder |

A message that breaks a rule marked "Decoder" is unreadable (rule 10). These checks are in the constructors of `DocumentPatch`, `ChildListPatch`, `Splice` and `Places`. A patch with no `nodes` and no `lists` is valid: the new revision then shows the document of the base. Runs of `places` in one entry are in rising order and do not overlap, as `splices` do, so each child gets a position once at most.

### The size rule

The bytes of a document are the lengths of the frames it was built from: its last whole `Screen` and every patch put on it since. A patch may be used only when the bytes of the document it gives are at most 8 MiB, or twice that `Screen` if that is more. On the producer they are also at most `documentBytes`.

Whatever a patch adds to a document is in the bytes of that patch. So the bytes are never below the size of the document as a whole `Screen`, and nobody has to encode it to know. After many patches one whole screen goes out: after about 35,000 patches of 230 bytes, or about 500 of 15.7 KB.

Each side keeps the bytes with the document they belong to, as a `BuiltBytes`:

- On the device, `SessionState.Showing` and `PendingDocument` each hold one. `SessionDocuments.confirm` copies it from the pending document to the shown one.
- On the producer, `HeldDocument` holds one for the base and one for the document it sent last.

There is no sum for the whole session. Such a sum would go wrong when a small whole `Screen` is declined: it would start again from that small frame, while the shown document and the next patch stay large.

| What happens | On the device | On the producer |
|---|---|---|
| A whole `Screen` | The new document starts with the length of that frame | The same, for the sent document |
| A patch | The new document has the bytes of the shown one plus this frame | The sent document has the bytes of the base plus this frame |
| `shown = true` | The shown document has its bytes, also in its confirmed form | The sent document becomes the base, with its bytes |
| `shown = false`, a size differs | The bytes aside go away with the document aside when the next one arrives. The shown document keeps its own. | The bytes of the sent document go away. The base keeps its own. |
| `PatchNotApplied` | The refused frame counts for nothing. The whole `Screen` then starts from its own length. | The base goes away with its bytes. The same. |
| A problem | The shown document goes away with its bytes | Nothing yet. The next patch is answered with `PatchNotApplied`. |
| `OpenScreen`, a new session | As above, no document and no bytes | The base goes away with its bytes |

Both sides add up the same frames for the same document, so the device never refuses a patch of a correct producer for its size. A patch starts only from a revision that both sides hold.

Today the device throws the length away. `ConsumerSession.Conversation.receive` gets the frame as a `ByteArray`, and `decodeProducerMessageOrNull` gives back only the message. The `ByteArray` is what the producer gave to `Connection.send`, so `frame.size` is the same number on both sides.

### A hostile producer

| Attempt | What happens |
|---|---|
| Many entries for one list, to copy it many times | Refused by the decoder. Each list is copied once at most, so the work is bounded by the document plus the frame. |
| A changed node very deep, many times | Each parent is built again once |
| Repeated ids, a loop, a node under itself | Inserted parts are trees by their form. A repeated id does not fit. |
| Growing the document with small patches | The size rule. A whole `Screen` that is not shown does not start the count again. |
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

Of the [security rules](../../../.ai/rules/security.md), these hold here: the device checks each patch before it shows the result (rule 3), a session reaches only its own documents (rule 5), and `PatchNotApplied` is untrusted and sizes nothing, with the care that rule 7 asks for handshake values.

## Invariants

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
| 9 | After each answer both sides hold equal documents | Slice 5 test 8 |
| 10 | Both sides count the same bytes for a document | Slice 3 tests 14 to 16, slice 5 tests 10, 12 and 15 |

## Figures

A row on top is the risky case: it moves every row after it. The desktop figures come from a throwaway prototype on 4 cores and OpenJDK 25. They move by a factor of up to 2 between runs, so read them as sizes. The prototype skipped the tree check, did not number the components again, did not count nesting and did not add up bytes.

### Measured on the phone

The reference device is a Moto G6, release build. Details are in [measurements.md](../measurements.md).

| Figure | Value | Run |
|---|---|---|
| Decode of the whole screen, median | 225.7 ms | [SC-020 checkpoint](../measurements.md#sc-020-release-checkpoint-moto-g6), `683103dd` |
| Reconcile, median | 20.6 ms | The same run, before T149 |
| Decode and reconcile together, median | 246.5 ms, 117 of 117 updates over 50 ms | The same run |
| Frame of a 1,000-row screen | 354,341 to 356,345 bytes | The same run |
| Update that a garbage collection overlaps, median | 293.1 ms against 251.4 ms without one | The same run, traced legs |
| Confirmed form on the decoding thread, median and 95th percentile | 11.0 and 17.9 ms | [T149](../measurements.md#t149-confirmed-form-off-the-main-thread-moto-g6-459), `rows-1000` |

The SC-020 checkpoint ran on `rows-1000`, which changes the ticker above the rows and no row. It is also older than T149 and than a later change of the JSON decoder (`2107c848`). Adding the confirmed form gives about 257 ms for a pending update of `rows-1000`. That sum is worked out, not measured.

[The run of 2026-12-24](../measurements.md#decoding-and-preparing-sc-020) replaces these figures for the screens as they are today, with CBOR and R8. The whole screen still takes more than twice the limit, so the design stays as it is.

### Measured on a desktop

Frame sizes, in bytes: the whole screen is 352,288, a patch of one text 209, a pending ticker 267, and a row on top 15,692. The first two patches are counted without the `type` field, which adds 21, and the last one with it.

The device's side, lowest and highest median of five runs, in ms:

| 1,000 rows | Decode whole | Reconcile | Decode patch | Apply patch, new indexes | Apply patch, then today's reconciler |
|---|---|---|---|---|---|
| One text | 3.8 to 5.7 | 0.35 to 0.66 | 0.002 to 0.003 | 0.09 to 0.15 | 0.37 to 0.54 |
| Row on top | 3.7 to 6.2 | 0.41 to 0.56 | 0.23 to 0.30 | 0.47 to 0.96 | 1.1 to 1.4 |
| One pending ticker, with its confirmed form | 3.7 to 6.3 | 0.62 to 1.05 | 0.002 to 0.003 | 0.14 to 0.26 | 0.74 to 1.05 |

The producer's side, in ms:

| Step | 1,000 rows, one text | 1,000 rows, row on top | 10,000 rows, one text | 10,000 rows, row on top |
|---|---|---|---|---|
| Find the changes | 0.11 to 0.28 | 0.18 to 0.33 | 1.6 | 2.3 |
| Apply and compare (the check) | 0.19 to 0.31 | 0.48 to 0.74 | 3.3 | 9.1 |
| Encode the patch | 0.002 | 0.08 to 0.13 | 0.001 | 1.3 |
| For comparison, encode the whole screen | 1.2 to 2.2 | 1.1 to 2.0 | 18.8 | 18.7 |

The 10,000-row figures use rows of 9 dp, because 10,000 rows of 23 dp go past the limit of 100,000 dp for a position. A patch does nothing for the rest of the server's CPU time per update, which [#345](https://github.com/dev-tonholo/ssr-compose/issues/345) is also about. It adds to the memory per session ([What the producer holds more](#what-the-producer-holds-more)).

### Worked out for the phone

Each value is the desktop ratio of a step within one run, times the phone's figure for the whole screen. It shows a size, not a result. All are in ms.

| Step | Today | One text | One pending ticker | Row on top |
|---|---|---|---|---|
| Decode | 226 | under 1 | under 1 | 8 to 17 |
| Apply and index | 21 | 4 to 7 | 4 to 13, confirmed form included | 20 to 44 |
| Number the components again | in the step above | none | none | about 2 |
| Confirmed form | 11 when pending | none | in the step above | a second apply, not measured |
| Sum | 247, or 257 when pending | 4 to 8 | 4 to 14 | 33 to 63 |

With a patch but today's reconciler, a pending ticker would take 31 to 49 ms at the median, which leaves no room for the slow updates.

The [phone run](../measurements.md#decoding-and-preparing-with-patches-sc-020) has the time of a row on top. To make it faster, look first at the 2,000 numbers in `places`. That is a guess: the run does not split the time of applying a patch.

## Slices

Each slice is one pull request of at most 1,200 changed lines, tests included, except slices 3 and 5, which are two each. Slice 3 is expected to take 1,100 to 1,400 lines and slice 5 1,000 to 1,400. The consumer comes before the producer, so `main` never has a server that sends what the app does not know. Every test is written first, and the pull request shows its red run and the break that turns it red. `<core>`, `<consumer>` and `<producer>` are the paths of [tasks.md](../tasks.md). Slices 1, 4 and 5 are T143, slices 2 and 3 are T144, and slice 6 is part of T145.

| Slice | Holds | Needs |
|---|---|---|
| 1 | A patch in `core`, and the phone's answer to the riskiest claim | The [start condition](#start-condition) |
| 2 | The device's indexes after a patch | 1, and its phone result |
| 3 | The two messages, and the consumer side of the session | 2 |
| 4 | Finding the changes | 1 |
| 5 | The producer side of the session. Patches are sent from here on. | 3 and 4 |
| 6 | The acceptance on the phone, no code | 5 |

### Slice 1: a patch and how it is applied

Files: new `<core>/document/DocumentPatch.kt`, `IndexedDocument.kt`, `PatchedDocument.kt`, `PatchDoesNotFitException.kt`, `internal/PatchChecks.kt`, `internal/PatchApplication.kt` and `internal/NodeNesting.kt`. Changed: `<core>/document/ScreenDocument.kt` (a document whose rules `core` already checked). `DocumentPatch`, `ChildListPatch`, `Splice` and `Places` are serializable, as `DocumentNode` is, and their constructors hold the checks marked "Decoder" in [Limits](#limits). Tests: `DocumentPatchTest`, `IndexedDocumentTest` and `PatchLimitsTest` in `core/src/commonTest`. The random documents and random changes are `RandomDocuments` in `core-testing`, which the tests of `consumer` and `producer` share. `core` does not depend on `core-testing`, so the two tests of a patch that need them are in `RandomPatchTest` there.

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
| 11. `given a slot and a variant the base has not, when lists fills them, then their nodes are there` | Look up each list in the base only |
| 12. `given a slot and a variant that nodes takes away, when lists names them, then the patch does not fit` | Look up a list in the base also when `nodes` has its node |
| 13. `given a moved subtree with two slots swapped in it, when applied, then the slots are in the new order` | Reuse the held object when the nodes are equal |
| 14. `given a component deep in the tree, when nodes alone gives it a value one level too deep, then the patch does not fit` | Check inserted subtrees only |

Test 14 has no splice. It also gives the component a value that ends on level 128, which fits, and the codec reads the result whole.

`PatchLimitsTest` has one case for each way in which a patch [does not fit](#the-devices-indexes) inside `core`, and one for each check marked "Decoder", each with its own break.

The phone run is part of this slice's gate, with throwaway code only. Decode and apply hand-made patches of one changed text and of a row on top, on `rows-1000` data, on the Moto G6, release build, 200 rounds after a warmup, next to the whole decode in the same run. What counts is the 95th percentile of one changed text:

- At most 30 ms: go on. That leaves 20 ms for the indexes.
- Over 30 and at most 50 ms: slice 2 waits. The architect says with the figures whether the indexes fit in what is left, and the owner decides.
- Over 50 ms: stop, the design is wrong.

Report the row on top next to it. The results go to `measurements.md`.

### Slice 2: the device's indexes

Files: `<consumer>/internal/document/AppliedDocument.kt` (holds the `IndexedDocument`), new `PatchedDocumentAssembly.kt` and `DrawOrder.kt`, `ReconcileResultAssembly.kt`, and `DocumentReconciler.kt` (builds the index for a whole screen). No change in behaviour and nothing on the wire. Tests: `PatchedDocumentAssemblyTest`. The new assembly takes the held `AppliedDocument`, a `DocumentPatch`, the density and `pending`, and gives a `ReconcileResult`, as the reconciler does. The existing reconciler tests stay as they are.

| Test | Break |
|---|---|
| 1. `given a random document and a patch, when assembled, then its indexes equal the reconciler's` | Keep the old `drawOrder` when a component was added |
| 2. `given a pending patch, when assembled, then its confirmed form equals the whole document's` | Leave one asked component out |
| 3. `given a patch of one text, when assembled, then an unchanged scroll keeps its index object` | Build all scroll indexes again |
| 4. `given a patch with a size Compose cannot hold, when assembled, then it is not measurable` | Keep the flag of the base |
| 5. `given a component that moved and one that left, when assembled, then only the one that left is in the left ids` | Take the removed ids before moved nodes are put back |
| 6. `given a patch of one text, when assembled, then no child list of another box is read` | Fill `nodesById` by a walk of the patched document |
| 7. `given an unchanged subtree that leaves a slot, when assembled, then its components have no slot parent` | Keep the old entries when the subtree is the held object |
| 8. `given an unchanged scroll that leaves a slot, when assembled, then it has the reconciler's index` | Build an index for changed scrolls only |
| 9. `given an unchanged scroll that enters a slot, when assembled, then it has no index` | Keep the old entry when the scroll is the held object |

The random changes of test 1 also swap two slots that hold components, in a node that stays and in a subtree that goes to another parent, so that `drawOrder` is compared after both. Test 1 compares `askedIds` as a set. Test 6 gives the other box a child list that counts its reads, as `FakeCountingChildren` does in `ConsumerSessionPreparedConfirmationTest`, and counts from after the base is indexed.

The pull request reports the memory that `parentsById` adds to each held document at 1,000 rows. Nobody has measured it.

### Slice 3: the messages and the consumer's session

Files: new `<core>/message/BuiltBytes.kt`; `<core>/message/ProducerMessage.kt`, `ConsumerMessage.kt` and `internal/ProducerWireMessage.kt`; `<consumer>/internal/session/ConsumerSession.kt` (the length of each frame), `SessionState.kt` and `PendingDocument.kt` (the bytes of each document), `SessionDocuments.kt` and `ReportQueue.kt` (one [waiting `PatchNotApplied`](#while-patchnotapplied-waits)). `<producer>/internal/session/Conversation.kt` gets one branch that ignores `PatchNotApplied`. Tests: `ScreenPatchMessageTest` and `BuiltBytesTest` in `core`, `ConsumerSessionPatchTest` in `consumer`. `BuiltBytesTest` has a `Screen` of 5 MiB with patches of 4 MiB, which are allowed, and turns red when the limit is 8 MiB alone.

Three things to know in the code:

- `JsonMessageCodec.decodeProducerMessage` calls `toMessage` outside the `catch` of `decodeFrame`. The wire form has `nodes` and `lists` at the top level, so a `DocumentPatch` built in `toMessage` would throw an `IllegalArgumentException` that nobody turns into a `MessageDecodingException`. Build it in the constructor of the wire form, or move the `catch`.
- `ScreenPatch` before acceptance is unreadable, through `whenAccepted`, as for `Screen`.
- A patch does not call `stateLed.fontsChanged`. No frame has a font version until T128. With T128 the shown state keeps the version of its `Screen`, and a patch gives that one.

The [texts for the contracts](#texts-for-the-contracts) for `messages.md` land here, except the one for "Release performance evidence". So do "DocumentPatch" and the list of public types in `data-model.md`. Until slice 5, the `ScreenPatch` row and rules 15 and 16 end with "Not built yet (T143).", and rule 17 ends with "The producer's part is not built yet (T143).".

| Test | Break |
|---|---|
| 1. `given a shown revision, when a patch names it, then the patched screen is shown` | Look up the base in `held` in place of the shown document. The test has a declined document aside. |
| 2. `given a problem on screen, when a patch arrives, then PatchNotApplied is sent and the problem stays` | Treat a missing base as unreadable |
| 3. `given another shown revision, when a patch arrives, then PatchNotApplied is sent` | Drop the comparison of revisions |
| 4. `given a patch that does not fit, when the whole screen follows with its revision, then it is shown and acknowledged once` | Wait for the refused revision: set `previousScreenRevision` to it and call `HandledFrames.expect` with it. One of the two alone does not block. |
| 5. `given a declined screen without a component, when a patch that is not pending arrives, then the component keeps its state` | Add `pendingChanges` in `replace` |
| 6. `given a problem while a patch is applied, when it is ready, then it is not shown` | Drop step 5 of the consumer's data flow |
| 7. `given a pending patch, when it is confirmed, then it is shown with every component measured and acknowledged` | Put the patched form in the place of the confirmed one |
| 8. `given a retry, when a patch of the old opening arrives, then the loading state stays` | Take the base from the document shown last, and not from the shown state |
| 9. `given a patch with a child in nodes, when decoded, then it is unreadable` | Drop that check |
| 10. `given a declined screen without a component, when a pending patch is confirmed, then the component keeps its state` | Add `pendingChanges` in `holdAside` |
| 11. `given two declined screens, when a patch is shown, then a component only the first had is in the left ids` | Leave out `pendingChanges` |
| 12. `given one declined screen, when a patch is shown, then a component only it had is in the left ids` | Leave out the component ids of the document aside |
| 13. `given PatchNotApplied waiting, when the shown screen mismatches, then it is still sent` | Drop it in `clearKeepingAcknowledgement`. The screen then stops for ever. |
| 14. `given a patch of 5 MiB shown, when another of 5 MiB arrives, then PatchNotApplied is sent` | Count the whole `Screen` and the newest patch only |
| 15. `given a patch of 5 MiB declined, when another of 5 MiB arrives, then it is held aside` | Keep one sum for the session, to which each patch adds |
| 16. `given a patch of 5 MiB shown and a small Screen declined, when 5 MiB more arrive, then PatchNotApplied is sent` | Start the sum again at each whole `Screen` that arrives |
| 17. `given a patch Compose cannot measure, when it arrives, then no PatchNotApplied is sent and it is unreadable` | Answer a false `measurable` with `PatchNotApplied` |

Tests 5, 10, 11 and 12 read `leftComponentIds` of the changes in the shown state. In tests 5 and 10 the declined document leaves out a component that the shown one has, and the patch does not touch that component. In test 13 the connection holds the send of a report, so that the answer has to wait. In tests 14 to 16 the first `Screen` is small, and a patch of 5 MiB changes one text to a long one. Test 17 calls `reportUnreadable`, as `SsrScreen` does, and expects the problem `AnswerUnreadable`. Test 9 has one case for each case of rule 18, each with its own break.

This slice is two pull requests, since 17 tests and the contract texts do not fit in one:

1. The two messages, their wire form, `BuiltBytes`, their tests, test 9, the producer's branch and the contract texts. `ConsumerSession` treats a `ScreenPatch` as unreadable until the second one.
2. The consumer's session, `ReportQueue` and the other tests.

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
| 9. `given a text change and two slots that change places, when applied, then the slots are in the new order` | Compare the slots as a map only |
| 10. `given a first child of another kind with the same id, when compared, then a splice replaces it` | Match the common start by id alone |

### Slice 5: the producer sends patches

Files: new `<producer>/internal/session/HeldDocument.kt` (the base and the sent document, each with its `BuiltBytes`) and `ScreenEncoding.kt` (patch or whole screen, the check, the size rule); `Conversation.kt` and `Measurements.kt`. Tests: `HeldDocumentTest`, `ProducerSessionPatchTest`, and `ScreenPatchContractTest` in `contract-tests`. With it: the rest of the [texts](#texts-for-the-contracts), which are "Release performance evidence" in `messages.md`, "Session" in `data-model.md`, `docs/limitations.md`, the `system-architecture` skill and the ADR. The marks "not built yet (T143)" go away.

How the answers reach `HeldDocument`:

- `Measurements` goes on deciding whether an answer names the revision that waits for its acknowledgement. `HeldDocument` hears only of such an answer, and also of one that the scene then ignores.
- For `PatchNotApplied` the sent frame must also be a patch. `HeldDocument` then drops the base and marks the sent document as whole, with the length of the whole frame as its bytes. So a second `PatchNotApplied` is ignored.
- The whole `Screen` has the same document, revision and `pending`. While `sending` still runs, it waits in a field next to `latestOpenWhileSending`. A waiting `OpenScreen` or a closed screen drops it.
- `Measurements.sending` is not called again for it, since the revision and the components are the same.

| Test | Break |
|---|---|
| 1. `given a shown screen, when one text changes, then a patch from it is sent` | Always send whole |
| 2. `given a confirmed pending screen, when it changes, then the patch fits the confirmed form` | Take the document as it was sent. The patch then writes the confirmed component again, so the test also asserts that the patch holds no node for it. |
| 3. `given a shown screen the producer cannot match, when it changes, then the patch fits what the device shows` | Take the base from `FrameNumbering` |
| 4. `given a declined screen, when the next one is sent, then the patch starts from the last shown one` | Start from the declined one |
| 5. `given PatchNotApplied, when received, then the same revision is sent whole, and once` | Send it each time it is asked for |
| 6. `given a problem after a screen was acknowledged, when the server changes, then the next screen is shown` | Ignore `PatchNotApplied`. The screen then stops for ever. |
| 7. `given a document held before OpenScreen, when the same document follows it, then it is sent whole` | Keep the base |
| 8. `given random changes and reports, when each is answered, then both sides hold equal documents` | Skip the confirmed form in `HeldDocument` when the device showed a pending screen |
| 9. `given a resize that changes every row, when sent, then it is whole` | Raise the limit to all nodes |
| 10. `given patches that add rows, when their bytes pass the size rule, then a whole screen is sent` | Do not add up the bytes |
| 11. `given a document over the limit reached by patches, when sent, then the screen is unavailable` | Never send whole again |
| 12. `given a declined patch, when the next fits the size rule without it, then a patch is sent` | Add the bytes when a patch is sent, not when it is shown. The test uses a small `documentBytes`. |
| 13. `given a patch with a fault, when the check compares the result, then the whole screen is sent` | Send without comparing. The test gives `ScreenEncoding` a function that finds the wrong changes. |
| 14. `given a patch frame over 128 levels of a document that keeps them, when sent, then it is whole` | Do not check the nesting of the patch frame |
| 15. `given documentBytes over 8 MiB, when patches pass 8 MiB in all, then a whole screen is sent` | Check only `documentBytes`. The device would refuse the patch for its size. |
| 16. `given a pending patch, when a report with another size names it, then the next revision is laid out with it` | Count only the revision of a `Screen` as the latest one |
| 17. `given a patch that waits for its answer, when the server changes ten times, then the screen is not rendered until the answer` | Render on each change and hold back only the frame |

Test 16 is the check of rule 5a: a report may name the revision of a patch. Test 17 is the second half of SC-021. It counts how often the scene renders, since a count of the sent frames would pass when the producer renders early and holds the result. After the answer it expects one render and one frame, with the last of the ten values. Test 7 is a `HeldDocumentTest` with the same ids on both sides of `OpenScreen`: a real second opening builds a new scene with new ids, so its first frame is whole with or without the base. Tests 3 and 8 can only fail while a component stays unmeasured after its `shown = true`, so they use a report that the rate limit holds back. Test 17 is a session test in the `producer` module, where the scene can be counted. Tests 2, 3, 5, 6, 8, 9 and 16 belong in `contract-tests`, with both libraries. The existing tests that expect a `Screen` for each update (`UpdateWindowContractTest`, `ConfirmedShowContractTest`, `DeclinedUpdateContractTest`, and the session tests that decode frames) must accept a patch where one is right. A helper that turns the frames of a session back into whole documents keeps their assertions.

This slice is two pull requests as well:

1. `HeldDocument` and `ScreenEncoding` with tests 4, 7 and 12 to 15. Nothing calls them yet.
2. `Conversation`, `Measurements`, the other tests and the texts. Patches are sent from here on.

The second one also measures memory, before it is merged, with the load test of T103. It compares the revision before it with its own, in KB in use per session after a collection, in three states: after an update that was shown, while an update waits for its answer, and after one that was declined. The client of the load test has to hold an answer back and to decline for that. The `rows` screen of the load test counts against the budget of 2,867 KB. A screen of 1,000 rows is reported next to it, with fewer sessions. When a state goes over the budget, the pull request waits and the owner decides. One way out needs no new message: drop the base, and send the next screen whole. The results go to `measurements.md`.

### Slice 6: the phone

The SC-020 run again, on `single-row-1000`, `rows-1000` and a new case that adds a row on top each second. The [replay fixture](../measurements.md#sc-020-release-checkpoint-moto-g6) patches `683103dd`, so its patches first move to the new base, and its timing patch also covers applying a patch. The new case puts `key(...)` around each row. The rows in `ProbeScreens.kt` have none, and without it the run would measure a whole screen. Each run writes down which revisions belong to its scored window, and goes on after it until each of them has its times. A run that misses one of them is incomplete and gives no percentile, since the slowest updates are the ones that would be missing. Report frame bytes, decode, apply and confirmed form, their sum at the median, the 95th percentile and the maximum, garbage collection time, the count of patches, whole screens and `PatchNotApplied`, and peak heap. Run SC-017 and SC-019 once more, to show that they did not get worse.

The three cases also run with a change every 16 ms, with the same report, since the [assumptions of the spec](../spec.md#assumptions) ask for SC-017 to SC-021 at any rate up to that one. SC-020 is met when `single-row-1000` and `single-row-16` both stay within its two limits.

Two more criteria run again with patches on, since the workloads above do not reach them:

- SC-018, since applying a patch and holding its base both cost memory. The 1,000-row screen changes every 16 ms for 10 minutes, next to the same screen changing once a second. Report the crashes and hangs, the most updates that waited at a time (at most one) and how much higher the memory peak is (at most 16 MB). Then the small home screen changes every 100 ms, on local Wi-Fi (at least 5 shown updates per second) and with 150 ms added each way (at least 1).
- SC-021, since finding a patch and checking it cost the server time. Report the server CPU per shown update of the 1,000-row screen that changes once a second, with one session: at most 122 ms. Next to it, report a run of the same revision that sends only whole screens.

There must be no `PatchNotApplied` in a run without a problem. The results go to `measurements.md`.

## Start condition

No code of T143 or T144 is written before SC-017 and SC-019 are met and SC-020 still fails. If one row below is not true, slice 1 does not start.

| Point | What must be true | Where a person checks it | State on 2026-12-24 |
|---|---|---|---|
| SC-017, time | Main thread per update on `single-row-1000`, release build, Moto G6: median at most 8 ms, 95th percentile at most 16 ms | `measurements.md`, the newest SC-017 figures | Met ([checkpoint](../measurements.md#sc-017-checkpoint-moto-g6-343)) |
| SC-017, frames | No frame over 33 ms in that run | The same | Met |
| SC-017, growth | A smaller screen with the same change was run, and the time does not grow with the screen | The same | Met. The work of one update is the same with 100 and with 1,000 rows. |
| SC-019, one document | An unchanged size needs one document | `measurements.md`, SC-019 | Met for ticks of the same size |
| SC-019, time | Drawn in under 100 ms at the median on `home-100` over real Wi-Fi | [The run of 2026-12-23](../measurements.md#sc-019-at-ten-changes-per-second-moto-g6) | Met on 2026-12-23. 47.2 to 49.2 ms. |
| SC-020 is newer | It ran again on the revision that met SC-017 and SC-019, with the confirmed form counted | [The run of 2026-12-24](../measurements.md#sc-017-to-sc-021-on-the-moto-g6-372) | True for SC-017. SC-019 ran on the older `6e1eb651`, with about half of its limit left, and was not repeated on the newer one. Slice 6 runs it again. The confirmed form is counted where a document needs one. |
| SC-020 still fails | Decoding and preparing an update that changes one row of 1,000 takes over 50 ms at the median or the 95th percentile, with a change once a second or every 16 ms | The same | True, by more than twice the limit at both rates |
| The codec | [#349](https://github.com/dev-tonholo/ssr-compose/issues/349) is decided. If another codec became the default, the SC-020 run used it. | The issue | Decided: CBOR ([ADR 0042](../../../docs/adr/0042-cbor-is-the-wire-codec.md)). The run used it. |
| The task | T145 names the result, and the owner says yes to T143 and T144 | `tasks.md` | True. T145 names the result, and the owner said yes on 2026-12-24. |
| The contract version | No version was released, so the patch is still part of contract version 1 | The repository's releases | No release exists |

When the codec, the SC-020 run or the contract version change what a frame costs, read [Figures](#figures) again before slice 1. A patch needs a codec that gives back every number exactly, since the two bases are equal only then. A codec that shortens numbers would need another design.

## Rejected ideas

- Compressing the whole document: the phone still decodes 355 KB of JSON after it.
- A binary codec instead of a patch: every node is still built, reconciled and confirmed for one changed text. It is a question of its own (#349).
- Sending the changed rows as whole subtrees: a changed component brings all of its slot content, and a list is sent whole each time its height changes.
- A hash of the document on every message: it needs a walk of the document on both sides for each update, or bookkeeping per node and a hash defined on every platform.
- A patch from the last sent revision, shown or not: after `shown = false` the producer cannot know whether the device still has it.
- `ScreenApplied(shown = false)` for a patch that does not fit: the acknowledgement would get a third meaning, and the screen could stop for ever.
- Opening the screen again when a patch does not fit: the screen's state on the server would be lost.
- Ending the conversation when a patch does not fit: the user would see an error for something one round trip repairs.
- A list of all child ids for each changed list: a row on top would send 2,000 ids next to the 2,000 numbers.
- A move named by id alone: it saves little in a rare case, and a hostile patch could make a node its own parent.
- A list of changed fields in one node: it needs a way to say "now absent" for each optional field, and a text node is only about 200 bytes.
- One shift for a run of rows: positions are pixels divided by the density, so a sum is not always the producer's number. It could come back with a rule for that, if `places` is too slow on the phone.
- A `PersistentMap` for the indexes: it puts immutable collections in `core` and slows down each whole screen.
- A window of several frames: rule 3f is defined only at 1.
- Building patches on the scene thread: that thread serves every screen of the process.

## Texts for the contracts

These texts land with the code, word for word. The links in them are written for the files they go into, so each text is in a code block.

### `contracts/messages.md`, table "Producer to consumer", after `Screen`

````markdown
| `ScreenPatch` | `revision`, `base`, `pending`, `nodes`, `lists` | in place of a `Screen`, when the producer knows what the consumer shows and only part of it changed (rules 15 and 16) |
````

### Same file, table "Consumer to producer", after `ScreenApplied`

````markdown
| `PatchNotApplied` | `revision` | for a `ScreenPatch` that the consumer cannot put on what it shows (rule 17). It does not count against the 20 messages per second of `ComponentMeasured` and `ViewportChanged`. |
````

### Same file, table "Producer to consumer", row `Screen`

After "`revision` rises with each `Screen` of a session and may skip numbers." add:

````markdown
A `Screen` that follows `PatchNotApplied` has the revision of that patch (rule 17).
````

### Same file, a new section after "Screen content"

````markdown
## Sending only what changed

A `ScreenPatch` changes the document of the revision `base`, in the form the consumer holds it: as it was sent, or in its confirmed form when it was pending (rule 3f).

`nodes` holds each node of the base whose own fields changed, written like any node, with every child list empty. An empty child list there means "as in the base". A slot in it has its `width`, `height` and `space`. A slot or variant that the base has and the node does not is gone, and no entry of `lists` may name it. A new one starts empty, and an entry of `lists` can fill it. The slots of the component are then in the order written here.

`lists` holds each child list that changed, once. `parent` names the node, with `slot` for a component and `variant` for a switcher. `splices` are in rising order and do not overlap: at the position `at` of the list in the base, `remove` nodes go and the subtrees of `insert` come in. For a slot or variant that `nodes` adds, that list is empty, so `at` is 0. `places` then moves children: from position `from` of the new list on, each child gets the next number of `x`, of `y`, or of both. An absent axis does not change. Runs are in rising order and do not overlap. A patch with no `nodes` and no `lists` gives the document of the base again.

A node that moves in its list or to another parent is removed and inserted whole, with its id. A node that changes its kind is too. The root stays.

One text changed:

```json
{"type":"ScreenPatch","revision":42,"base":41,"pending":false,"nodes":[{"type":"Text","id":1014,"x":16.0,"y":154.0,"width":83.333336,"height":19.0,"text":"Row 7 alpha 0042","style":{"size":16.0,"weight":400,"color":"#FF000000"}}]}
```

A component that gets a slot with one text in it:

```json
{"type":"ScreenPatch","revision":44,"base":43,"pending":true,"nodes":[{"type":"Component","id":9,"x":16.0,"y":16.0,"width":379.4,"height":160.0,"maxWidth":379.4,"maxHeight":811.4,"name":"Section","slots":{"content":{"width":347.4,"height":20.0,"nodes":[]},"footer":{"width":0.0,"height":0.0,"nodes":[]}},"measured":false}],"lists":[{"parent":9,"slot":"footer","splices":[{"at":0,"insert":[{"type":"Text","id":31,"x":0.0,"y":0.0,"width":60.0,"height":19.0,"text":"See all","style":{"size":16.0,"weight":400,"color":"#FF000000"}}]}]}]}
```

A row removed, and the two rows after it moved up:

```json
{"type":"ScreenPatch","revision":43,"base":42,"pending":false,"nodes":[{"type":"Scroll","id":5,"x":0.0,"y":0.0,"width":360.0,"height":640.0,"orientation":"Vertical","contentWidth":360.0,"contentHeight":78.0}],"lists":[{"parent":5,"splices":[{"at":1,"remove":1}],"places":[{"from":1,"y":[39.0,62.0]}]}]}
```
````

### Same file, "Rules", after rule 14

````markdown
In rules 2 to 3f, 5a, 10, 13 and 14, what is said of a `Screen` also holds for a `ScreenPatch` and the document it gives, except where rules 15 to 18 say otherwise.

15. The producer sends a `ScreenPatch` only from the last revision of the open screen that the consumer answered with `ScreenApplied(shown = true)`, also when it could not match that answer (rule 3f). It never starts from a revision answered with `shown = false`: that answer means either that the consumer holds the document aside or that a problem replaced it, and the producer cannot tell which. The first frame after each `OpenScreen` is a `Screen`, and so is one whose `fontVersion` differs from the base's.
16. The producer may send a whole `Screen` at any time. It does when a patch would write more than half of the document's nodes. It puts each patch on its own copy of the base and compares the result with the new document before it sends it. The frames a document was built from, which are its last whole `Screen` and every `ScreenPatch` put on it since, are together at most 8 MiB, or twice that `Screen` when that is more, and at most the producer's document limit. A frame counts only for the document it gave, so a `Screen` or a patch that was not shown changes no later sum. The document after a patch keeps the limits of rule 3 and, written as a `Screen`, the 128 levels.
17. The consumer puts a patch only on the document it shows, when that has the revision `base`. When it shows another revision, a problem or nothing, when the patch names a node or a position that is not there, or a list that is neither in the base nor added by `nodes` or that `nodes` takes away, when a node in `nodes` has another kind than in the base, when the patch also removes a node of `nodes` or the `parent` of a list, or when the result would break rule 3a, the 128 levels or the sum of rule 16, it changes nothing, sends `PatchNotApplied(revision)`, as in `{"type":"PatchNotApplied","revision":42}`, and takes the next frame. That is not an acknowledgement. A problem that replaces the screen before the message left does not drop it. Only a new `OpenScreen` or the end of the conversation does. The producer then sends the document of that revision once as a `Screen` with the same revision, which the consumer handles by rule 13. `PatchNotApplied` is untrusted: one that names anything but the unacknowledged `ScreenPatch`, or comes a second time, is ignored with no report. A patch whose document Compose cannot measure is not such a case: rule 10 holds for it.
18. A `ScreenPatch` is unreadable (rule 10) when it breaks a rule that needs no base: a frame nested deeper than the 128 levels, a node twice in `nodes` or one with children, a child list twice in `lists`, one with nothing to do or one that names both a `slot` and a `variant`, splices that overlap or are not in order, runs of `places` that overlap or are not in order, a splice that removes and inserts nothing, a negative position or count, a run of `places` with no axis, with no numbers or with two axes of different lengths, or a size, position or other value that rule 3a refuses in a node on its own or in `places`.
````

### Same file, section "Release performance evidence"

Replace "the conditions in [SC-020] still govern when the producer sends only what changed" with a link to the run that opened T143.

### `data-model.md`

After "SlotContent (`core`, on the wire)":

````markdown
### DocumentPatch (`core`, on the wire)

What a `ScreenPatch` changes in a document: `nodes`, the nodes whose own fields changed, with empty child lists, and `lists`, one `ChildListPatch` per changed child list (`parent`, `slot` or `variant`, `splices`, `places`). The meaning of each field and the limits are in [contracts/messages.md](contracts/messages.md#sending-only-what-changed). `IndexedDocument` applies one and refuses one that does not fit with `PatchDoesNotFitException`.
````

In "Session (`producer`)", two rows and one phrase:

````markdown
| Open | the scene has a new document, and the app showed an earlier one of this screen | Open | a `ScreenPatch` from the last shown one is sent, or a `Screen` when [rule 15 or 16](contracts/messages.md#rules) asks for it |

| Open | `PatchNotApplied` naming the unacknowledged `ScreenPatch` | Open | the same document is sent as a `Screen` with the same revision; named again, or any other revision, it is ignored |

"the last document the app showed", added to what a session holds.
````

In "What is public in `core`", the second group gets `DocumentPatch`, `ChildListPatch`, `Splice`, `Places`, `IndexedDocument`, `PatchedDocument`, `PatchDoesNotFitException` and `BuiltBytes`.

### `docs/limitations.md`, near "Scroll containers and lazy lists"

````markdown
### Lists without keys

When a server screen changes, the producer sends only what changed. It finds a row again by the identity Compose gives it. Without `key(...)` around each row, that identity belongs to the position. A row added at the top then changes every row after it, and the whole screen is sent.

Workaround: put `key(item.id) { ... }` around each row you build in a loop.
````

### `.ai/skills/system-architecture/SKILL.md`, "First feature decisions", after the `ScreenApplied` item

````markdown
- An update is a `ScreenPatch` from the last revision the device answered with `shown = true`, or a whole `Screen`. `core` applies a patch on both sides, the producer checks each one before it sends it, and a device that cannot use one asks for the whole `Screen` with `PatchNotApplied` ([messages.md](../../../specs/001-consumer-catalog-bridge/contracts/messages.md#rules), rules 15 to 18).
````

### New ADR

````markdown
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
- Contract version 1 changes in place, because nothing is released.

## Consequences

- Good: one changed text in a 1,000-row screen is about 230 bytes in place of 352,288.
- Good: an update that changes a size sends two small messages in place of two whole screens.
- Good: the producer encodes less. Finding, checking and encoding a patch took less time than encoding the whole screen, on a desktop at 1,000 and 10,000 rows.
- Bad: a row added at the top still moves every row after it, about 15.7 KB for 2,000 nodes. <Add the phone's figure.>
- Bad: a list without `key(...)` is sent whole when a row is added or removed before its end.
- Bad: the device builds a document in two ways, which must give the same result. A test compares them on random documents.
- Bad: the producer holds one more document while a frame waits for its answer.
- Amends ADR 0039: after `shown = false` the next frame starts from the revision shown before, and a whole `Screen` can repeat the revision of a patch.
````
