Crew role: worker · Dispatched by: engineering-manager · Item: #340 (R2, slice 2a part 2: the server follows `ViewportChanged`)

# Goal and why

The app can tell the server that the space of an open screen changed: `ViewportChanged` is in the messages contract and is decoded, but the server ignores it. The branch you start from can resize a live screen with its state kept. Connect the two, so that a window, split screen or keyboard change gives a new layout without losing what the screen holds. The app side comes later and is not yours.

# Size

Medium: one message through three small classes of the session, with a request that waits, a rate limit and one frame in flight.

# Skills

`build-and-verify` before the first Gradle command. `system-architecture` before you change what the session does with a message.

# Base

Branch `feat/340/scene-resize`, commit `209a82e350f4b8538e2a458f5b41ce9c1951cc9c`, two commits on `main` at `32636dd5`. It is in review, so it may still change: do not edit what it added. Your branch: `feat/340/viewport-route`, made from that commit.

# Facts and decisions

The slice is approved. Read `specs/001-consumer-catalog-bridge/plan.md`, "Viewport on first open and on resize (#340)", bullet 2a, and `specs/001-consumer-catalog-bridge/research.md`, "R22: 8. Slices", item 7.

`<session>` is `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session`.

- `<session>/Conversation.kt`, `receive`: `ConsumerMessage.ViewportChanged` is in the group of ignored messages. The class has 11 functions already, and detekt may refuse a 12th: put new behaviour in the classes below when it fits there.
- While a message is being sent, a new `OpenScreen` waits in `latestOpenWhileSending`.
- `<session>/ReportLimiter.kt` already takes `offer(message: ViewportChanged)`, keeps only the latest viewport over the limit, and gives it out first in `takeDue`. `dropViewport()` runs on each `OpenScreen`.
- `<session>/Measurements.kt`, `apply`: `is LimitedReport.ViewportSet -> Unit`. This is where the viewport is lost today. `receive` for `ComponentMeasured` shows the path of the other message.
- `<session>/OpenedScreen.kt` passes `measured` and `applied` to its `LiveScreen`. `LiveScreen.resize(setup)` is new in your base.
- `<session>/ScreenOpening.kt` builds the first setup with `sceneSetup(viewport = request.viewport, device = consumer.device)`. A resize uses the same function, so both round in the same way. The density and the direction stay those of the session's device: `DeviceChanged` stays ignored until T097.

What the server does with `ViewportChanged`:

1. A screen is open and no `OpenScreen` waits: the screen takes the new size, through the limiter.
2. An `OpenScreen` waits because a message is being sent: the waiting request takes the new viewport, and the screen that is about to be closed is not resized.
3. No screen is open: it is dropped. The next `OpenScreen` carries its own space.
4. Over the limit of messages per second: only the last viewport is applied, when the next second starts.
5. An `OpenScreen` after a viewport that the limiter holds: the held one is dropped.
6. The app still has to confirm a frame: no second frame is sent. After the confirm, one frame has the newest size.
7. The same viewport again: no frame.

# Tests first

In `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/`, through the session as `ProducerSessionScreenTest`, `ProducerSessionWindowTest` and `ProducerSessionMeasuringTest` do, in a new file `ProducerSessionViewportTest`:

- one test for each of the seven cases. For case 1 the screen has a remembered counter that a state write moved: the next `Screen` has a higher revision, a root of the new size and the same counter.
- a screen with an app component that fills the width: after the resize the next `Screen` is pending, and after the app measures the component it is not. A component whose constraints stay the same keeps its size and the `Screen` is not pending (ADR 0031).
- a measurement for the old size that arrives after the viewport: say what the screen shows, and that it ends with the size measured for the new constraints
- a viewport and a retry of `OpenScreen` in both orders
- a side of 100,000 dp, the largest that the contract allows, on a device with density 4: Compose may not be able to hold it. Find out what `OpenScreen` with that viewport does today, and make `ViewportChanged` end in the same way, with the same event. If the open crashes the session or the process, stop there and report it.

Breaks to show: leave `ViewportSet` ignored, send the viewport past the limiter, resize the open screen in case 2, and keep the old request in case 2.

Then one contract test in `contract-tests/src/jvmTest`, beside the ones that open a screen through both libraries, only if the app's side of the test can send a `ViewportChanged` without new code in `consumer`. If it cannot, leave it out and say so.

# What could go stale

Correct these in the commit that changes the behaviour:

- `docs/limitations.md`: the sentence "On `main`, the producer ignores `Trigger`, `ViewportChanged`, ..." and the part "Viewport", which still has to say that the app does not send it yet
- `specs/001-consumer-catalog-bridge/research.md`: search `ViewportChanged` and `ViewportSet`. Correct what says the producer ignores it. Item 7 of "R22: 8. Slices" stays a plan: add only that the server's part is done
- KDoc of `Measurements`, `OpenedScreen` and `LiveScreen.resize`
- `data-model.md` and `messages.md` already describe the behaviour: check that the code does what they say, and report a difference in place of changing them

# Commits

1. `feat(producer): resize the open screen when the app's space changes`
2. more, small ones, if the work splits by itself

# Commands

- `./gradlew :producer:test --tests '*ProducerSession*' --tests '*ReportLimiterTest' --tests '*LiveScreen*'`
- `./gradlew :producer:check :contract-tests:check`
- The full check of the common rules, once, on the last commit

# Out of scope

`consumer`, `core`, the message format, `LiveScreen.kt` except its KDoc, `SkikoSceneHost.kt`, `DeviceChanged`, `FontVersionChanged`, `plan.md`, `tasks.md`.

# When stuck

If a resize through the session shows something that the tests of `LiveScreen.resize` did not, stop, and report the smallest test that shows it. That is a finding for the branch below yours.
