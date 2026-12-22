Crew role: worker · Dispatched by: engineering-manager · Item: #340 (R1, slice 2a part 1: resize a live scene)

Goal and why
A producer screen must be able to change size while it is open, with its state kept. Today the scene's size is fixed when it opens. This pull request gives the scene and `LiveScreen` a resize. The next one (R2, not yours) will call it when the app sends `ViewportChanged`. The user needs it so a window, split screen or keyboard change does not lose what the screen holds.

Size and reason
Medium with concurrency: four producer files and their tests, one new mechanism, on a path shared by the scene thread and other threads.

Skills
- `snapshots-and-state-observation`, `recomposition-and-invalidation` and `composition-phases-and-remember` for the scene and window size.
- `rafaeltonholo-skills:kotlin-coroutines-guidance` for `LiveScreen`.
- `rafaeltonholo-skills:design-behavior-tests` for the tests.
- `build-and-verify` and `system-architecture` (repo skills).

Facts and decisions
- The design is approved. Read `specs/001-consumer-catalog-bridge/plan.md:243-248` (slice 2a) and `specs/001-consumer-catalog-bridge/research.md`, "R22: 8. Slices", item 7. It says: `SceneHost.resize(setup)` in the compat seam, `LiveScreen.resize(setup)` callable from any thread and applied on the scene thread, under the scene lock, before the next render, keeping one frame in flight.
- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/compat/SceneHost.kt` is the interface. `SkikoSceneHost.kt` in the same folder holds `private val sceneSize` and a `sceneWindowInfo` with fixed `containerSize` and `containerDpSize`. `CanvasLayersComposeScene` has `var size`, `var density` and `var layoutDirection`.
- `internal/scene/ScreenScene.kt` has `val density: Density = setup.density`, read by `LiveScreen` when it applies reports and reads the screen. After a resize it must give the density of the newest setup.
- `internal/LiveScreen.kt` takes `private val setup: SceneSetup` and passes it to `ScreenScene` in `host()`. Its loop is `sendChanges`, and it renders only while `window.hasRoom`. `measured`, `applied` and `contextChanged` show how a call from any thread reaches the loop.
- `internal/scene/SceneSetup.kt` is a data class: `widthPx`, `heightPx`, `density`, `layoutDirection`.
- A throwaway check on 2026-12-21 changed the size of a live `SkikoSceneHost`, with `sceneSize` held in snapshot state and `containerSize` and `containerDpSize` as getters. `remember`, an effect, the scroll position and the node ids stayed, and the width and window size changed in one frame. It did not cover `LiveScreen` or app components. Use it as a hint, not as code to copy.

What must be true, each with a test written first
In `SceneHostConformanceTest`:
1. A host showing a `fillMaxSize` box and a remembered counter, when it is resized and a frame runs, then the box has the new size and the counter keeps its value. If this cannot pass, stop and report: the plan for #340 changes.
2. Content that reads `LocalWindowInfo.current.containerSize`, when the host is resized, then it recomposes with the new size.
3. A resize to a new size makes `hasPendingWork()` true and calls `onInvalidated`. A resize to the same setup does neither.
In the `LiveScreen` tests, next to the existing ones and with their helpers:
4. An open screen with remembered state, when `resize` is called from another thread, then the next frame has a higher revision, the new root size and the same state.
5. While a frame is not acknowledged, when `resize` is called several times, then no frame is sent until the acknowledgement, and then one frame has the newest size only.
6. `resize` with the setup the screen already has sends no frame.
7. `resize` before anything collects `frames()`: the first frame has the newest size.
8. An app component whose constraints change with the resize makes the next frame pending until it is measured again. An app component whose constraints stay the same keeps its measured size. ADR 0031 (`docs/adr/0031-app-components-measured-under-the-producers-constraints.md`) holds the rule. If the code does something else, stop and ask.

Files to change
- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/compat/SceneHost.kt`
- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/compat/SkikoSceneHost.kt`
- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/scene/ScreenScene.kt`
- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/LiveScreen.kt`
- `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/compat/SceneHostConformanceTest.kt`
- one new test file for the `LiveScreen` cases under `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/`
- `specs/001-consumer-catalog-bridge/research.md`, only the line in "R22: not proven" that says a live scene resize is not proven: replace it with what test 1 proves.

Commands, from the worktree root
- While you work: `./gradlew :producer:test --tests "*SkikoSceneHostTest" --tests "*LiveScreen*"`
- On each commit: `./gradlew :producer:test :producer:detekt`
- `python3 .ai/scripts/check-links.py` and `git diff --check 411afd4e HEAD`

Commits
1. `feat(producer): resize a scene host with its state kept`
2. `feat(producer): resize a live screen from any thread`

What could go stale
Every implementer or fake of `SceneHost`: `git grep -n "SceneHost" -- producer`. The KDoc of `ScreenScene` and `LiveScreen` where they say the size is what the screen was created with.

Out of scope
`Conversation.kt`, `Measurements.kt`, `ReportLimiter.kt`, `consumer`, `core`, messages, `docs/limitations.md`, `tasks.md`, rotation, theme and font scale.
