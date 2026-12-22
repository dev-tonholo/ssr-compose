Crew role: worker · Dispatched by: engineering-manager · Item: #346, the review bot's comments on pull request #511 (a held document in a host that is not measured)

# Goal and why

Pull request #511 makes the app measure a held document also when its parent does not measure `SsrScreen` (a hidden view, for example). The review bot found two ways in which the server still gets no size while the parent is hidden, and one state write that the app does not see. Repair the three. A fourth comment is wrong, see "Facts".

# Size

Medium: about 60 lines of main code and 4 to 6 tests. The work is small, but it sits in commits that later commits build on, so the rebase needs care.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you change a document, and, if they are there, `rafaeltonholo-skills:kotlin-coroutines-guidance`, `compose-side-effects` and `review-compose-runtime-behavior`.

# Base

Branch `crew/346-part-3-notes` (fetch it, use its head, and write its full SHA in the report). It has the nine commits of #346 on `8cc24efb`. Your work branch: `crew/511-hidden-host`, made from it. Do not push to any other work branch.

# Read first

- The design of #346: `git show origin/crew/cloud-briefs:346/design.md`, "Question 4" and slice 3.
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PendingMeasure.kt`, `PendingHost.kt`, `PendingScreen.kt`, and in `internal/measure/` `StateWrites.kt`, `MeasuredSizes.kt`, `MeasureCollector.kt`.
- `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreenNotMeasuredTest.kt`, the tests this work adds to. `GoneHost` there is the hidden parent.

# Facts

I read these in the Compose 1.13.0 sources (`SubcomposeLayout.kt`, `LayoutNode.kt`, `Snapshot.kt`). Check them there before you build on them.

1. `SubcomposeLayoutState.precompose` does nothing when a layout already uses the slot. The handle then has `placeablesCount == 0` and `premeasure` does nothing.
2. `Remeasurement.forceRemeasure()`, which a `RemeasurementModifier` gives you, measures its node again with its last constraints, also when its parent is not measured. It needs a node that was measured before. A slot that a layout uses is always in such a node. Lazy lists use the same call.
3. `PrecomposedSlotHandle.premeasure` may be called again on the same handle. It measures what is marked as pending below the slot.
4. A node that read `measureRound` is marked as pending only after the apply notification reaches it. Another thread can take that notification, and then the mark arrives a little later (first finding of `git show origin/crew/report-346-part-3-review:cloud-report.md`, or ask the design if that branch is gone).
5. `Snapshot.registerGlobalWriteObserver` callbacks run inside Compose's own lock (`GlobalSnapshot`, `sync { globalWriteObservers.fastForEach { it(state) } }`), and removing the observer takes the same lock. So two writes can not race on the list in `StateWrites.kt` today. The bot's comment 5013037179 is wrong for the code as it is.
6. `Snapshot.registerApplyObserver` callbacks run outside that lock, on the thread that applies. If you add one (item 3), the list needs to be safe for threads.

# What to do

Test first for each item. Each new test must be red on the base.

1. The next document in a slot a layout already uses. Case: revision 2 is held and a normal layout measured it, the parent then stops measuring, revision 3 arrives. Today revision 3 is composed and never measured, so its sizes are not sent until the parent shows again. Wanted: its sizes are reported and it is answered while the parent is hidden.
2. A component that changes its own state after it was measured. Case: `given a host that stopped measuring, when a component grows from an effect, then its old size is not used` in `SsrScreenNotMeasuredTest`. Today nothing is reported until the parent shows again, and the test accepts that. Wanted: the grown size is reported while the parent is still hidden, and the old size is never sent. Change that test and its sibling "given a live screen a frame behind" to ask for this. The same must hold for a document that was measured on arrival (`follow`) and then waits.

   A way that should do both 1 and 2, not tried: `composeHeld` goes on after its first measure. When the slot is in use by a layout, or when sizes were dropped, it waits for the next frame (`withFrameNanos`) and then measures again: `premeasure` on the handle it holds, or `forceRemeasure()` on the host when a layout has the slot. It does not track writes in that round and drops nothing, which is what the normal frame path does. When sizes were dropped and none is recorded after that (fact 4), it tries again in the next frame, at most 3 frames in all, and then stops: an endless loop would keep the phone awake.

   Two things to keep. A document that a visible host measures must not take a frame longer than it does on the base. And a component that writes state in every frame (an animation) must still get a size reported.
3. A write inside an app's own `Snapshot.withMutableSnapshot`. `statesWrittenWhile` does not hear it, and `StateWritesTest` says so on purpose. Wanted: it returns that state too. Add an apply observer next to the write observer, and keep the states in a `kotlin.concurrent.atomics.AtomicReference` with an immutable list (`internal/document/ComponentSlots.kt` already uses that package), because of fact 6. No `java.util.concurrent`, no `synchronized`. Change the test that says "nothing is returned". Add one that writes from several threads and expects no exception and no lost state.

   The risk: compositions also run in mutable snapshots, so the app may now see writes that are not from a component, and confirm fewer documents on arrival. Measure that with a throwaway probe: 200 matching documents that arrive one after another while the live screen has a running animation, and 200 without it. Count how many are shown on arrival before and after this item. If the count goes down, do not land item 3: leave the code as it is, keep the test that documents the limit, and give both numbers in the report.

# Commits

Fold each change into the commit it belongs to and keep all titles and the order. Items 1 and 2 belong to `fix(consumer): measure a held document also without a measure pass` and `fix(consumer): drop the sizes of a held document measured before a state write`. Item 3 belongs to `refactor(consumer): record the states written while a block runs`. If the parts that need `follow` can only live in `perf(consumer): measure and decide on a pending document when it arrives`, put them there. That commit must stay at 1,200 changed lines or less. The first three commits, up to `test(consumer): show a confirmed document on a device before its report leaves`, are pull request #483 and must keep their SHA.

Each commit must build and pass its tests alone. One line messages, no trailer, author and committer as `common.md` says.

# Documents

Rule 3f of `specs/001-consumer-catalog-bridge/contracts/messages.md`, `specs/001-consumer-catalog-bridge/design/R20-measuring-on-arrival.md` and `docs/limitations.md` describe the old limits (a document after a rejected one, a component that grows while the host is not measured, a write in a mutable snapshot). Make each sentence true again, in the commit that changes the behaviour or in the one that already touches that file. `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md` and the KDoc of the changed files too.

# Commands

- For each changed commit, from the first one you change: `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest :contract-tests:detekt --continue`.
- New tests, 20 times each on the head, with `--rerun` or in a loop inside a throwaway test. None may fail.
- On the head: `./gradlew build -x functionalTest --continue --configuration-cache` (one known failure as root, `common.md` names it), `python3 .ai/scripts/check-links.py`, `python3 .ai/scripts/sync-agents.py --check`.

# Done

- Each new or changed test with its name, its failure on the base and its pass on the head.
- For each item one break that turns its test red (for example: take out `forceRemeasure`, take out the second measure, take out the apply observer).
- The probe of the first review again: a background thread that loops `Snapshot.withMutableSnapshot {}` with no sleeps, a card that grows from an effect, 3,000 rounds. 0 wrongly shown and 0 reports of the old size.
- The two counts of item 3.
- `git diff --stat` per commit, with the changed line count.

# What could go stale

`git grep -n "only a layout of the host\|does not hear\|not measured\|mutable snapshot" consumer/src docs specs .ai`. Read each hit.

# Out of scope

The producer, public API, `tasks.md`, phone checks, other sizes of the off-screen tree while the host is hidden (a component that changes long after its size was reported is measured when the host shows again, as today).

# When stuck

If the way in item 2 does not work, try one other way that fits inside `internal/screen`. If that one fails too, push what works, and describe both tries with their output in the report. If a repair makes a document show before its last size is known, stop and say so.

# Report

`crew/report-511-hidden-host`, file `cloud-report.md`, as `common.md` says: the head you started from, the new head, the commits with their line counts, one part per item, commands with exit codes, an answer of two or three plain sentences for each of the four bot comments (5013037157, 5013037168, 5013037179, 5013037188), and anything you noticed and left alone.
