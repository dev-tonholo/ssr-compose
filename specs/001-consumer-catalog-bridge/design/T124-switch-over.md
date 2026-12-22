# T124 part B, the switch-over (#194)

Details of [T124](../research.md#t124-part-b-the-switch-over-194).

Written on 2026-11-28 in design mode, against `origin/main` at a5405e18 and T124 part A on `feat/194/consumer-drawing` at 10646f33, which is rebased onto main and not in a pull request yet. It takes no new decision, so it has no ADR: it applies [ADR 0019](../../../docs/adr/0019-contract-version-1-carries-the-document.md), [ADR 0023](../../../docs/adr/0023-producer-converts-text-sizes-with-the-font-scale-curve.md) and [ADR 0026](../../../docs/adr/0026-producer-measures-text-with-layoutlib.md) to what is left of T124.

## What part A built

Part A adds, in `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/`, `DrawnDocument`, which draws a `ScreenDocument` through one exhaustive `when` over `DocumentNode`, and `PlacedNodes`, the one positioned layout: each node is measured at `Constraints.fixed` of its own width and height and placed at its own `x` and `y`, each rounded with `Dp.roundToPx()`. It also adds `DocumentText`, `Decorated`, `BoundComponent`, `DocumentFonts` with `rememberBundledFonts`, the four Roboto files as assets of the consumer AAR, and device tests for each, including [R20 example 1](R20-server-rendered-content.md#example-1-a-screen-with-no-app-component) drawn with `ComponentBindings {}`. Nothing calls `DrawnDocument` yet: `SsrScreen` still shows `ScreenContent` through `ProvisionalScreenContent`. Part A adds no `Column` or `Row`: the rule 14 grep run on its branch finds only `internal/screen/PlacedComponents.kt`, which comes from main.

## What part B must still do

| Item in T124 | Under ADR 0026 (L2b) and the text on the device design | What part B does |
|---|---|---|
| `ProducerMessage.Screen` carries `ScreenDocument` | Holds. [messages.md](../contracts/messages.md) already gives `Screen` the fields `screen`, `revision`, `pending`, `fontVersion` and `content`, and `core` already reads and writes that shape beside the old one, in `core/.../message/internal/DocumentScreen.kt` and `DocumentScreenCodec.kt` (T121). | `ProducerMessage.Screen` takes those five fields, `ProducerWireMessage.Screen` takes the same shape, and `DocumentScreen`, `DocumentWireMessage` and `DocumentScreenCodec` are folded into `JsonMessageCodec` and deleted. |
| `ScreenContent`, `ProvisionalScreenContent` and the list loop in `PlacedComponents.kt` deleted | Holds: rule 14 of [the architecture rules](../../../.ai/rules/architecture.md). | Deleted, with `PlacedComponentsTest.kt`. `PlacedComponent` and `ActionId` stay in `core` until T125, since `PlacedComponentScope` and the old producer applier still use `PlacedComponent`; after part B no wire message carries a `PlacedComponent`. |
| The consumer places every node through part A's positioned layout | Holds. Under L2b the producer measures each text with Android's own text classes and the device draws it with `BasicText` in the box it was given. The change that [Text measured on the device (#194)](R20-text-measured-on-the-device.md#text-measured-on-the-device-194) asks of T124, drawing text with the style function the measurement uses, belongs to fallback D, which is not approved; its other change, boxes rounded with `Dp.roundToPx()`, part A already does. | `SsrScreen` draws the shown document with `DrawnDocument`, `rememberBundledFonts()` and `BoundComponent`. |
| Wire `LiveScreen` and `onScreenNotSendable` into the producer session | Does not hold as part of T124: the producer has no session. `git grep -ln "ProducerObserver\|ProducerLimits\|fun Producer("` on main finds only docs, and `producer/src/main` has no `Session.kt`; T051, which builds `Producer`, the session and `ProducerObserver`, is not built. | Moves to T051. `LiveScreen` and its `ScreenFrame` stay as T122 built them. The data that `NotSendableReason.UnavailableFontFace` lacks (the family, the weight and the italic) moves to T128, which tests the faces. |
| The consumer test of `FontScaleCurve.spToDp` against the device's `Density.toDp` | Holds. ADR 0026 keeps the font scale curve and `ScaledBasicText` under L2b, so the producer still turns sp into dp with the curve the device sent, and a device whose own conversion drifts from it would draw text at a size the producer did not measure. The rows that drop this test are in the D and L1 tables only ([Text measured on the device (#194)](R20-text-measured-on-the-device.md#text-measured-on-the-device-194) and [Text laid out by layoutlib (#194)](R20-text-laid-out-by-layoutlib.md#text-laid-out-by-layoutlib-194)). | Kept, as its own pull request (below). |

Why the curve test is expected to pass, and what it guards. Read in the sources of `androidx.compose.ui:ui-unit-android` 1.12.1, the version Compose Multiplatform 1.12.2 resolves to: `Density(context)` (`AndroidDensity.android.kt` line 28) converts with `FontScaleConverterFactory.forScale(fontScale)`, whose tables use the keys 8, 10, 12, 14, 18, 20, 24, 30 and 100 sp (`FontScaleConverterFactory.android.kt` line 37), the same as `FontScaleCurve.SAMPLED_SIZES`. `FontScaleConverterTable.lookupAndInterpolate` interpolates linearly between two keys, from 0 below the first key, and with the last key's dp per sp past the last key, which is what `FontScaleCurve.spToDp` does. So the two agree today, and the test fails when a Compose upgrade changes the keys or the rule. It runs as a device test: a host test has no real `Context`, `FontScaleConverterFactory` is `@RestrictTo(LIBRARY_GROUP)`, and Robolectric is not in the version catalog. That the emulator agrees is unproven until the test runs, since no emulator was running on 2026-11-28.

## The new `Screen` fields before T125 and T128

- `revision`: the consumer shows the revision the message carries and stops counting `Screen` messages itself. `reportMismatch(revision, component)` keeps its meaning.
- `pending`: a `Screen` with `pending = true` is not shown, and the consumer keeps showing the last document that was not pending, or nothing before the first one (contracts/messages.md rule 3b, [R20 invariant 8](R20-server-rendered-content.md#5-invariants)). T125 then composes and measures the pending document and sends `ComponentMeasured`. Until T125 the producer cannot send a pending document, since a scene cannot host `ConsumerComponent` ([section 6](R20-server-rendered-content.md#6-risks-and-edge-cases)).
- `fontVersion`: decoded and not used. The consumer draws every document with the bundled Roboto through `rememberBundledFonts()`. T128 draws each document with the fonts of the version it names. Until T128 the producer refuses every family but the bundled Roboto, so it never sends a `family` or a `fontVersion`.

## A missing binding by node id

Today `PlacedProblems` keys a problem by the component's position in `ScreenContent`, and `SsrScreen` turns the topmost one into `ScreenProblem.Mismatch` with the component's name and hides the screen in the frame that composed it (`placedOnlyWithoutProblems`). Part A's `BoundComponent` draws nothing for a component with no binding and reports nothing, and its device test only checks that nothing draws. Part B keys problems by node id: `PlacedProblems` holds the name of each failed component by its id, `reporterFor(id)` replaces `reporterAt(position)`, `BoundComponent` reports a component with no binding to its reporter as well as drawing nothing, and `firstComponent(document)` gives the name of the first failed component in the document's depth-first order, the order `DrawnDocument` composes in. It counts only a report whose `PlacedComponent` equals the one the document's `Component` node with that id gives now, as today's rule compares the whole component: a report against an older document, or against a node whose values were since fixed, is dropped. It returns at once when nothing is reported, since it runs in the layout pass and a document can hold 10,000 components. A value a binding cannot read is reported through the same reporter, as today. The cases of today's `PlacedComponentsTest.kt` (binding order, the first problem by order whatever order reports come in, a fixed or an equal component, no failed read, a missing binding, remembered state kept by identity, and one changed component of thousands recomposing alone) move to a common test of `DrawnDocument` with `PlacedProblems`, by node id instead of position.

## The producer's leftovers until T125

`ScreenApplier`, `PlacedNode` and `PlacedNodeContent` stay until T125, which deletes them. `PlacedNodeContent.toScreenContent()` becomes `toPlacedComponents(): List<PlacedComponent>`, and `ConsumerComponentTest.kt`, `internal/content/PlacedNodeContentTest.kt` and `testing/Label.kt` (`expectedScreen` returns `List<PlacedComponent>`) follow. No production path of the producer sends either type.

## Order

- T123, the text gate, is dropped ([section 8](R20-server-rendered-content.md#8-slices) and [Text measured on the device (#194)](R20-text-measured-on-the-device.md#text-measured-on-the-device-194), [What replaces the text gate](R20-text-measured-on-the-device.md#what-replaces-the-text-gate)). Under L2b what replaces it is the replay of the recorded device layouts through the layoutlib text engine, merged in 0705de5d (L2b-2, in `producer-text-layoutlib`), and L2b-5's device test of the ellipsis line limit (`EllipsisFixDeviceTest`, [PR #446](https://github.com/dev-tonholo/ssr-compose/pull/446)). Part B does not wait for it.
- Part B does not wait for L2b-3 either. `producer` does not depend on `producer-text-layoutlib` yet (`producer/build.gradle.kts`), and L2b-3 changes only the producer's measuring, not the document or the consumer.
- Part B builds on part A. Its branch is cut from `feat/194/consumer-drawing`, or from main once part A is merged.
- After part B: T051 hosts each open screen in a `LiveScreen` and sends its frames, which needs the new `ProducerMessage.Screen`; T125, which needs the consumer to draw documents and deletes the old applier and `PlacedComponent`; then T126, T127 and T128 in any order the engineering-manager picks; T129's contract test needs T051, T124 and T125.

## Pull requests

1. The curve test, in `consumer/src/androidDeviceTest/`. It needs nothing else, touches no production code, and can land before, beside or after the switch-over.
2. The switch-over, in `core`, `consumer` and the producer's test support. The change of `ProducerMessage.Screen` breaks every caller at once, so it is one commit, with the tests that describe it written first and seen failing before that commit. That commit also deletes `ProvisionalScreenContent`, `PlacedComponents.kt` and `PlacedComponentsTest.kt`, since they call the position-keyed `PlacedProblems` that it replaces. The `ScreenContent` type, `DocumentScreen` and `DocumentScreenCodec` go in a second commit, once nothing uses them. Not proven by a build: that it cannot be split further. The reason is that `MessageCodec` decodes every frame, so the consumer cannot read documents while the old `Screen` stays the wire type.

The session wiring is T051's, not a third pull request of T124.

## Interfaces part B touches

- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/ProducerMessage.kt`: `Screen(screen: String, revision: Long, pending: Boolean, fontVersion: FontBundleVersion? = null, content: ScreenDocument)`.
- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/internal/ProducerWireMessage.kt`: the same shape, serial name `Screen`.
- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/internal/DocumentScreen.kt` and `DocumentScreenCodec.kt`: deleted.
- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/ScreenContent.kt`: `ScreenContent` deleted; the file keeps `ActionId` and `PlacedComponent` and is renamed `PlacedComponent.kt`.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/SessionState.kt`: `Showing(revision: Long, document: ScreenDocument)`.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSession.kt`: `onScreen` as above.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreen.kt`: `ShownScreen` draws with `DrawnDocument`. Its public signature does not change.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PlacedProblems.kt` and `internal/document/BoundComponent.kt`: problems by node id.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PlacedComponents.kt`: deleted.
- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/content/PlacedNodeContent.kt`: `toPlacedComponents()`.

## Invariants part B must keep

1. The consumer arranges nothing (rule 14, [R20 invariant 1](R20-server-rendered-content.md#5-invariants)): `git grep -n -E 'foundation.layout.(Column|Row)' -- consumer/src/commonMain ':!consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/problem'` finds nothing after the deletion commit, and every node is placed by `PlacedNodes` at its own `x` and `y`.
2. Every node is drawn through one exhaustive `when` over `DocumentNode` (`DrawnNode` in `DrawnDocument.kt`), with no `else` branch.
3. Nothing on the wire is a list of app components ([R20 invariant 2](R20-server-rendered-content.md#5-invariants)): `git grep -n "ScreenContent" -- '*.kt'` finds nothing, and no message or wire class names `PlacedComponent`.
4. An app with no `@ConsumerComposable` renders server screens ([R20 invariant 4](R20-server-rendered-content.md#5-invariants), rule 15): an `SsrScreen` test shows [R20 example 1](R20-server-rendered-content.md#example-1-a-screen-with-no-app-component) with `ComponentBindings {}`.
5. A pending document is never shown ([R20 invariant 8](R20-server-rendered-content.md#5-invariants), the part that needs no measuring). Since 2026-12-09 [invariant 8](R20-server-rendered-content.md#5-invariants) lets a confirmed one be shown ([One frame in flight and a confirmed show](R20-one-frame-in-flight.md#one-frame-in-flight-and-a-confirmed-show-344-346)).
6. The consumer checks a document while decoding it ([R20 invariant 3](R20-server-rendered-content.md#5-invariants)): `DocumentRulesTest` and the codec tests pass through `JsonMessageCodec`.
7. The contract version stays 1 ([R20 invariant 11](R20-server-rendered-content.md#5-invariants), [ADR 0019](../../../docs/adr/0019-contract-version-1-carries-the-document.md)).
8. No public signature of `consumer`, `producer` or `core-testing` names a marked `core` type ([R20 invariant 9](R20-server-rendered-content.md#5-invariants)): `PublicSignatureMarkerTest` passes.

## Risks

- A Compose upgrade changes the device's sp to dp conversion. The curve test fails the build, and the curve or the producer's measuring is changed in the same upgrade.
- The curve test fails on its first run. That is a real mismatch between the curve the consumer sends and what the device draws, a finding for the owner, not a tolerance to widen.
- Part A is not in a pull request yet. If review changes `DrawnDocument`, `PlacedNodes` or `BoundComponent`, part B follows; the switch-over depends only on `DrawnDocument`'s signature and `BoundComponent`.
- A document with 10,000 app components, each failing. `firstComponent` walks the document once per layout pass while a problem is reported; it returns at once when none is, which is the normal case.
- `PlacedComponent` lives on in `core` until T125. No message carries it after part B; invariant 3's check keeps it off the wire.

The invariants above are the validation checklist for a validate pass on part B.

## Principle I

The consumer gets one positioned document and places each node at the box the producer sent: `PlacedNodes` measures each child with `Constraints.fixed(node.width, node.height)` and places it at `node.x`, `node.y`, and nothing in part B measures content to choose a position or a size. The only sizes the device will decide are those of app components, which T125 reports back for the producer to place (ADR 0016); until then a `Component` node draws in the box it was sent, 0 by 0 before a report. The producer side does not change in part B, and it still composes, measures and positions every node. Deleting `ScreenContent` and `ProvisionalScreenContent` removes the last path by which the consumer arranged content on its own, so after part B the rule 14 grep has no exception left.
