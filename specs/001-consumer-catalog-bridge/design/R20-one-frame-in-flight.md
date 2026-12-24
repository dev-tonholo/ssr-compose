# One frame in flight and a confirmed show (#344, #346)

Details of [R20, one frame in flight](../research.md#one-frame-in-flight-and-a-confirmed-show-344-346).

Written on 2026-12-09 in design mode, against `origin/main` at a5764073. It records two owner decisions of 2026-12-09 on the update pipeline, in [ADR 0039](../../../docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md). The rules themselves are in [contracts/messages.md](../contracts/messages.md#rules), rules 3b, 3f, 13 and 14, and are not repeated here. Slices 0 to 3 (T131 to T134) are on main.

## The decision

- Decision: the consumer handles one `Screen` at a time and acknowledges it with `ScreenApplied(revision, shown)`. The producer keeps at most `FRAMES_IN_FLIGHT` frames of the open screen unacknowledged, 1 today, and renders only when it may send. The consumer shows a pending document once it is confirmed, and the producer then sends no second document.
- Rationale, the window: without it the 1,000-row screen at 100 ms ticks ran the phone out of memory in three runs of three, and with it the app lived in three of three (P62, [#344](https://github.com/dev-tonholo/ssr-compose/issues/344)).
- Rationale, the confirm rule: an update that changes no size pays a round trip and a second full document today, about 330 ms of 375 ms on the small home screen ([#346](https://github.com/dev-tonholo/ssr-compose/issues/346)). The document already says what the producer laid out, so the device can tell that its own measurement equals it.
- Alternatives considered are under "Rejected alternatives" below.

## Why today's code fails

Read from the code at a5764073, and matched by P62's baseline runs:

- The producer's send returns as soon as the transport takes the frame, so nothing slows it.
- The consumer applies a frame and at once takes the next. A pending document replaces the one before it and drops the reports waiting for that one.
- The collector sends at the start of the next frame. When frames arrive faster than the device finishes one frame of work, every report names an old revision and is dropped. So no document is ever shown, and frames pile up in the app's memory.

## Boundaries

- `core` owns `ScreenApplied` and the one definition of a document's confirmed form (every component `measured = true`). It knows nothing of windows or of when a frame is done.
- `producer` owns the window and its constant, render on demand, and the check of `shown = true` against its own reports. The scene thread still decides everything about frames ([ADR 0021](../../../docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md)). It never learns which tree on the device measured.
- `consumer` owns when a frame is done and whether a pending document is confirmed. It still chooses no position, size or order.
- No public API changes. `ScreenApplied` carries the internal opt-in marker like every other message ([ADR 0014](../../../docs/adr/0014-one-opt-in-marker-for-internal-api.md)), and `FRAMES_IN_FLIGHT` is internal to `producer`.

## What P62 ran, and what it did not

- It ran the window: one unacknowledged frame, the consumer taking the next frame only after the one before was handled, and `ScreenApplied` on the wire.
- It sent the shown acknowledgement at the start of the frame after the first draw of that revision. Rule 13 is worded to match.
- It had safety timeouts of 30 seconds on the app and 60 on the server. None fired in any run. The rule has no timeout.
- It did not run the confirm rule. Every pending frame was acknowledged with `shown = false`, so P62 did not exercise rule 3f or the producer's check of `shown = true` (both sides were later built and verified in unit, desktop UI, and contract tests, not yet run on a device).
- It did not run a window above 1.

## Invariants

Each is a test to write before the code. The numbers are this section's own.

1. The consumer never holds more than one `Screen` it is not done with. It is done with a pending one that it does not show once it decided so, as a rule one frame after it first measured it, whatever was measured. When the document has to be measured again, the decision waits for the last measurement (rule 13). Check: consumer session tests where three frames offered at once are taken one by one, a pending document that measures nothing is acknowledged after one frame, a document replaced by a problem is acknowledged with `shown = false` and the next frame is taken, so a later server fix replaces the problem, and no frame is taken while the frame clock does not tick.
2. The producer never has more than `FRAMES_IN_FLIGHT` unacknowledged `Screen` messages of the open screen, and does not render while the window is full, except before it runs a tap. Check: `LiveScreen` tests with a scene that counts renders. Given a frame out and ten state writes, then no render and no frame. When it is acknowledged, then one render and one frame with the latest state. An acknowledgement for another revision is ignored. A new `OpenScreen` starts with an empty window. Reports are applied while the window is full. A screen with no app component and empty bindings is acknowledged and followed by the next frame (rule 15 of [the architecture rules](../../../.ai/rules/architecture.md)). And a contract test: the real pair, with a server tick faster than a slow fake frame clock, never has two frames waiting.
3. A `shown = true` that does not match what the producer holds is answered by a corrected `Screen`, the next one the producer sends. No time bound is promised for when the device draws it. Check: `LiveScreen` with a model device that says shown and reports another size, and one that says shown and reports nothing. Each gets a corrected `Screen`.
4. A device that holds a pending document is never left without a next `Screen` once the producer holds a report for every component. Check: an equal report with `shown = false` gets the `Screen` that is not pending, with the report before and after the acknowledgement; and the contract test of [examples 1 to 3](R20-server-rendered-content.md#2-interfaces-and-contracts) passes with a consumer that never confirms.
5. A pending document is shown only when confirmed, and only after its report was queued ([R20 invariant 8](R20-server-rendered-content.md#5-invariants)). Check: one pixel of difference in a size, a slot space or a slot name keeps the old screen.
6. A confirmed update sends one document. Check: the frames of a `LiveScreen` with a model device, and of the real pair for one tick of the home screen.
7. The report of a confirmed document reaches the producer. Check: after a confirmed show, the producer's record of each asked component is measured.
8. Under the round limit, every shown component's box is still the device's measurement of what the document shows ([ADR 0031](../../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md)). Check: the contract test of [examples 1 to 3](R20-server-rendered-content.md#2-interfaces-and-contracts).

## Principle I and security

- Principle I: the device decides when a document the producer laid out is shown. It chooses no position, size or order, and [R20 invariant 1](R20-server-rendered-content.md#5-invariants)'s greps stay. A screen with no app component is never pending and is acknowledged like any other (invariant 2).
- [The security rules](../../../.ai/rules/security.md), rules 5 to 7: `ScreenApplied` is untrusted. It sizes nothing, is checked in constant time against the session's own unacknowledged frames, makes room at most once per `Screen` sent, and never ends the session. One that matches nothing is ignored with no report, so a flood of them costs decodes and no observer call. Rule 8: nothing of it is logged at a level that ships.
- A device that lies with `shown = true` can only make its own screen show a box it did not measure, and the producer's check sends it a corrected `Screen`.

## Numbers

P62, Moto G6, medians of three runs with the lowest and highest in brackets. "Never shown" is the share of server changes that never appeared in a drawn frame.

| Screen and ticks | Window | Shown updates per second | Change to drawn, median ms | Never shown % | Alive at the end |
|---|---|---|---|---|---|
| home, 100 ms | off | 7.22 (6.77 to 7.51) | 87 (82 to 117) | 27.5 | 3 of 3 |
| home, 100 ms | on | 6.18 (5.86 to 7.03) | 158 (71 to 175) | 37.9 | 3 of 3 |
| home, 100 ms, 150 ms added each way | off | 0 | none drawn | 100 | 3 of 3 |
| home, 100 ms, 150 ms added each way | on | 1.55 (1.52 to 1.55) | 941 (941 to 994) | 84.5 | 3 of 3 |
| 1,000 rows, 100 ms | off | 0 | none drawn | 100 | 0 of 3, out of memory after about 100 s |
| 1,000 rows, 100 ms | on | 0.33 (0.31 to 0.36) | 4,106 (3,231 to 4,755) | 96.7 | 3 of 3 |
| 1,000 rows, 1 s | off | 0.49 (0.47 to 0.50) | 3,053 (3,011 to 3,333) | 52.4 | 3 of 3 |
| 1,000 rows, 1 s | on | 0.33 (0.30 to 0.40) | 3,809 (3,095 to 3,902) | 66.7 | 3 of 3 |

- The cost of the window on good Wi-Fi is about one round trip per update: 87 ms to 158 ms on the home screen.
- The window alone does not make the large screen fast. Each update still holds the main thread 0.72 to 0.83 seconds ([#343](https://github.com/dev-tonholo/ssr-compose/issues/343)), so 0.33 updates per second is what the device can draw.
- The window-off and window-on groups ran about an hour apart and were not interleaved, on one phone. Part of a small difference can be drift.

## Rejected alternatives

- Limits on the transport's queues as the mechanism. The transport is the app's (principle V, architecture rule 9).
- The device keeps only the newest frame it received. It must decode each frame to know what it is, and the producer keeps working for frames nobody draws.
- An acknowledgement sent when the frame is taken, not when it is drawn. One more frame can queue behind a busy device, and the main thread gets no gap between frames.
- A timeout that sends without an acknowledgement. It brings the pile-up back for a device that is stuck, and an app in the background must not be sent frames.
- A larger window now. The producer could build a frame on sizes the device is about to correct. The constant stays so a probe can try it.
- A producer rule that guesses a size will not change. It is not exact, and ADR 0031 turned down showing a box nobody measured.
- A "settled" message from the producer in place of the device's own decision. It keeps the round trip, which is the cost to remove.
- Spreading the first off-screen measuring over several frames, dropped by the owner on 2026-12-09 after P63. With a budget of 4 or 8 ms per frame the first screen came about 1.2 to 7.2 times later (500 panels: 4.8 s to about 12.2 s; 500 tickers: 1.3 s to 8.2 or 9.3 s). The longest frame while measuring 500 panels went from 1,013 ms to 844 or 903 ms. The frame that then shows every component at once stayed at 1.5 to 1.7 s in every setting, and spreading does not touch it.

## Open problems

- The show frame. The first frame that composes and draws every component of a large screen takes about 0.6 s at 200 panels and 1.5 to 1.7 s at 500 on the Moto G6 (P63). No fix is designed here.
- Applying an update on the main thread ([#343](https://github.com/dev-tonholo/ssr-compose/issues/343)): 0.72 to 0.83 s per update of the 1,000-row screen. This and the show frame are where the next effort goes.
- The producer still reads the whole semantics tree for every frame ([#345](https://github.com/dev-tonholo/ssr-compose/issues/345)).

## Not proven

- The confirm rule on a device, and how long a confirmed show takes from the pending frame to the frame drawn.
- Server CPU per update once one document is sent in place of two.
- A window above 1.
- Everything on a second device. P62 and P63 ran on the Moto G6 only.

## For the engineering-manager

spec.md and tasks.md are outside the system-architect's scope, so these are proposed only:

- spec.md has no requirement for update rate, bounded memory or update smoothness, and principle VII asks for a named upper bound for update rate. The system-architect's report of 2026-12-09 holds draft success criteria.
- The work splits into five slices, in this order: the consumer handles one frame at a time; `ScreenApplied` in `core` with both sides passing it on; the producer's window and render on demand; the producer's side of a confirmed show; the consumer confirms and shows. The first three end the crash. Each slice gets its tasks in [tasks.md](../tasks.md) when the work is planned, with the invariants above as its tests.
