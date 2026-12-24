# 0039. One frame in flight per screen, and the device confirms a pending document

- Status: Accepted on 2026-12-09 by the owner, with the producer's check of `shown = true` as written. The window was probed first (P62); the confirm rule was checked on a device on 2026-12-16 ([research.md](../../specs/001-consumer-catalog-bridge/design/R20-working-by-change.md#device-check-after-t136)). It amends [ADR 0031](0031-app-components-measured-under-the-producers-constraints.md). Amended on 2026-12-21 for SC-019, with the owner. Amended by [ADR 0044](0044-an-update-carries-only-what-changed.md).
- Date: 2026-12-09
- Modules: `core`, `producer`, `consumer`

## Context

Two problems were measured on 2026-12-08 on a Moto G6 (Android 9) against a Linux laptop, and the first again on 2026-12-09 ([research.md R20, "One frame in flight and a confirmed show"](../../specs/001-consumer-catalog-bridge/design/R20-one-frame-in-flight.md#one-frame-in-flight-and-a-confirmed-show-344-346), probe P62).

Nothing slows the producer when the device falls behind ([#344](https://github.com/dev-tonholo/ssr-compose/issues/344)). Its send returns as soon as the transport takes the frame. The consumer takes a frame, applies it and at once takes the next, and a pending document replaces the one before it and drops that one's report. On a screen of 1,000 rows that changes every 100 ms, the phone received 363 to 378 documents, all pending, showed none, and died of `OutOfMemoryError` after about 100 seconds, in three runs of three. On the small home screen at the same rate, with 150 ms of delay added each way, no update was drawn in 300 seconds, in three runs of three.

Every update to a screen with app components is sent twice ([#346](https://github.com/dev-tonholo/ssr-compose/issues/346)). [ADR 0031](0031-app-components-measured-under-the-producers-constraints.md) accepted one round trip before an update that changes an app component is shown. On the small home screen that round trip is about 330 ms of the 375 ms from a server change to the frame drawn, and a large screen is encoded, sent and decoded twice.

What limits the answer:

- The transport is the app's and can be replaced (principle V), so the rule cannot be a transport setting.
- FR-076 stays word for word: no screen is shown before every composable on it has a reported size.
- No consumer or producer has been released, so contract version 1 can still change in place ([ADR 0019](0019-contract-version-1-carries-the-document.md)).

## Options

1. Keep today's rules. Cost: the crash and the double send above.
2. Limit the transport's queues. Cost: the transport is the app's. Read in the Ktor 3.6.2 sources, not run: its OkHttp engine refuses a suspending incoming channel and closes the socket on the first overflow.
3. The device keeps only the newest frame it received. Cost: it must decode each frame to know what it is, the producer keeps rendering and sending, and a later patch format needs every frame.
4. The device acknowledges each frame when it is done with it, and the producer sends within a window of one. The device handles one frame at a time. Cost: the update rate is capped at one per round trip plus the device's time.
5. As option 4 with a larger window. Cost: the producer can build a frame on sizes the device is about to correct. Not probed.
6. For the double send, the producer guesses that a change will not change a size. Cost: it is not exact, and ADR 0031 turned down showing a box nobody measured.
7. For the double send, the device confirms. It shows a pending document once it measured and reported every component the document asks about, and every app component the document shows measures exactly its box. Cost: the device, not the producer, now decides when such a document is shown.

## Decision

Options 4 and 7, chosen by the owner on 2026-12-09. The rules are in [contracts/messages.md](../../specs/001-consumer-catalog-bridge/contracts/messages.md#rules): the consumer handles one `Screen` at a time and sends `ScreenApplied(revision, shown)` when it is done with it (rule 13), the producer keeps at most `FRAMES_IN_FLIGHT` frames unacknowledged and renders only when it may send (rule 14, with one exception since 2026-12-24: it also renders what changed before it runs a tap, and sends no frame for that), and the consumer shows a confirmed pending document (rules 3b and 3f).

- The window size is a named internal constant of the producer, 1 today. It is not public API, not a `ProducerLimits` value and not on the wire, so a later probe can try 2 or 3 without a change to the rules. The confirm rule is defined only at 1.
- The window was run on the device, and it is what ended the crash (P62).
- The confirm rule keeps ADR 0031's rule that a shown box is the device's measurement of exactly what the document shows. The device measures first, reports, and only then shows.
- The producer takes `shown = true` only when it holds an equal report for every component that frame asked about. This check is the system-architect's addition of 2026-12-09, not part of what the owner decided. It closes the case of a device that says shown and reports nothing.
- Contract version 1 changes in place (ADR 0019). The first release freezes version 1. From then on a breaking change to the contract comes with a new version and a stated period in which the old one is served, as principle IX says.

Amended on 2026-12-21 for SC-019 ([#346](https://github.com/dev-tonholo/ssr-compose/issues/346)). The device shows a confirmed document when its report is queued, not when it has left. The "reported size" of FR-076 is read this way: the report is queued ahead of the acknowledgement and always leaves before it, and the producer sends no further `Screen` of that open screen until the acknowledgement arrives. When the app opens a screen again, the first `Screen` goes out without that wait (rule 14). The cost: if the connection ends in between, the user sees the right document for a moment and then the problem screen.

The device also decides sooner. It may measure a pending document as soon as it arrives, between two frames. It gives the effects of the measured components a chance to run, as best effort, and shows the document at once when the measurement confirms it and no write of Compose state that can come from a component was seen meanwhile. Before, it decided one frame after the measure. The cost: a component that changes its size later than that, for example after a frame, a delay or a network answer, shows in its old box for one round trip ([#474](https://github.com/dev-tonholo/ssr-compose/issues/474)).

## Consequences

- Good: memory is bounded on both sides. With the window the 1,000-row screen at 100 ms lived the full 300 seconds in three runs of three, with a peak of 134 to 139 MB against 254 to 272 MB at the crash.
- Good: a slow network no longer stops a screen. The home screen at 100 ms with 150 ms added each way went from no update shown to 1.55 shown per second.
- Good: no acknowledgement was lost. The probe had safety timeouts of 30 and 60 seconds, and none fired in any run. The rule has no timeout.
- Good: the producer does no work for a screen whose device is behind or in the background, which helps FR-083.
- Good: a change that changes no size is shown with one document and no round trip. Checked on a device on 2026-12-16: one message per shown update on `home-1000` and `rows-1000` ([research.md](../../specs/001-consumer-catalog-bridge/design/R20-working-by-change.md#device-check-after-t136)).
- Bad: the update rate is capped at one per round trip plus the device's time. On good Wi-Fi the home screen at 100 ms went from 7.22 to 6.18 shown updates per second, the median from change to drawn from 87 ms to 158 ms, and the server changes never shown from 27.5% to 37.9%. The 1,000-row screen at 1 second went from 0.49 to 0.33 shown per second, and its median from 3,053 ms to 3,809 ms.
- Bad: those two groups of runs were not interleaved. They ran about an hour apart on one phone, and the delay came from a TCP proxy, so part of a difference of that size can be drift.
- Bad: the window alone does not make a large screen fast. With it, the 1,000-row screen at 100 ms showed 0.33 updates per second at a median of 4.1 seconds, since one update still holds the main thread 0.7 to 0.8 seconds ([#343](https://github.com/dev-tonholo/ssr-compose/issues/343)).
- Bad: a consumer bug can now show a wrong box where it could only wait before. The producer's own check of the same report corrects it one frame later.
- Bad: a device that never acknowledges gets no further update. A dead connection is found by the later connection feature, not here.
- Bad: a development build of either side from before this change stops after its first `Screen`.
- Amends ADR 0031: its consequence "an update that changes an app component waits one round trip before it is shown" now holds only when a size or a slot space differs from what the document gives. A report whose measurements all equal what the producer laid out with is not a round. The rest of ADR 0031 stays.
- Checked on a device on 2026-12-16: the confirm rule, `shown = true` and the producer's check of it, with one message per shown update on `home-1000` and `rows-1000` ([research.md](../../specs/001-consumer-catalog-bridge/design/R20-working-by-change.md#device-check-after-t136)). Both sides of the confirm rule are also verified in unit, desktop UI, and contract tests.
- Not run: a window above 1.
- Follow-up: the slices for [#344](https://github.com/dev-tonholo/ssr-compose/issues/344) and [#346](https://github.com/dev-tonholo/ssr-compose/issues/346) build it. spec.md gets success criteria for update rate and memory, which is the owner's text.
