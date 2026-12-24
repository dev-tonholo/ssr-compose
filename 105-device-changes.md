Crew role: worker · Dispatched by: engineering-manager · Item: #105 (T097), with #103 (T095). It also finishes T125 slice 11 part B.

# Goal and why

The app already sends `DeviceChanged` when its theme, size, density, language, font scale or direction changes. The producer ignores it. Make the open screen follow the device and keep its state (FR-054).

# Size and reason

Complex: the session, the rate limiter, and threads. About 450 changed lines with tests.

# Skills

`build-and-verify`, `system-architecture`.

# Facts and decisions

Base: `main`, exactly the commit fb75ea90. Other runs edit neighbouring lines of `tasks.md` at the same time, so change only the lines this brief names. Branch: `feat/105/device-changes`. #486 changes `LiveScreen.kt`, `ScreenOpening.kt`, `ProducerLimits.kt` and a few lines of `Conversation.kt` at the same time, on another branch. Leave the first three files alone.

Paths below start at `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`.

- `internal/session/Conversation.kt:155-160`: `DeviceChanged` shares a branch that does nothing. `receive` is at `:134`, the decode failure report at `:164-171` (`triggerBudget.tryTake()`, then `ProducerEvent.MessageRefused(screen = opened?.name, reason = ...)`).
- `Consumer.kt:30`: `public var device: DeviceContext by mutableStateOf(value = device)` with `internal set`.
- `internal/LiveScreen.kt:123`: `fun resize(setup: SceneSetup)`. Its KDoc: only a new density makes earlier reports stale; for any other device value call `contextChanged()` too.
- `internal/LiveScreen.kt:155`: `fun contextChanged()` raises the measuring context, so reports for what was shown before are stale.
- `internal/session/OpenedScreen.kt:21,43,50`: it holds `setupFor: (Viewport) -> SceneSetup`, has `resize(report)` and `contextChanged()`. It does not remember the viewport.
- `internal/session/ScreenOpening.kt`: `setupFor` is `sceneSetup(viewport, consumer.device)` and `scaledTextScene` reads `consumer.device`. So both follow a new `consumer.device` with no change to this file. Do not change it.
- `internal/session/ReportLimiter.kt`: merges over the limit; `heldViewport` at `:31`, `untilDue` `:87-91`, `release` `:102-106`, `dropViewport` `:50`.
- `internal/session/Measurements.kt:57-66`: `apply` returns at once when no screen is open.
- `core` `DeviceContext.isWithinBounds()` checks density above 0 and at most 10, sides 1 to 100,000 px, language at most 35 characters. Decoding does not check these. A bad font scale or curve already fails decoding.

Decisions:

- `design/T051-producer-and-session.md`, shared state table: "`Consumer.device` | the session | written by the conversation (T097), read in composition on the scene thread | snapshot state".
- `design/T125-app-components.md:20`: "calls `LiveScreen.contextChanged()` on each `DeviceChanged`". So does part B at `T051-producer-and-session.md:243`, which also routes it through `ReportLimiter`.
- Order when a change applies: `screen.contextChanged()` first, then `consumer.device = device`, then `screen.resize(...)` with the screen's last viewport. The event is then queued before the scene can see the new value.
- A change equal to `consumer.device` does nothing.
- A change applies with no open screen too: the next screen opens with it.
- A change whose `isWithinBounds()` is false is ignored, never held, and reported as `MessageRefused(screen, "a device value out of bounds")`, under `triggerBudget` like an unreadable frame.
- Over `measurementsPerSecond` only the latest device is kept. `dropViewport()` does not drop it. A held device is released before a held viewport, because the viewport's pixels use the device density. It counts in `untilDue()`.
- `OpenedScreen` remembers the viewport: set it from `request.viewport` in `Conversation.open`, and update it in `resize(report)`.
- Put the apply step in a new `internal/session/DeviceChanges.kt` (`T051-producer-and-session.md:49`). `Measurements` takes it as a constructor parameter.
- `app`, `catalogVersion` and the contract version cannot change: the message holds only `device`.

# Files to change

All under `producer/src/`:

- `main/.../internal/session/Conversation.kt`, `Measurements.kt`, `ReportLimiter.kt`, `LimitedReport.kt` (add `DeviceSet(device)`), `OpenedScreen.kt`
- add `main/.../internal/session/DeviceChanges.kt`
- add `test/kotlin/dev/tonholo/ssrcompose/producer/DeviceChangeTest.kt`
- `test/.../internal/session/ReportLimiterTest.kt`, `MeasurementsAcknowledgementTest.kt:17` (the new parameter)

And under `specs/001-consumer-catalog-bridge/`: `contracts/messages.md`, `contracts/producer-api.md`, `design/T051-producer-and-session.md`, `plan.md`, `quickstart.md`, `tasks.md`.

# Exact text or example

`DeviceChangeTest` uses `screenProducer`, `screenEnvironment(virtualScene = true)`, `withClient` and `screenIntroduction()` of `internal/session/SessionScreenFixtures.kt`, and `ShownText`. A new value is `screenIntroduction().device.copy(theme = Theme.Dark)`. Send `ScreenApplied` for each screen, or no next frame comes. `ProducerSessionViewportTest.kt` shows how to report sizes and to move the virtual clock.

| Test | Break that must make it fail |
|---|---|
| `given a screen with moved state, when the theme changes, then it shows the theme and keeps its state` (the screen also shows `app` and `catalogVersion`, which stay) | do not write `consumer.device` |
| `given a screen, when the density changes, then it uses the new density at the same size in dp` (the screen shows `LocalDensity.current.density`; assert that text and the root size) | do not call `resize` |
| `given a settled app component, when the theme changes, then the next screen is pending` (then a report for the old revision changes nothing) | do not call `contextChanged()` |
| `given no open screen, when the device changes, then the next screen reads the new values` | apply only when a screen is open |
| `given the limit is reached, when the device changes twice, then the last applies next window` (`measurementsPerSecond = 1`) | keep the first held device |
| `given an invalid device, when it arrives, then it is reported and the screen is unchanged` (`density = 11f`) | remove the bounds check |
| `given the same device, when it arrives again, then no frame is sent` (use a screen with an app component) | remove the equality check |
| `given a held device and viewport, when they are released, then the device comes first` (`ReportLimiterTest`) | release the viewport first |
| `given a held device, when the viewport is dropped, then the device stays` (`ReportLimiterTest`) | clear the device in `dropViewport()` |

Also run the case of each other `DeviceContext` field (size, language, font scale, direction) in one test with a list, as invariant 11 of the T125 design asks: the next screen with an app component is pending.

Texts:

- `messages.md`, after rule 5a, add: "`DeviceChanged` is untrusted. One outside the device bounds is ignored and reported. It shares the producer's limit of measurement and viewport messages, and over it only the latest device is kept."
- `producer-api.md:83`: `measurementsPerSecond` covers `DeviceChanged` too.
- `T051-producer-and-session.md:19`: the `DeviceChanged` row is no longer "ignored".
- `plan.md:250`: rotation no longer waits for T097.
- `quickstart.md:181`: only T099 and T100 are not built.
- `tasks.md`: tick `:312` (T095), saying that the trigger ordering case waits for T067 and the localized reasons are put off. Tick `:317` (T097). In `:204` (T125) remove "Still open: slice 11 part B".
- `ProducerLimits.kt:8` KDoc of `measurementsPerSecond` should name device changes. Change it only if #486 is merged. Otherwise write it in the report as a follow-up.

# Commands

```
./gradlew :producer:test --tests "*DeviceChangeTest" --tests "*ReportLimiterTest"
./gradlew :producer:test
./gradlew detekt
python3 .ai/scripts/check-links.py
```

Each passes with exit code 0. The full check of `common.md` runs once, on the last code commit.

# Done

Each row was red first, then green, and failed again under its break. Commits, each green alone:

1. `feat(producer): hold a device change in the report limiter`
2. `feat(producer): update the open screen when the device changes`
3. `docs(spec): record that the producer follows device changes`

# What could go stale

`grep -rn "DeviceChanged" --include=*.kt --include=*.md .` and check each hit. `ProducerSessionTest.kt:400-415` sends a `DeviceChanged` with `testDevice()` and no open screen, and must still pass. `SessionScreenFixtures.kt:189` watches for a `DeviceChanged`.

# Out of scope

The consumer, `Trigger` (T067), font version changes, reasons in the app's language, `LiveScreen.kt`, `ScreenOpening.kt`, any new public API, the samples.

# When stuck

If a test shows a frame with the new values that is accepted with a report for the old ones, and it does not settle, stop. The fix then needs the value written on the scene thread, which changes `ScreenOpening.kt`: report it. For smaller doubts take the choice that changes less and write it down.

# Report

As `common.md` says, naming each rule of `.ai/rules/security.md`.
