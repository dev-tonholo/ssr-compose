Crew role: worker · Dispatched by: engineering-manager · Item: #343 (two parts of what one update costs the main thread)

# Goal and why

SC-017 says that an update which changes one row of a 1,000-row screen may take 8 ms (median) of the app's main thread on the slow reference phone. Today it takes 18.26 ms. A trial on that phone showed two parts that can go without changing what the user sees:

- The walk over the rows in `PlacedLayout.update` looks at all 1,000 rows, although 999 of them are the same objects as before. Looking only at the changed one saved 3.8 ms.
- The app collects the frames of the connection on the main thread, so copying and handing over a large frame happens there. Collecting them where they are decoded saved 2.7 ms.

Build both properly, with tests. The trial code was throwaway and you do not get it: it kept a plain field that is wrong after an abandoned composition, and it took one frame more than the session may take.

# Size

Medium: few lines in two files, but both sit on the path of every update.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code. The machine has no Compose or coroutines skills, so the facts below and the coroutine rules in `common.md` stand in for them.

# Base

Branch `crew/343-base`. Your prompt names the exact commit. Your branch: `crew/343-update-cost`, made from that commit.

# Part 1: walk only the changed rows

File: `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/PlacedNodes.kt`, class `PlacedLayout` (functions `update` and `updateSlots`) and class `PlacedBoxes`.

Today `update` walks the children up to four times: ids and `slot.node` writes in `updateSlots`, then `hasSizesOf`, then `hasPlacesOf`. Each step reads every node, every slot or both. On the slow phone, following a reference to an object that is not in the cache is the expensive part.

Build this:

- `PlacedLayout` remembers the list of nodes it was last given, in one snapshot state with `referentialEqualityPolicy()`. It is read with `Snapshot.withoutReadObservation`, as the other states there are. It has to be a snapshot state and not a plain field: `update` runs in composition, and an abandoned composition must take the write back, together with the writes to the slots.
- `update` compares the new list with the remembered one, position by position, with `!==`. Only where the reference differs does it look into a node or a slot: the id, the size, the place, and then the write to `slot.node`. For a position with the same reference it touches neither the node nor the slot.
- When the same list object arrives, there is no walk.
- When the number of children differs, or an id at a position differs, the slots are rebuilt as today, with the slot of every id that stays.
- What is written stays exactly as today: `measured` and `placed` when a size, the number of children, the width or the height changed; only `placed` when a place or the window changed; nothing when nothing changed. A geometry is still built from all nodes when one is needed.
- Use names that make the code readable without comments. A small private class for "what differs between two lists of children" is fine, if the result is shorter to read.

Facts:

- The reconciler (`DocumentReconciler.kt`) gives the same object for a node that did not change, so the comparison by reference finds exactly the changed rows. The four box values in `placed` always describe the list last given to `update`, so comparing a changed node with `held.boxes` at its position, or with the remembered node, says the same.
- A list can have 10,000 rows. No object may be made for each row in an update that changes one row.
- `StableLayoutTest`, "given a box of three texts, when new texts of the same sizes arrive, then the old nodes are released", guards against holding old nodes. It must stay green as it is. If the remembered list makes it red, stop with part 1 and report it.

Tests, in `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/`:

1. An update that is taken back: `given an update that was abandoned, when the same children arrive again, then the changed child is drawn`. Work on a `PlacedLayout` directly: call `update` with a changed list inside `Snapshot.takeMutableSnapshot()`, dispose of that snapshot without applying it, call `update` with the same changed list again, and check the node of the slot. Break to run: keep the last list in a plain field instead of a state. The test must fail.
2. Only if no test has it yet: one row of many that changes its node and its place in the same update shows the new content at the new place, and one that changes its node and its size is measured again. Look first in `PlacedGeometryChangeTest`, `StableLayoutTest`, `ShortChildLoopTest` and `ChildStateKeptTest`. If they have it, say which test and do not write another.

This part changes no behaviour, so test 1 is green before the change too. Its proof is the break. Do the breaks also on the existing tests: leave out the write to `slot.node`, leave out the size check, leave out the place check, leave out the window check. Name the test that fails for each. If none fails, that is the missing test of point 2.

# Part 2: collect and decode off the main thread

File: `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSession.kt`, inner class `Conversation`, functions `talk` and `receive`.

Today `talk` collects `connection.incoming` on the main thread, `receive` switches to `decodingContext` to decode, and back. So the app's own flow runs on the main thread, and in the sample app that copies a frame of 350 KB there.

Build this:

- Collect `connection.incoming` inside `withContext(context = decodingContext)`. Decode the frame right there. Then switch to `mainContext` with `withContext` for what `receive` does with the message today, and return to take the next frame only after that has ended.
- Do not use `flowOn`, `buffer`, `produceIn` or a channel. They take the next frame while the one before is still being handled. The session takes one frame at a time (ADR 0039), and `ConsumerSessionOneFrameTest` counts the frames that were taken. That count must not change, and neither `FakeConnection.taken` nor that test may be changed.
- A frame that cannot be decoded still ends the conversation as `AnswerUnreadable`.
- Everything that touches the state of the session (`accepted`, `sentDevice`, `previousScreenRevision`, `announcedFonts`, `documents`, `retries`) stays on `mainContext`.
- `connection.send`, `openConnection` and `close` stay where they are.

Tests:

1. Red first, in `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSessionMainThreadTest.kt`: `given separate contexts, when frames arrive, then they are collected and decoded off the main thread`. Use a connection whose `incoming` records the thread that collects each frame, and a codec that records the thread that decodes. Both must be the decoding thread, for the answer and for a screen. Follow the two tests that are there, and share their setup instead of copying it a third time.
2. The session's own failures are covered in `ConsumerSessionTest` with one dispatcher for both contexts. Now the frames come from another context, so run these cases with two separate contexts: the session is cancelled while it waits for a frame, the session is cancelled while a frame is being decoded, and the connection ends in a `CancellationException` of its own. The first two end without a problem and close the connection. The third one shows `ScreenProblem.ConnectionEnded`. Break to run for the third: complete the flow normally when it is cancelled. Keep these tests free of sleeps: use `HeldDispatcher`, `CompletableDeferred` or the test scheduler.

Texts to change:

- KDoc of `ConsumerSession`: the sentence "Decoding, and encoding measurement reports, happen in [decodingContext], so large ones do not hold up the caller." It has to say that frames are also taken from the connection there.
- KDoc of `Connection.incoming` in `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/connection/Connection.kt`: add one short sentence, that the app collects it off the main thread.
- `docs/adr/0040-*.md`, at the end of "Decision", one paragraph: "Amended on 2026-12-23 for [#343](https://github.com/dev-tonholo/ssr-compose/issues/343). The session also collects the connection's frames in the decoding context, so an app's connection that copies a large frame does not do it on the main thread. What a frame says is still handled on the main thread, one frame at a time."

# Files to change

The two source files, `Connection.kt` (KDoc only), the tests named above, ADR 0040, and `specs/001-consumer-catalog-bridge/design/T152-short-child-loop.md`: its paragraph "What is left O(n) per update of a list" gets one more sentence at the end: "Since 2026-12-23 one walk compares the new list with the last one by reference and looks only into the nodes that differ (#343)."

If a public API dump lists the changed files, it does not change: no signature changes.

# Commits

1. `perf(consumer): look only into the rows that changed`
2. `perf(consumer): take frames from the connection off the main thread`

Each with its tests and its texts. Each one builds and passes detekt and its tests alone.

# Commands

From the root of your checkout:

- `./gradlew :consumer:jvmTest` while you build. Exit code 0, no failed test.
- `./gradlew :consumer:jvmTest --rerun` three times in a row on your last commit, because the new session tests use threads.
- `./gradlew :consumer:check :core:check :contract-tests:check` on each of the two commits.
- The full check of the common rules, once, on the last commit.

# Done

- `PlacedLayout.update` reads no node and no slot at a position whose reference did not change. Say in the report how you know.
- The app's `incoming` flow never runs on the main thread, shown by the red and then green test.
- No test that was there before is changed, except to share setup in `ConsumerSessionMainThreadTest`.

# What could go stale

Search `decodingContext`, `updateSlots`, `hasSizesOf` and `hasPlacesOf` in `consumer/`, `docs/`, `specs/` and `.ai/` at the end. Old design pages describe what was decided at their time and stay, except for the one sentence above.

# Out of scope

The sample app's connection, the reconciler, handing the changed ids to `PlacedNodes`, `HandledEffect`, the producer, any public signature, measuring time. The engineering manager measures on the phone afterwards. Do not tick anything in `tasks.md`.

# When stuck

If `ConsumerSessionOneFrameTest` or `StableLayoutTest` goes red and only a change to the test would fix it, stop that part, push the other one, and report what you saw.

# Report

As in `common.md`. Also list each break with the test and the assertion that failed.
