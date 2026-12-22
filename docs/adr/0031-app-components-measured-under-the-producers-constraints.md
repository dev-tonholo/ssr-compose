# 0031. App components are measured under the producer's constraints, against what the document holds

- Status: Accepted on 2026-11-29 by the owner, with option 2. It replaces [ADR 0016](0016-app-components-measured-on-the-device.md). Amended by [ADR 0039](0039-one-frame-in-flight-and-the-device-confirms.md).
- Date: 2026-11-29
- Modules: `core`, `producer`, `consumer`

## Context

[ADR 0016](0016-app-components-measured-on-the-device.md) decided, with the owner on 2026-11-20, that the device measures each app component and reports its size, and the producer places it. That decision stays. Designing T125 ([research.md R20, "T125, app components as holes (#194)"](../../specs/001-consumer-catalog-bridge/design/T125-app-components.md#t125-app-components-as-holes-194)) walked four cases through the rules as written in ADR 0016, R20 and [contracts/messages.md](../../specs/001-consumer-catalog-bridge/contracts/messages.md#rules) rule 3b, and each one breaks:

1. Only the maximum size travels. A parent such as `Box(propagateMinConstraints = true)` gives a component a minimum, so the producer's box is larger than what the device measured. The app component cannot stretch to its box, and the device keeps reporting a size the producer then coerces. The same holds for a slot whose app component gives it a minimum: server content cannot fill it.
2. "The producer ignores a `ComponentMeasured` for an older revision." A screen that changes faster than one round trip, such as a clock that ticks every 100 ms, makes every report arrive for an older revision, so the screen never settles and is never shown.
3. The device cannot see what the producer holds. A report the producer drops as stale is never sent again when the device measures the same size in the next revision, and a component first measured around an empty slot is shown at that size once its server content arrives (R20 example 3 from an empty first document: revision 2 is sent not pending with the `Section` 40 dp tall while its content needs 60).
4. `measuringRounds` counts every round once each component has a size. A size change climbs one level of slot nesting per round, so a component three slots deep needs about three rounds after all are measured, and an app component that animates its height for 10 seconds, which R20 expects under the 20 per second cap, would be stopped after 4.

## Options

1. Keep ADR 0016's rules as written. Cost: the four cases above. Cases 2 and 4 leave a screen pending or stuck; case 3 shows wrong boxes.
2. Measure under the producer's full constraints, and let the document say what the producer holds:
   - The producer sends each component's minimum and maximum width and height, and the device reports each slot's minimum and maximum. The device measures exactly as a Compose parent would.
   - Each `Component` says whether the producer holds a measurement for what it shows now (`measured`), and each slot says which space the producer laid it out in (`space`, null for none). The device reports where its measurement differs from the document.
   - A report is stale only for a component that changed since the revision it names, not for the whole screen.
   - A document is pending while a component it shows has no measurement for what it shows now: its name, values, callbacks, constraints and the sizes of its slot contents, under the device values and fonts of the session. Every `DeviceChanged` and `FontVersionChanged` makes earlier reports stale.
   - One change may take as many rounds as the deepest nesting of app components through slots, plus `measuringRounds`. A report counts as a round, once per revision, whether it is applied or ignored as stale. Past that, the producer sends the latest sizes not pending, calls `onLayoutNotSettled`, holds later reports for components that already have a size, and applies them once no report has come for one second.
3. As option 2, but a change of a component's values alone shows at once in the old box, and the device's new size follows one round trip later. Cost: on every update that changes a component's size, the component overflows its box or leaves a gap for one round trip, as the switcher does; pending needs two rules instead of one; and a test can no longer say that every shown box is what the device measured for what it shows.

## Decision

Option 2, chosen by the owner on 2026-11-29. It keeps ADR 0016's split (the device measures, the producer places), makes the device measure as a Compose parent would, and gives one rule tests can check on both sides: a shown component's box is the device's measurement of exactly what the document shows, except after the round limit, which is reported. It costs one round trip before an update that changes an app component is shown, the same rule the owner chose for text in [ADR 0025](0025-device-measures-server-text.md) option (a) for control and testability. Option 3 was turned down: it would show boxes the device did not measure for one round trip on every such update.

## Consequences

- Good: a screen that changes faster than a round trip still settles; a dropped report is sent again; a component is never shown at a size measured around content it no longer has.
- Good: an app component fills a minimum the server's layout gives it, and server content fills a minimum the app gives a slot.
- Good: an animating app component with no slot content is never counted as a loop, and one that is ends at its final size one second after it stops.
- Bad: the wire grows: `minWidth`, `minHeight` and `measured` on `Component`, `space` on `SlotContent`, `minWidth` and `minHeight` on `SlotSpace`, and revisions may skip numbers. Contract version 1 is not released, so it changes in place ([ADR 0019](0019-contract-version-1-carries-the-document.md)).
- Bad: an update that changes an app component waits one round trip before it is shown.
- Bad: a true layout loop shows its forced revision and then, about one second later, another burst of rounds; it is reported each time through `onLayoutNotSettled`.
- Bad: the device composes the app components of a pending document a second time, off screen, to measure them; their state and effects are not carried into the shown document (#183).
- Bad: a layout that asks an app component for its intrinsic size, such as `IntrinsicSize.Min` or `Max` around it, is refused: a reported size is a size under constraints, and answering an intrinsic query with it can settle a component at width 0. This is a current limitation, accepted by the owner on 2026-11-29 on that condition; [#280](https://github.com/dev-tonholo/ssr-compose/issues/280) lifts it by letting server layouts ask app components for their intrinsic size.
- Refined on 2026-11-29, after the review of PR #267 and before merge, within option 2: device values and fonts joined what a measurement is valid for, stale reports count as rounds, and intrinsic queries on app components are refused for now, a current limitation tracked by [#280](https://github.com/dev-tonholo/ssr-compose/issues/280) (R20, "T125, app components as holes (#194)").
- Follow-up: T125 builds it; messages.md rules 3b and 5a, data-model.md and the producer API carry the rules.
