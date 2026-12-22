# Measuring a pending document when it arrives (#346)

The decision is recorded in [research.md](../research.md#measuring-a-pending-document-when-it-arrives-346).

A pending document took three frames on the Moto G6: one to compose and measure it off screen, one to decide and one to draw. In the 59 scored updates of the leg with the frame recorder, 53 drew in the third frame and 6 in the fourth, 56 ms after apply at the median.

The consumer now composes and measures the document when it arrives, with `SubcomposeLayoutState.precompose` and `premeasure`, outside a frame. Two `yield()` calls then run the effects the components started, and the work those effects hand to another coroutine, up to their first wait. When the measurement confirms the document, the consumer queues the report and shows the document in the next frame. When it does not, the next frame takes over the same tree and the decision comes after that frame. `follow` then sends the snapshot notifications itself, so that the next layout normally takes the tree over in the next frame. This is only for speed. On arrival, and for a held document composed outside a measure pass, no decision and no report may depend on when a notification arrives, because another thread that applies a snapshot can take it and deliver it late. A size from before a seen write is dropped, and only a later layout can record it again.

A pending document that directly follows a rejected one is different. The rejected tree still uses the slot, so the new document is not measured on arrival. It is measured in the next frame and decided after it, with no written state tracked. A write that another thread announces late can still give an old size there.

The arrival decision is only ever a yes. It is not taken when a component was seen writing state in an effect or while it was measured, when a component has a problem, when the live screen is a frame behind the session, or when something replaced the document meanwhile. `Snapshot.registerGlobalWriteObserver` hears writes in effects, in measure and in the composition of a slot, on every thread. It does not hear writes made inside an app's own mutable snapshot. So a component that only writes while it is composed for the first time waits for the next frame too.

Many components write state while they are composed or measured for the first time: one that draws a slot, uses a `SubcomposeLayout` such as `BoxWithConstraints`, a vector painter, an infinite transition, a scroll or a lazy list. A document that changes such a component is decided one frame later.

`PendingHost` also composes and measures a held document from a `LaunchedEffect`, so a document is answered while the host gets no measure pass. It uses the same window and the same rule for old sizes as an arrival. `PendingMeasure` owns the handle and disposes it on null, on a replaced document and on close.

Checked on 2026-12-21 on a Galaxy S8 (Android 9), with the real dispatcher. After one `yield()` and after two no frame had passed. A state written by `LaunchedEffect { state = x }`, or by an effect that collects a flow with a value, was seen after one, in 5 of 5 runs each. A state written by a coroutine that an effect launched was missed after one and seen after two, in 5 of 5 runs each. A write after a frame or after 50 ms was not seen. The two calls took 1.2 to 1.8 ms in a debug build.

Such a late change shows in the old box until the server answers. The owner accepted that. [#474](https://github.com/dev-tonholo/ssr-compose/issues/474) follows it up.

Rejected: deciding without a `yield()` (a component whose first effect changes its size shows in its old box), calling it once (a component whose effect launches another coroutine first shows in its old box), putting the new document straight into the live screen (it cannot keep the last document when a size differs), composing both copies in one frame (a frame of about 25 ms), and skipping the measure when nothing changed (the producer does not send such a document as pending).

Estimated from those logs before the code: 28 ms from apply to draw. The device result belongs in measurements.md.
