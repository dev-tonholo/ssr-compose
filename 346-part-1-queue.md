Crew role: worker · Dispatched by: engineering-manager · Item: #346 (part 1: a report that replaces the one that confirmed the screen)

# Goal and why

Pull request #483 shows a confirmed document as soon as its sizes are queued, and no longer waits until they are sent. A review bot found a case that this opens. The app now draws the document while the sizes that confirmed it can still wait in the queue. If a component then reports another size for the same document, the new size replaces the old one in the queue. The server never gets the size that confirmed the document, only the newer one and then the acknowledgement `shown = true`.

# Size

Medium: one class of the consumer's session and its tests. The order of messages between app and server depends on it, so read the rules before you change anything.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you touch the order of the messages.

# Base

Branch `perf/346/show-when-queued`, head `bb47e43d`, three commits on `main` at `0704249c`. Your branch: `crew/346-part-1-queue`, made from that head. Add your work as new commits on top. Do not change the three commits.

# Facts

- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ReportQueue.kt`: `add` keeps one waiting measurement for each component id, the latest. `acknowledge` queues the acknowledgement behind the measurements that wait at that moment.
- `SessionDocuments.kt`, same folder: `confirm(revision)` moves the document from pending to shown. `handled(revision, shown)` queues the acknowledgement later, after the draw. A new size can arrive between the two, and also after the acknowledgement was queued and before the measurements are sent.
- On the server, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/ReportApplier.kt`: `applyOne` takes a component out of `unconfirmed` when a report equals the frame, and puts it in when it does not. `applyAcknowledgement` treats `shown = true` as shown only when `unconfirmed` is empty. If not, it asks for a correction, and `rounds.onFrameShown()` is not called.
- `MeasuringRounds.kt`, same folder: only `onFrameShown()` and `reset()` clear the count of rounds. A component whose size keeps changing, such as one that animates its height after it is shown, could then reach the limit of rounds on a slow connection although every document was shown. That is my reading of the code. Prove it or refute it.
- `specs/001-consumer-catalog-bridge/contracts/messages.md`, rules 3b, 3f and 13, and `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md`.

# First step: show what goes wrong

Write a test with a real producer and a real consumer session, as the tests in `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/` do. Hold the consumer's send, let a pending document be confirmed, report another size for the same component, then let the send go. Write down which messages the server got, how many `Screen` messages followed, and whether `LayoutNotSettled` is ever sent when this repeats for 20 updates in a row. Do the same on `main` at `0704249c`, where the document is shown only after the report was sent.

If the server ends with the same messages and the same number of documents in both versions, and no repeated case reaches the limit, then the finding has no effect: change no production code, keep one test that proves it, and say so in the report.

# If it goes wrong: what to build

The measurements that wait when `confirm(revision)` runs belong together. They go out first, in one message, unchanged by what is reported later. The acknowledgement of that revision follows them. Sizes reported after the confirm wait in a second group and go out after the acknowledgement, with the normal pacing.

- Keep it inside `ReportQueue`, with one new function that `SessionDocuments.confirm` calls.
- `clear` and `clearKeepingAcknowledgement` keep their meaning for both groups: a new document drops the reports of the old one, unless the acknowledgement waits behind them.
- `awaitSent` still ends when everything that was queued at that moment was sent or dropped.
- `queuedGenerations` and `markSent` in `SessionDocuments` must stay right for a component that is in both groups.
- With nothing waiting at the confirm, the queue behaves as today.

# Tests first

1. The case of the finding: the size that confirmed the document goes out, then `ScreenApplied(shown = true)`, then the newer size.
2. The newer size arrives before the acknowledgement is queued, and after it is queued.
3. A second component reports for the first time after the confirm: it goes in the second group.
4. A new `Screen` arrives while both groups wait.
5. A problem replaces the document while both groups wait: the acknowledgement keeps its value and the group before it still goes out.
6. The same newer size reported three times goes out once.

Break the code for each one and see it fail for its own reason.

# Also fix

`messages.md`, rule 13, the sentence about `ScreenUnavailable`. Today it promises `shown = false` for every held frame whose acknowledgement has not left. There are two cases. A frame that the app is not done with gets `shown = false`. A frame that was already drawn, whose `ScreenApplied` with `shown = true` only waits for its report, keeps `shown = true` and still goes out after that report. `ConsumerSessionConfirmedShowTest` shows the second case. Give this its own commit, `docs(spec): say which acknowledgement a held screen gets`.

If you build the two groups, say in rule 3b, in one or two sentences, that the sizes that confirmed a document are sent before its acknowledgement, and later ones after it.

# Commands

- `./gradlew :consumer:jvmTest :consumer:detekt :contract-tests:check --configuration-cache` while you work
- the full check of `common.md`, once, on the last code commit
- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`

# Commit messages

- `fix(consumer): send the sizes that confirmed a screen before newer ones`, only if you change production code
- `test(contract): ...` for the proof, if it stays in its own commit

# Out of scope

Deciding the show when the measurement arrives (another branch does that), the producer, the pacing rules, anything about devices.

# When stuck

If the order you need cannot be kept without changing the producer or the messages, stop and describe the case with its messages.

# Report

As in `common.md`, plus the table of messages for both versions.
