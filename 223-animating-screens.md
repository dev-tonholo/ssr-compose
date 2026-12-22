Crew role: worker · Dispatched by: engineering-manager · Item: #223 (measure what animating screens do to other screens)

# Goal and why

The producer runs every screen of the process on one thread (`docs/adr/0021-producer-runs-every-scene-on-one-scene-thread.md`). Issue #223 fears that a few animating screens fill that thread, so every other screen waits. It was written before a later rule: a screen now renders again only after the device acknowledged the last document (`docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md`). Nobody measured what is left of the problem. Measure it, so that the owner can decide whether a frame budget is needed. Do not build a budget.

# Base

`main` at `32636dd5`. Your branch: `test/223/animating-screens`.

# Facts

- Paths start at `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`. The loop is `internal/LiveScreen.kt`: `sendChanges` renders, reads and sends, then `awaitWork` waits. `FRAME_INTERVAL` is 16 ms. `window.hasRoom` is false while a sent document waits for its acknowledgement.
- Look closely at this case: an effect asks for frames but the document does not change. `numbering.frameToSend` then returns null, nothing is sent, the window keeps its room, and the screen renders again after 16 ms. The acknowledgement rule may not hold such a screen back at all. Prove or disprove it.
- The scene thread is `internal/scene/SceneThread.kt`.
- Tests with many screens live in `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/memory/`. Tests tagged `scale` run only in the `scaleTest` task (`build-logic/src/main/kotlin/dev/tonholo/ssrcompose/conventions/ScaleTests.kt`). Session fixtures are in `internal/session/SessionScreenFixtures.kt`.
- `InMemoryConnection` in `core-testing` joins a real producer session to a test client.
- The project's own limits to compare with: a first screen in under 1 second (SC-005), and 100 ms from a state write to a new document for a screen that one user has open (task T103 in `specs/001-consumer-catalog-bridge/tasks.md`).

# What to measure

Real producer sessions, real scene thread, real clock, 50-row screens. The test client acknowledges each document after a fixed delay. Animating screens (A) stay open in the background. One quiet screen has a state that the test writes every 200 ms. A new session opens a screen every second.

- A = 0, 1, 2, 4, 8, 16, 32 and 64.
- Two kinds of animating screen: one whose text changes on every frame, and one whose effect asks for frames while nothing in the document changes.
- Acknowledgement after 0, 10 and 50 ms for the first kind.

The machine is shared and slow, so your times are not the final ones. The shape counts: does the wait grow, and how fast. The same test runs again on a dedicated server, so A, the row count, the acknowledgement delay and the length of a run are parameters (`memoryScreens` in `producer/build.gradle.kts` shows how a test gets one).

For each case report: renders per second of one animating screen, the time from the write on the quiet screen to its new document at the client (median, 95th percentile, maximum), the time from connect to first screen of the new sessions (same three), and the share of time the scene thread was busy. Warm up first, run each case at least twice, and give both runs.

Then answer, with the numbers:

1. From how many animating screens on does the quiet screen pass 100 ms, and the first screen 1 second, for each kind?
2. Does the wait grow with A, and is the order fair, or can one screen be left out for long?
3. Does the acknowledgement rule already limit the first kind enough for real networks (10 to 50 ms)?

# What to leave behind

- The measuring code as a `scale` test with a clear name, in one or two commits of type `test(producer)`. It prints its table and fails only when a run is broken, not when a number is bad.
- One normal test that needs no clock luck, if you can write it with a test dispatcher and the injected `framePause`: `given a screen whose effect asks for frames without changing it, when it renders, then ...`, for what happens today. If today's behaviour is the fault itself, do not pin it. Describe the test in the report instead.
- In the report: the tables, the three answers, and a list of possible fixes with the lines each one would touch, what each costs, and which one your numbers support. The fixes the issue names are a lower frame rate for animating screens, a cap for the whole process, and fair sharing. Add others you see, such as slowing down a screen whose frames change nothing.

# Commands

- `./gradlew :producer:scaleTest --tests '*<your test>'`
- `./gradlew :producer:test :producer:detekt`
- the full check of the common rules

# Out of scope

Changes in `producer/src/main`, memory, phones, `research.md`, `tasks.md`, closing the issue.
