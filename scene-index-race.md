Crew role: worker · Dispatched by: engineering-manager · Item: scene-index-race

# Why closing or changing a server scene sometimes fails with "not found in RectList"

## Goal and why

A test of the producer failed once with `IllegalArgumentException: LayoutNode 10988 not found in RectList`, from inside Compose. If the cause is two threads that change one Compose scene, it can also happen on a real server, where it would end a user's screen. This task finds the cause and proves it. It changes no product code.

## Size and reason

Complex. The failure is rare, and the cause is probably inside Compose Multiplatform.

## Skills

`build-and-verify` for every build and test. `system-architecture` before you say what is allowed on the scene thread. Work like this: reproduce first, then form one explanation, then test that explanation with an experiment that could prove it wrong. No repair before the cause is shown.

## Facts and decisions

- Base: commit b4d22e86a0d72902f663459186af11c70d11be60, the tip of `main`. Your branch: `crew/scene-index-race`, for throwaway probes only.
- The failed test: `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/compat/SceneHostConformanceTest.kt`, "given a slot that layout replaces while measuring, when replaced often, then old ones are let go", run through `SkikoSceneHostTest`. It passed when run alone once more. The top of the stack:

```text
androidx.compose.ui.spatial.RectManager.indexInRectList(RectManager.kt:964)
androidx.compose.ui.spatial.RectManager.remove(RectManager.kt:481)
androidx.compose.ui.node.LayoutNode.detach
androidx.compose.ui.node.LayoutNode.removeAll
androidx.compose.ui.platform.DefaultUiApplier.onClear
androidx.compose.runtime.CompositionImpl.dispose
androidx.compose.ui.layout.LayoutNodeSubcompositionsState.disposeOrReuseStartingFromIndex
```

- An earlier review saw the same exception, and twice an `ArrayIndexOutOfBoundsException`, when it opened and closed many desktop scenes of the consumer in one JVM: 4 of about 174 runs on the test thread, 6 of 180 on the test thread without layers, and 0 of 180 when all work ran inside `SwingUtilities.invokeAndWait`. Its explanation, not proven: on desktop, Compose's `postDelayed` runs on skiko's `MainUIDispatcher`, the AWT thread, while the scene works on another thread, so two threads change the spatial index at once.
- The producer draws all screens on one scene thread (ADR 0021, `docs/adr/`). The Skiko scene is in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/compat/SkikoSceneHost.kt` behind `SceneHost.kt`. Compose Multiplatform is 1.13.0.
- A scene thread's effects run on the render thread. A check of thread names alone does not prove who changes an index.

## Files to change

None in the product. Probes go into `producer/src/test` on your own branch, in commits that start with `chore: probe`.

## What to find out

1. Reproduce it. Repeat the failed test many times in one JVM, with several scenes at a time and with a busy machine, until it fails at least 5 times. Give the rate. If one hour does not reproduce it, say what you tried and go on with point 2 by reading.
2. Who touches the spatial index (`RectManager`, `RectList`) of a producer scene, on which thread? Read the sources of the Compose version in use (the sources jar from the Google mirror of Maven Central), and prove it at run time: write down the thread and the stack of each delayed callback of the index, for example with a wrapped dispatcher or a small Java agent in the probe. Name the class and function that posts the callback and the dispatcher it uses.
3. Show the cause with an experiment that turns the failure on and off: for example, delay the scene thread inside the window and see the rate rise, then run the callback on the scene thread and see it go to 0.
4. Can it happen in production? Follow the path a real producer uses, not the test host: a screen that changes, a slot whose content changes, a session that ends, a server with 100 sessions. Say what the user would see: does the exception end one screen, one session or the scene thread for every session? Prove it with a producer test that throws the same exception at that place.
5. Can the index be wrong without an exception, and does the producer read anything from it, such as visibility, focus or pointer input?
6. The ways out, each with its cost, and which one you would take: run the callback on the scene thread, stop the callback, a different dispatcher given to the scene, a change upstream. Try the best one as a probe and give the rate with it. Say whether a newer Compose version has already fixed it.
7. Do the consumer's desktop tests have the same fault, and does the same way out work for them?

## Commands

- `./gradlew :producer:test --tests '*SkikoSceneHostTest'` before you start. A pass is exit 0.
- Your probes with `--rerun`, so that Gradle does not take an old result.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. The build plugins need the mirror too.

## Done

- Each of the seven points has an answer, with the command, the count of runs and the count of failures behind it.
- What you read and what you ran are told apart. A cause you did not turn on and off is called an explanation, not a cause.

## What could go stale

Nothing changes in the product.

## Out of scope

A repair in the product, an issue here or in another repository, an upgrade of Compose, and `ChangingScreenContractTest`, whose own fault is known and repaired.

## When stuck

Two tries on the same problem, then write what you saw into the report and go to the next point.

## Report

As `common.md` says, in `crew/report-scene-index-race`. Start with three sentences: what happens, whether a real server can meet it, and what to do.

# Second start

A run before this one stopped at a usage limit. Its probes are on `crew/scene-index-race` at `175c226a3`. Read them first and go on from there on a new branch, `crew/scene-index-race-2`, so that nothing is done twice. The report goes to `crew/report-scene-index-race`.
