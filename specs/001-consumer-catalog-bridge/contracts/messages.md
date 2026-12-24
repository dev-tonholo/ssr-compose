# Contract: messages between consumer and producer

Contract version 1. The one definition both sides share. It lives in `core`.

Messages are described by meaning, not by bytes, except for the first frame's prefix. On the wire they are CBOR, because a low-end phone reads it much faster than JSON ([ADR 0042](../../../docs/adr/0042-cbor-is-the-wire-codec.md)). A JSON codec stays for debugging and tests, and neither side falls back to it. The later connection feature may add codecs without changing these messages.
## Consumer to producer

| Message | Fields | When |
|---|---|---|
| `Introduce` | `contractVersion`, `catalogVersion`, `fontVersion` (absent when the app declares no font), `app`, `device` (with `fontScale`, `fontScaleCurve`, the device's own sp to dp curve, and `layoutDirection`, checked as [data-model.md](../data-model.md#devicecontext) says) | first, once per session, in the first frame |
| `OpenScreen` | `screen` (a name), `viewport` (the width and height in dp the app gives the screen; an unbounded side is sent as the window's size) | after `Accepted`. Asking again, or for another name, replaces the open screen. |
| `DeviceChanged` | `device` | when a device value changes, after `Accepted` |
| `FontVersionChanged` | `fontVersion` (absent when the app now declares no font) | when the font version of `SsrScreen`'s fonts changes during a session (rule 3e) |
| `ViewportChanged` | `viewport` | when the space the app gives the open screen has changed and then stayed the same for a moment, keeping the latest viewport; never for a space with an empty side; with `ComponentMeasured`, at most 20 messages per second in all |
| `ComponentMeasured` | `revision`, `components` (each with `id`, `width`, `height` and, per slot the app shows, `minWidth`, `maxWidth`, `minHeight` and `maxHeight`, a max null when unbounded and a min 0 by default) | for the latest document the consumer holds, when an app component's size or the space of its slots differs from what that document says the producer holds (rule 3b); with `ViewportChanged`, at most 20 messages per second in all, changes between two sends merged, keeping the latest of each component (rule 5a) |
| `ScreenApplied` | `revision`, `shown` (true when the consumer now shows that revision) | once for each `Screen` of the open screen, when the consumer is done with it (rule 13); for a pending `Screen` it follows the `ComponentMeasured` for that revision. It does not count against the 20 messages per second of `ComponentMeasured` and `ViewportChanged`. |
| `PatchNotApplied` | `revision` | for a `ScreenPatch` that the consumer cannot put on what it shows (rule 17). It does not count against the 20 messages per second of `ComponentMeasured` and `ViewportChanged`. |
| `Trigger` | `action` (an action ID), `arguments` (a list of values, empty when the callback has none) | when the user triggers a callback of an app component, or taps a node with a remote click; the producer runs remote clicks, callbacks are not built yet (T067), and the consumer does not send it yet (T068, T126) |
| `Switched` | `switcher` (a node id), `variant` | when the user taps a node with a local click, after the device already shows that variant (see "Screen content"); not built yet (T127) |

## Producer to consumer

| Message | Fields | When |
|---|---|---|
| `Accepted` | `contractVersion` | the introduction is accepted |
| `Refused` | `kind`, `reason` | the introduction is refused, or a message arrives before acceptance |
| `Screen` | `screen`, `revision`, `pending`, `fontVersion` (the font version it was laid out with, absent for none), `content` | a screen was composed and laid out, and again each time it changes. `revision` rises with each `Screen` of a session and may skip numbers. A `Screen` that follows `PatchNotApplied` has the revision of that patch (rule 17, not built yet). `pending` is true while an app component it shows has no report for what it shows now (rule 3b). Sent only while the window of rule 14 has room. |
| `ScreenPatch` | `revision`, `base`, `pending`, `nodes`, `lists` | in place of a `Screen`, when the producer knows what the consumer shows and only part of it changed (rules 15 and 16). Not built yet (T143). |
| `ScreenUnavailable` | `screen`, `reason` | no screen is registered under that name for the session's catalog version, the screen placed a component from another catalog version's bridge, the screen holds content a document cannot express or is over the document limit, or the screen's code failed |

In code, `Accepted` and `Refused` are the two cases of the sealed `Answer` in `core`'s handshake package, and the producer message that carries an answer, `ProducerMessage.Answered`, wraps it. On the wire, `Accepted` and `Refused` are messages of their own, at the same level as `Screen` and `ScreenUnavailable`. Written as JSON, which is easier to read than the CBOR of the wire, they are:

```json
{"type":"Accepted","contractVersion":1}
{"type":"Refused","kind":"IntroductionNotValid","reason":"Not valid"}
```

## The first frame

The consumer's first frame, the one that carries `Introduce`, is a 4-byte big-endian contract version followed by the codec's payload. No other frame, in either direction, has a prefix.

- The receiver knows which frame is the first from its position in the connection, never from its bytes.
- The prefix must equal the contract version inside `Introduce`. A first frame where they differ is not valid.
- The prefix lets the producer pick a codec, or refuse, before it decodes the payload.
- `MessageFrame` in `core` holds this layout and reads the version from a first frame.

## Screen content

`content` is a screen document: a tree of nodes that the producer composed, measured and placed with the device's density, font scale, layout direction and the viewport. Its root is the `Box` the producer wraps around every screen. The consumer places each node at the box it was given and decides nothing about order, size or position. The design, the node fields and full examples are in [research.md R20](../design/R20-server-rendered-content.md#server-rendered-content-194), and the types in [data-model.md](../data-model.md#screen).

Every node has an `id`, unique in the document, and `x`, `y`, `width` and `height` in dp from the top-left corner of its parent. `x` and `y` can be negative, where Compose placed a node past its parent's top or left edge, for example with an offset or a centered child larger than its parent; the consumer places it there too. `width` and `height` are never negative. The cases:

| Node | Holds |
|---|---|
| `Box` | an optional `decoration` (background, border, shape), `click`, `semantics` and `children` |
| `Text` | `text`, `style` (`family`, `size` in sp, `weight`, `italic`, `color`, `lineHeight`, `align`), `maxLines`, `overflow`, `click`, `semantics` |
| `Scroll` | `orientation`, `contentWidth`, `contentHeight`, `children`; scrolled on the device with no message |
| `Switcher` | `selected`, `largestWidth`, `largestHeight` and 2 to 16 `variants`, each a list of nodes; its box is the size of the `selected` variant |
| `Component` | an app component: `name`, `values`, `callbacks`, `slots`, the constraints the producer measured it with (`minWidth` and `minHeight`, 0 by default, and `maxWidth` and `maxHeight`, null when unbounded), and `measured` (true by default; false while the producer holds no report of this component for what it shows now). Its `width` and `height` are the size the device last reported, kept within those constraints, or the minimum before that. |

A slot of a `Component` holds a `SlotContent`: `width`, `height`, `nodes`, positioned from the slot's top-left corner and laid out by the producer in the space the device reported for that slot, and `space`, that space (absent when the device reported none: not measured yet, or the app does not show the slot). A slot given but not laid out yet is present with no nodes and no `space`, so "absent" still means the screen did not give it. Slot content can hold app components again.

A `click` is `Remote` (`action`, `label`, `role`), which sends `Trigger` with no arguments, or `Local` (`switcher`, `variant`), which shows that variant on the device at once and sends `Switched`. Colors are `"#AARRGGBB"`. The producer sends remote clicks. Not built yet (T126, T127): it sends no local click and no switcher, and a tap on a server node with a `click` still does nothing. Taps inside an app component are handled by the app.

A `Switcher` node's box is the size of its `selected` variant, the one the producer laid the screen out with, and `largestWidth` and `largestHeight` give the size of its largest variant. A tap on a `Local` click shows the chosen variant at once, in a fixed box of the largest variant's size anchored at the switcher's top-left corner and drawn above the nodes after it, and sends `Switched(switcher, variant)`. The producer makes that variant the selected one, lays the screen out again and sends a new revision in which the switcher's box and the content around it are placed for that variant. Until that revision arrives, a larger variant can cover the content below it and a smaller one leaves a gap: the device moves nothing on its own. The device keeps its choice by switcher id across updates, also when a revision still names the older selected variant.

A screen with no app component:

```json
{"type":"Screen","screen":"home","revision":1,"pending":false,"content":{"root":{"type":"Box","id":1,"x":0.0,"y":0.0,"width":411.4,"height":843.4,"children":[{"type":"Text","id":5,"x":16.0,"y":16.0,"width":379.4,"height":40.0,"text":"Served by the producer","style":{"size":14.0,"weight":400,"color":"#DE000000"}}]}}}
```

An app component, after the device reported its size, and its slot holding server content:

```json
{"type":"ComponentMeasured","revision":4,"components":[{"id":9,"width":379.4,"height":160.0,"slots":{"content":{"maxWidth":347.4,"maxHeight":null}}}]}
{"type":"Component","id":9,"x":16.0,"y":16.0,"width":379.4,"height":160.0,"maxWidth":379.4,"maxHeight":811.4,"name":"Section","values":{"title":{"type":"Text","value":"Today"}},"slots":{"content":{"width":347.4,"height":20.0,"space":{"maxWidth":347.4,"maxHeight":null},"nodes":[{"type":"Text","id":11,"x":0.0,"y":0.0,"width":347.4,"height":20.0,"text":"Rendered by the server, inside the app's Section","style":{"size":14.0,"weight":400,"color":"#FF000000"}}]}}}
```

An app component on the wire carries no catalog version. The producer keeps the version of the bridge that placed each component, for the guard, and never sends it. An absent `values`, `callbacks` or `slots` is empty, and a parameter the screen did not give is absent.

An action ID is a short text the producer assigns. It is unique inside a session and means nothing outside it. The producer assigns an action ID to each remote click on a server node. App component callbacks get none yet (T067). A `Trigger` that names the action of a remote click runs it on the producer (rules 4 to 7b).

## Sending only what changed

Not built yet (T143): the consumer applies the message, and no producer sends it.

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

## Rules

Rules 3f, 13 and 14, the first sentence of rule 3b and `ScreenApplied` were written on 2026-12-09, before the code ([ADR 0039](../../../docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md)). As of 2026-12-16 the code follows rules 3b, 3f, 13 and 14: the consumer handles one `Screen` at a time, confirms and shows matching pending documents after their reports leave, and sends `ScreenApplied(revision, shown)`, while the producer keeps one `Screen` in flight, renders only when it may send, and settles confirmed revisions without a second `Screen`. The confirm rule was checked on a physical device on 2026-12-16 ([research.md](../design/R20-working-by-change.md#device-check-after-t136)), and again in a [release checkpoint over Wi-Fi](../measurements.md#sc-017-and-sc-019-release-checkpoints-moto-g6), which did not meet every SC-019 limit. Rules 3b, 3f and 13 changed on 2026-12-21 for SC-019 ([research.md](../research.md#measuring-a-pending-document-when-it-arrives-346)): a confirmed document is shown once its report is queued, not once it has left, and the consumer may measure and decide when the document arrives, after the effects of the measured components have started. What a confirmed document is, and what `ScreenApplied` says, did not change.

1. `Introduce` is the first message, and only the first frame may carry it. Anything else before acceptance gets `Refused`, kind "introduction not valid".
2. No `Screen` is sent before `Accepted`.
3. Every app component in a `Screen`, at any depth, inside other nodes and inside slots, with its parameters, callbacks and slots, comes from the session's catalog version: it was placed by the bridge of that version, and the producer checks it before sending, and sends `ScreenUnavailable` instead when a component came from another version's bridge. The producer also sends `ScreenUnavailable` for a screen it cannot express as a document, such as one with an image, a brush, a lazy list, a font family not in the session's font bundle, a weight or italic its font family has no file for, or more than 10,000 app components or 10,000 slots given to them, or a layout that asks an app component for its intrinsic size (a current limitation, lifted by [#280](https://github.com/dev-tonholo/ssr-compose/issues/280)), or one larger than its document limit (8 MiB by default), or one nested deeper than the 128 JSON levels a frame may have.
3a. The consumer checks a document while decoding it. A negative or non-finite size, a non-finite position or one beyond 100,000 dp either way, a font size or line height not above 0 or above 1,000, `maxLines` below 1, a weight outside 1 to 1,000, a component's or a slot space's minimum above its maximum, a decimal value that is not finite, a repeated `id`, a `Local` click to a switcher or variant that is not in the document, a `selected` variant the switcher does not have, a largest size smaller than a variant's box, or a switcher with fewer than 2 or more than 16 variants makes the message unreadable (rule 10).
3b. The consumer shows a `pending` document only after it measured every component the document marks `measured = false`, queued their sizes for that revision, and each one measures exactly the box and the slot spaces the document gives it (rule 3f). Sizes that confirmed a document and still wait at that moment are sent as they are, before its `ScreenApplied`, and a size measured after that is sent after it. Until then it keeps showing the last document. It measures a pending document without showing it; meanwhile it keeps showing the last document it showed, or the loading state before the first one. The consumer measures only the latest document it holds, the pending one or else the shown one, each app component under the constraints its node gives, and sends `ComponentMeasured` for that document's revision with each component that differs from what the document says the producer holds: one with `measured = false`, one whose size in whole pixels differs from its node's, or one whose shown slots, or their space in whole pixels, differ from its slots with a `space`. A report holds the component's size and the space of every slot it shows; a given slot it leaves out is not shown by the app. The producer ignores a report for a component that changed after the revision the report names (its name, values, callbacks, constraints, which slots it is sent, or the size of a slot content it is sent, but not the nodes inside one, since the app sees a slot only at its size; and every component changes with each `DeviceChanged` and `FontVersionChanged`, since any device value or font can change how the app measures its own composable), and a report for a component the latest revision does not have. A document stays pending while an app component it shows has no report for what it shows now; a slot the app does not show, and the components inside it, hold nothing pending. A component inside a slot can only be measured after its parent's slot was laid out, so this takes one round per level of nesting, and the depth limit of the frame bounds it at 31 levels. A round is a report for a newer revision than the last one counted, received while the document is pending, whether the producer applies it or ignores it as stale; a report whose measurements all equal what the producer laid out with is not a round (rule 3f). One change may take as many rounds as the deepest nesting, plus 4 (a limit the server can set) for sizes that keep changing, such as a component whose size depends on its slot content and the other way round. At that limit the producer sends the latest reported sizes, not pending, and holds later reports for components that already have one until no report has come for one second. So a screen is never shown with an app component that has no reported size ([ADR 0031](../../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md)).
3c. A text whose style names a `family` that the app's fonts of the document's version do not have, like a component with no binding, makes the screen a mismatch, and `ScreenProblem.Mismatch.component` holds that family name. A text with no `family` is drawn with the library's own Roboto, the font the producer measured it with. The producer writes no `family` for a text in its bundled Roboto family, and refuses a server text that names no family at all ([ADR 0020](../../../docs/adr/0020-bundle-roboto-as-the-default-font.md)). A `Screen` that names no `fontVersion` has no family of the app.
3d. An `Introduce` with a `fontVersion` the producer does not hold is refused with the kind "font version not supported" ([font-bundle.md](font-bundle.md)).
3e. When `SsrScreen`'s fonts change to another font version during a session, the consumer sends `FontVersionChanged` with the new version (absent when the app now declares no font). The producer checks that it holds that bundle. If it does, it switches the session's fonts, lays the screen out again with its state kept, and sends a new revision; each `Screen` names the `fontVersion` it was laid out with, and the consumer keeps drawing a document with the fonts of the version it names, so it never draws with fonts the producer did not measure. If the producer does not hold that version, it answers `Refused` with the kind "font version not supported" and the session is over (rule 11). `FontVersionChanged` is untrusted and counts against the trigger limit of rule 7b; over it, the producer keeps the latest version and applies it when the next second starts, never dropping it. A `Screen` that names a font version the app did not send in this conversation cannot be drawn, and the consumer treats it as unreadable (rule 10).
3f. A confirmed show. A `pending` document is confirmed when the consumer holds a measurement for every app component the document shows, those marked `measured = false` and the others alike, each taken for exactly what the document shows, and for each one the size, the slots it shows and the space of each of those slots equal its node's `width` and `height` and its slots with a `space`, in whole pixels at the device's density. A slot name that differs, or one pixel of difference, means not confirmed. For an app component that is already on the screen and that the document does not change, the measurement of its last layout counts. When such a component changed its own size after that layout, the document is confirmed first, and the new size is reported for the shown document afterwards. The consumer decides once per pending document, from its last measurement of it. It sends `ComponentMeasured` first, if there is one, and then `ScreenApplied`. A document that measures nothing is decided too. The consumer may measure the document as soon as it arrives, without waiting for a frame. It then gives the effects those app components started a chance to run. This is best effort. An effect that waits can finish later, and so can one that hands its value to other work many times in a row, to another thread, or to another dispatcher of the same thread. It shows the document at once when the measurement confirms it, no app component reported a problem, and the consumer saw no write of Compose state that can come from one of them since the measurement began. In every other case it decides later, from the last measurement the points below ask for. A write it did not see in time can leave an old size. The next measurement corrects it, and the producer still applies it. A measurement that arrives after `ScreenApplied` with `shown = false` was sent does not show that document.
    - The consumer queues `ComponentMeasured` for that revision with those components, and then shows the document. It does not wait for that message to leave. That message always leaves before `ScreenApplied` with `shown = true`, which the consumer sends after it drew the document (rule 13).
    - A pending document that is not confirmed is not shown. The consumer sends what it measured and then `ScreenApplied` with `shown = false`.
    - When the consumer saw a component write state while it measured the document, or in the effects that measurement started, it drops the sizes it holds and measures once more, and that last measurement counts.
    - A `Screen` with `pending = false` is shown at once, with no such check. The forced `Screen` of the round limit relies on that.
    - Both sides then hold a confirmed revision in its confirmed form: the same document with `measured = true` on every component, not pending. `core` defines that form once. The producer sends no second document for it.
    - The producer takes a `shown = true` as a confirmed show only when it holds, for every component that `Screen` marked `measured = false`, a report naming that revision whose size and slot spaces equal what it laid that `Screen` out with. A later report with another size does not take that back: the producer lays the screen out with it and sends the next `Screen` if the document changes. A report whose measurements all equal what the producer laid out with lays nothing out and is not a round, and a confirmed show resets the round count, as a `Screen` sent not pending does.
    - In every other case the producer does what rule 3b says: it lays the screen out with what was reported and sends the next `Screen`, which is not pending once no component is marked `measured = false`. That covers `shown = false`, also when every report equals what the producer laid out with, so a device that measured the same sizes and did not show still gets its document. It also covers a `shown = true` the producer cannot match, from a device that reported another size or none, which gets a corrected `Screen`.
    - This rule is defined for a window of one `Screen` (rule 14).
4. A `Trigger` for an action ID the open screen no longer has is ignored and reported. It never ends the session.
5. Triggers from one session run in the order they arrive. Each one runs on the screen as the ones before it left it, and does not wait for the `ScreenApplied` of the frame in flight, so several can give one `Screen`. Triggers and `DeviceChanged` messages take effect in one order, the one they arrive in (FR-054); a device held back by the limit of rule 5a takes its place in that order when it is applied.
4a. A `Switched` for a switcher the open screen no longer has is ignored and reported; one with a variant the switcher does not have is refused and reported. `Switched` counts against the trigger limit of rule 7b, but it is never dropped: over the limit the producer keeps the latest variant of each switcher and applies it when the next second starts, so the producer always ends on the variant the device shows. Neither ends the session. Not built yet (T127).
5a. `ComponentMeasured` and `ViewportChanged` are untrusted. A size or space that is negative, not finite or above 100,000 dp, a minimum above its maximum, more than one measurement for one component, more than 10,000 measurements or 10,000 slot spaces in one message, more than 118 slots in one measurement (the most parameters a bridge can have), or a slot name longer than 64 characters, is refused and reported without laying anything out. A measurement is ignored and reported on its own, when it would be applied, if Compose cannot hold its own size, or one of its slot spaces, as layout constraints at the density the producer lays the screen out with. An example is 100,000 dp at a density of 3.5. The other measurements of the message still apply. A device never sends such a slot space from its own layout, since its constraints are such constraints. It never shows a component of such a size either, since it refuses a document holding that box (rule 10). Over the limit below, a later measurement of the same component can replace it before then, and it is then neither applied nor reported, like any measurement the merging replaces. Until later frames have a limit (T088), these lists are checked only after the whole message is decoded. After acceptance, a frame the producer cannot decode, these checks included, is refused and reported, and the session carries on; such a frame counts against the limit of rule 7b, and over it is dropped without a report. The producer still decodes every frame first, since only the decoding tells that a frame cannot be read. A message naming a revision later than the latest one the producer gave a `Screen` is ignored. A measurement for an id that is not an app component of the latest revision is ignored; it is reported only when the message names the latest revision, since an older one may name a component removed since. One message holds every changed component, so a first report is one message; a screen with more than 10,000 app components or 10,000 slots is not sent (rule 3). These two messages have their own limit, 30 per second per session by default, apart from the trigger limit of rule 7b, so they never crowd out taps. Over that limit the producer drops nothing it can use: it merges what arrives, keeping the latest size of each component of the latest document and the latest viewport, and applies the merged values when the next second starts. None of these ends the session.
5b. `DeviceChanged` is untrusted. One outside the device bounds is ignored, and reported within the limit of rule 7b. A valid one shares the producer's limit of measurement and viewport messages, and over it only the latest device is kept.
6. `Trigger` arguments larger than the limit (1 megabyte in total by default) are refused without being decoded. Arguments whose number or kinds do not match what the bridge declared for that callback, or that the bridge's conversion cannot turn into the lambda's types, are refused and reported. Nothing runs for a refused trigger. Today the producer refuses any argument for a remote click, which has none; the size limit and the conversions are not built yet (T067).
7. `reason` texts are for the user and carry no internal details. The producer writes each `reason` of `Refused` and `ScreenUnavailable` in the language the app sent in `DeviceContext.language`, or in the latest one after a `DeviceChanged`. When that language is missing or not valid, as in a refusal of an introduction the producer cannot read, or when the producer has no text in it, the reason is in English. The consumer shows a reason as given. Other languages are not built yet (T051 slice 5): every reason is in English.
7a. A trigger whose lambda fails changes nothing: the screen stays as it was and no message is sent for it.
7b. Triggers over the session's limit (100 per second by default) are dropped and reported. A `Switched` over the same limit is merged, not dropped (rule 4a). Today `Trigger` messages, the reports about frames the producer cannot decode (rule 5a) and about devices outside their bounds (rule 5b), and `FontVersionChanged` (rule 3e) count against it. Over the limit the newest font change waits for the next window. The producer also drops and reports a trigger while 100 wait to run, and refuses an action ID longer than 32 characters and reports it within the same limit. Its use for `Switched` is not built yet (T127): the producer ignores that message.
8. A frame larger than its limit is refused without being decoded. The first frame may hold at most 8,192 bytes, and a larger one gets `Refused`, kind "introduction not valid". Limits for later frames are not built yet.
9. The first frame starts with the contract version, as described above, so the producer can pick a codec, or refuse, before decoding the rest.
10. A consumer that cannot decode a producer message treats it like a refusal: the conversation is over. The app shows `ScreenProblem.AnswerUnreadable` ([consumer-api.md](consumer-api.md#problems-the-user-can-be-shown)). A document Compose cannot measure at the device density is treated the same way.
11. After `ScreenUnavailable` the session stays accepted. After `Refused` the session is over.
12. The connection is expected to deliver frames in order and without loss, or to end.
13. The consumer handles one `Screen` of the open screen at a time, in the order they arrive. It takes the next one from the connection only after it is done with the one before, or no longer holds it.
    - It is done with a `Screen` it shows at the start of the frame after the one that first drew it.
    - It is done with a pending `Screen` it does not show once it decided so (rule 3f) and sent the `ComponentMeasured` for that revision, if there is one. This does not wait for a measurement to arrive: a pending document that measures nothing is done too.
    - When it is done it sends `ScreenApplied(revision, shown)`, once per `Screen`: `{"type":"ScreenApplied","revision":7,"shown":true}`.
    - When a problem replaces a held `Screen` before the consumer is done with it and the conversation goes on, the consumer is done with it at once and sends `ScreenApplied(revision, shown = false)`, so the producer can send the `Screen` that clears the problem. A `ComponentMeasured` for that revision that was already queued still leaves first, within the limit of 20 messages per second.
    - When a `Screen` stops being held because the app opened a screen again or the conversation ended, the consumer sends no `ScreenApplied` for it and takes the next frame.
    - While the app draws no frame, as in the background, nothing is done and nothing is acknowledged, so the producer sends it no `Screen` and does no work for that screen. One acknowledgement may still leave after the app is hidden: that of a `Screen` it had already drawn. The producer may then send one more `Screen`, which waits until the app draws again.
    - `ScreenUnavailable`, `Accepted` and `Refused` are never acknowledged. When a `ScreenUnavailable` replaces a held `Screen` that the app is not done with, the consumer still sends `ScreenApplied(revision, shown = false)` for that `Screen`. When the app had already drawn it, and its `ScreenApplied` with `shown = true` only waits for its report, that message keeps `shown = true` and still goes out after the report. The producer ignores both, because it closed that screen.
14. The producer keeps at most `FRAMES_IN_FLIGHT` `Screen` messages of the open screen unacknowledged. `FRAMES_IN_FLIGHT` is a named internal constant of the producer, 1 today. It is not public API, not a `ProducerLimits` value and not on the wire, and rule 13 holds for any value of it.
    - While the window is full the producer sends no `Screen` for that screen, and it renders and reads the screen only when it may send, except that a trigger renders what changed before it runs (rule 5). So each `Screen` is rendered after the acknowledgement that made room for it, and holds the newest state.
    - It still takes and applies every consumer message while the window is full.
    - The window covers `Screen` only. `ScreenUnavailable`, `Accepted` and `Refused` are sent at once.
    - A `ScreenApplied` acknowledges the unacknowledged `Screen` of the open screen that it names, and every `Screen` of that screen sent before it. One that names any other revision, such as one already acknowledged, one of a screen opened before, or one never sent, is ignored with no report.
    - `ScreenApplied` is untrusted. It sizes nothing, is checked in constant time, never ends the session, and counts against no limit: one that matches makes room at most once per `Screen` sent, and any other costs its decode and that check.
    - Each `OpenScreen` starts with an empty window, so a retry after a problem is sent its first `Screen` at once.
    - There is no timeout. A device that never acknowledges is sent no further `Screen`, and its session stays open and idle until the connection ends.
    - A value above 1 needs a probe of its own, and rule 3f is defined only at 1.

In rules 2 to 3f, 5a, 10, 13 and 14, what is said of a `Screen` also holds for a `ScreenPatch` and the document it gives, except where rules 15 to 18 say otherwise. Not built yet (T143).

15. The producer sends a `ScreenPatch` only from the last revision of the open screen that the consumer answered with `ScreenApplied(shown = true)`, also when it could not match that answer (rule 3f). It never starts from a revision answered with `shown = false`: that answer means either that the consumer holds the document aside or that a problem replaced it, and the producer cannot tell which. The first frame after each `OpenScreen` is a `Screen`, and so is one whose `fontVersion` differs from the base's. Not built yet (T143).
16. The producer may send a whole `Screen` at any time. It does when a patch would write more than half of the document's nodes. It puts each patch on its own copy of the base and compares the result with the new document before it sends it. The frames a document was built from, which are its last whole `Screen` and every `ScreenPatch` put on it since, are together at most 8 MiB, or twice that `Screen` when that is more, and at most the producer's document limit. A frame counts only for the document it gave, so a `Screen` or a patch that was not shown changes no later sum. The document after a patch keeps the limits of rule 3 and, written as a `Screen`, the 128 levels. Not built yet (T143).
17. The consumer puts a patch only on the document it shows, when that has the revision `base`. When it shows another revision, a problem or nothing, when the patch names a node or a position that is not there, or a list that is neither in the base nor added by `nodes` or that `nodes` takes away, when a node in `nodes` has another kind than in the base, when the patch also removes a node of `nodes` or the `parent` of a list, or when the result would break rule 3a, the 128 levels or the sum of rule 16, it changes nothing, sends `PatchNotApplied(revision)`, as in `{"type":"PatchNotApplied","revision":42}`, and takes the next frame. That is not an acknowledgement. A problem that replaces the screen before the message left does not drop it. Only a new `OpenScreen` or the end of the conversation does. The producer then sends the document of that revision once as a `Screen` with the same revision, which the consumer handles by rule 13. `PatchNotApplied` is untrusted: one that names anything but the unacknowledged `ScreenPatch`, or comes a second time, is ignored with no report. A patch whose document Compose cannot measure is not such a case: rule 10 holds for it. The producer's part is not built yet (T143).
18. A `ScreenPatch` is unreadable (rule 10) when it breaks a rule that needs no base: a frame nested deeper than the 128 levels, a node twice in `nodes` or one with children, a child list twice in `lists`, one with nothing to do or one that names both a `slot` and a `variant`, splices that overlap or are not in order, runs of `places` that overlap or are not in order, a splice that removes and inserts nothing, a negative position or count, a run of `places` with no axis, with no numbers or with two axes of different lengths, or a size, position or other value that rule 3a refuses in a node on its own or in `places`.

## Release performance evidence

On the Moto G6, SC-017, SC-019 and SC-021 are met ([the results of 2026-12-24](../measurements.md#sc-017-to-sc-021-on-the-moto-g6-372)). SC-018 is met in the two cases it names, but a screen that gets a new app component every 16 ms did not show within 125 s. SC-020 is not met. Decoding a whole screen of 1,000 rows alone takes longer there than its limit, so it needs the producer to send only what changed.

## Seams in `core`

```kotlin
interface Connection : AutoCloseable {
    val incoming: Flow<ByteArray>
    suspend fun send(frame: ByteArray)
    override fun close()
}

interface MessageCodec {
    val contractVersion: ContractVersion
    fun encodeFirstFrame(introduce: ConsumerMessage.Introduce): ByteArray
    fun decodeFirstFrame(frame: ByteArray): ConsumerMessage.Introduce
    fun encode(message: ConsumerMessage): ByteArray
    fun encode(message: ProducerMessage): ByteArray
    fun decodeConsumerMessage(frame: ByteArray): ConsumerMessage
    fun decodeProducerMessage(frame: ByteArray): ProducerMessage

    companion object {
        fun cbor(): MessageCodec
        fun json(): MessageCodec
    }
}

class MessageDecodingException(message: String, cause: Throwable? = null) : Exception(message, cause)
```

Sketches of the shape, matching the code already written for T011 and T019, before R20 adds `ViewportChanged`, `ComponentMeasured` and the document. Every decoding failure, of a first frame or any other, throws `MessageDecodingException` and nothing else. `decodeConsumerMessage` rejects an `Introduce`, since only the first frame may carry one. For contract version 1, `MessageCodec.cbor()` gives the codec of the wire and `MessageCodec.json()` the JSON codec for debugging and tests. No type from a transport or from one encoding appears in these seams. The `core-testing` module has a public `InMemoryConnection` pair for tests. Which `core` types are public is listed once, in [data-model.md](../data-model.md#what-is-public-in-core).
