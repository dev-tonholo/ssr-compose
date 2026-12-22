Crew role: worker · Dispatched by: engineering-manager · Item: #346, slice 1 of 4

Goal and why
When the server changes a screen and no app component changes size, the app shows the change only after its size report left the phone. That wait costs about 9 ms, often a whole frame. Show the document as soon as the report is in the queue. The report still leaves before the acknowledgement, so the server sees no difference. The owner approved this on 2026-12-21 (option B).

Size and reason
Medium: few lines of code, but it is the rule that decides when a screen is shown, with many tests and contract texts around it.

Skills
- `superpowers:test-driven-development`, `superpowers:verification-before-completion`
- `kotlin-coroutines-guidance`
- `write-clean-code`
- `build-and-verify` (repo skill)
- `superpowers:systematic-debugging` when a test fails and you do not know why

Facts and decisions
- You are in a new worktree made from `main` at `32636dd5`. Run `git log -1 --format=%h` and `git status --porcelain` first. Stop and ask if they differ.
- Read `AGENTS.md`, `.ai/guidelines.md`, and in `.ai/rules/`: `testing.md`, `code-style.md`, `git.md`, `architecture.md`, `documentation.md` if it exists.
- The design is `346/design.md`. Build only "Slice 1: show when the report is queued". An architect is editing that file now for slice 3. If its slice 1 text and this brief differ, this brief wins.
- All code paths below start at `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/`.
- Today `SessionDocuments.confirm` (`internal/session/SessionDocuments.kt:95`) suspends in `reports.awaitSent(since = pendingQueueMark)`, checks again, publishes the shown state and calls `clearReports()`. With the new rule the report is still in the queue when it publishes, so `clearReports()` there would throw the report away.
- The report for a revision is queued before `confirm` is called: `MeasureCollector.collect` flushes first and calls `onFirstFlush` after it (`internal/measure/MeasureCollector.kt`), and `PendingScreen.kt:113` calls `confirmed` from there. Keep that order.
- `ReportQueue.acknowledge` numbers the acknowledgement after the reports waiting at that moment, and `sendPaced` sends from one loop. That is what keeps the report ahead of `ScreenApplied`.
- A send that fails ends the conversation, and the session replaces the document with a problem.

The change
1. `internal/session/SessionDocuments.kt`: `fun confirm(revision: Long)` no longer suspends, no longer waits and no longer clears the queue. It keeps its first check: `revision` is the pending one and is not answered yet. `pendingQueueMark` goes away. In `sendReports`, `isPending` becomes `{ revision -> handledFrames.unansweredRevision == revision }`, so the report of a document just shown is not held back for 50 ms. The limit of 20 per second stays.
2. `internal/session/ConsumerSession.kt:127`: `confirmPending` no longer suspends.
3. `internal/session/ReportQueue.kt` and `QueueProgress.kt`: `awaitSent()` and `awaitSettled()` lose `since` and their result. Remove what only served the result: `position`, `markNotSent`, `lastNotSent`, and whatever else nobody reads after that. Search before you remove each one.
4. `SsrScreen.kt:130`: `ScreenReports.onConfirmed` becomes `(Long) -> Unit`.
5. Update the KDoc of what you changed: one or two short sentences that say what it is for.

Tests first, in `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSessionConfirmedShowTest.kt`
1. `given a pending document whose report is still being sent, when confirmed, then it is shown at once`. Break: wait for the send in `confirm`.
2. `given a confirmed document shown before its report left, when handled as shown, then the report is sent before ScreenApplied`. Shorten the name if it passes 120 characters. Break: call `clearReports()` in `confirm`; the report is then missing.
3. `given a confirmed document whose report fails to send, when the send throws, then ConnectionEnded replaces it and no ScreenApplied is sent`. Shorten the name. Break: send the acknowledgement before the waiting report in `sendPaced`.
4. `given a report sent less than 50 ms ago, when a document is confirmed, then its report is sent without waiting`. Break: keep the old `isPending`.

Tests that hold the old rule
- `ConsumerSessionConfirmedShowTest`: lines 34, 97, 159, 213 and 246. `ConsumerSessionPreparedConfirmationTest`: lines 269, 301, 328 and 358. They hold the send and expect no show. For each one, either turn it into what the new rule says for the same situation, or remove it when a test above already covers it. Keep the situations: a problem, a retry, a decline and a mismatch that arrive around a confirm must still never bring back or show the wrong document.
- `ReportQueueTest`: lines 309, 327 and 360 test the result that goes away. Keep a test that the wait ends when a report is dropped and when its send fails.
- List every one in your report: old name, what happened to it, and why nothing is lost.

Text to land, word for word, in the same commit as the code
- `specs/001-consumer-catalog-bridge/contracts/messages.md:90`, first sentence of rule 3b: `The consumer shows a `pending` document only after it measured every component the document marks `measured = false`, queued their sizes for that revision, and each one measures exactly the box and the slot spaces the document gives it (rule 3f).`
- Same file, line 95: `- The consumer queues `ComponentMeasured` for that revision with those components, and then shows the document. It does not wait for that message to leave. That message always leaves before `ScreenApplied` with `shown = true`, which the consumer sends after it drew the document (rule 13).` Keep the line's indentation.
- Same file, line 84, added at the end of the paragraph: `Rules 3b and 3f changed on 2026-12-21 for SC-019: a confirmed document is shown once its report is queued, not once it has left. What a confirmed document is, and what `ScreenApplied` says, did not change.`
- `specs/001-consumer-catalog-bridge/contracts/consumer-api.md:45`: replace `is shown as soon as those sizes are sent, with no second document (rule 3f)` with `is shown as soon as those sizes are queued to be sent, with no second document (rule 3f)`.
- `specs/001-consumer-catalog-bridge/research.md:1828`, invariant 8: replace `was measured and reported for that revision` with `was measured, and its report queued, for that revision`, and `draws nothing before its report left` with `draws nothing before its report was queued`.
- Same file, line 3752, invariant 5: replace `only after its report left` with `only after its report was queued`.
- `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md`: add `Amended on 2026-12-21 for SC-019, with the owner.` at the end of the Status line. Add this paragraph at the end of "Decision": `Amended on 2026-12-21 for SC-019 ([#346](https://github.com/dev-tonholo/ssr-compose/issues/346)). The device shows a confirmed document when its report is queued, not when it has left. The "reported size" of FR-076 is read this way: the report is queued ahead of the acknowledgement, and the producer acts only on the acknowledgement. The cost: if the connection ends in between, the user sees the right document for a moment and then the problem screen.`
- `.ai/skills/system-architecture/SKILL.md:45`: replace `shows it after its reports for that revision have left (rule 3b)` with `shows it once its reports for that revision are queued (rules 3b and 3f)`. Then run `python3 .ai/scripts/sync-agents.py` and commit what it changes, if anything.
Leave `measurements.md:883`: it says how a past run was measured. Leave dated sentences about what was true on 2026-12-16.

Commit
One commit: `perf(consumer): show a confirmed document once its report is queued`. If a clean preparation step helps the review, such as removing the unused result of the wait, put it in a second commit after it: `refactor(consumer): drop the unused result of the report wait`.

Commands, from the worktree root
- While you work: `./gradlew --no-daemon :consumer:jvmTest --tests '*ConsumerSession*' --tests '*ReportQueueTest' --tests '*ConfirmedShow*'`
- On each commit alone: `./gradlew --no-daemon :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest`
- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py`
The engineering manager runs the full `build`, `check --configuration-cache` and the device tests.

Done, with the proof for each
1. The four new tests were red for the reason named and are green now.
2. The nine old session tests and three queue tests are accounted for, one by one.
3. `git grep -n "awaitSent(since\|pendingQueueMark\|markNotSent\|lastNotSent" -- consumer` finds nothing.
4. `ConfirmedShowContractTest` and `ConfirmedShowUiTest` pass without an edit. If one needs an edit, ask first.
5. `git status --porcelain` prints nothing.

What could go stale
`git grep -n -i "report left\|reports leave\|reports have left\|report leaves\|after its report" -- consumer specs docs .ai`: every hit must still be true, or be a dated record. Report any in a file this brief does not name.

Out of scope
Slices 2 to 4: `PendingScreen.kt`, `MeasureCollector.kt`, a slot for the pending screen, measuring on arrival. Another worker builds slice 2 now, also from `32636dd5`, and also edits `SsrScreen.kt`. Keep your edit there to the one line. `tasks.md` belongs to the engineering manager.

Report, in `worker_done`
DONE or BLOCKED, the head, `git log --format='%h %G? %s' 32636dd5..HEAD`, changed files, each command with its exit code, the red output, each break with the assertion that failed, the table of old tests, skipped checks with reasons, the worktree path, and what slowed you down.

