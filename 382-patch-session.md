Crew role: worker · Dispatched by: engineering-manager · Item: 383-patch-session

# The consumer shows a patch (#383, T144, slice 3, second pull request)

## Goal and why

The consumer still treats a `ScreenPatch` as unreadable. This task makes the session use it: it puts the patch on the shown document, shows the result or holds it aside, and answers `PatchNotApplied` when it cannot. The user keeps the last correct screen in that case.

## Size and reason

Complex. The rules about the document aside, the waiting answer and the count of bytes are easy to get wrong, and each has its own test in the design.

## Skills

`build-and-verify` for every build and test. `system-architecture` before you judge a boundary. Follow the rules in `common.md` on tests first, clean code and coroutines. If you have them: `kotlin-coroutines-guidance` and `kotlin-flow-state-event-modeling`.

## Facts and decisions

- Base: commit `b83e9bbe0de1b73dab62ee4f021b909da5963c85` on branch `crew/base-383` (`git fetch origin crew/base-383:refs/remotes/origin/crew/base-383`). Your branch: `feat/383/patch-session`. The base has the two messages, `BuiltBytes`, `IndexedDocument` and the assembly that gives a `ReconcileResult` from the held `AppliedDocument`, a `DocumentPatch`, the density and `pending` (`PatchedDocumentAssembly.assemble` in `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/PatchedDocumentAssembly.kt`; it throws `PatchDoesNotFitException`). Another worker makes the producer send patches at the same time, so stay out of `producer`.
- The design is `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`. The owner approved it. Read whole: "Consumer" under "Data flow" with "While `PatchNotApplied` waits", "What the device holds", "The size rule", "Slice 3". The design decides. If the code cannot follow it, stop and report.
- All paths below are under `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/`.
- `ConsumerSession.kt`: `Conversation.receive` gets only the message today. `Connection.firstProblem` has the frame as a `ByteArray` and maps it, so the length has to travel with the message from there. `onScreen` waits for the frame before with `awaitHandled(previousScreenRevision)`, decodes and then calls `holdAside` or `replace`. `decode` repeats its work when `documents.held` or `shownDocument` changed meanwhile.
- A patch takes its base from the shown state, `SessionState.Showing` with `revision == base`, and never from `documents.held`, which can be the document aside.
- A patch that is refused changes nothing: `previousScreenRevision`, `answers`, the state, the frame that `HandledFrames` waits for. The whole `Screen` that follows has the same revision as the refused patch.
- When the shown document changed while the patch was applied, answer `PatchNotApplied`. Do not repeat the work, as `decode` does for a whole `Screen`.
- The result goes on as a whole `Screen` does. A pending one needs `changedIds` (`componentIdsDifferingFrom`), as in `decode`. The fonts of a patch are those of the shown document it starts from: `SessionState.Showing.fonts`. A patch has no font version, so do not call `stateLed.fontsChanged`. A patched document can name a family those fonts lack, so it goes through `firstFamilyMissingFrom` as a whole one does. Look only at the changed nodes for that when the function allows it, and say in the report what you did.
- `SessionState.Showing` and `PendingDocument` each hold a `BuiltBytes`. `SessionDocuments.confirm` copies it from the pending document to the shown one. A whole `Screen` starts with its frame length, a patch adds its own to those of the shown document.
- `SessionDocuments.pendingChanges`: `holdAside` and `replace` add it to the changes of the next document. For a patch neither may do that, since a patch counts its changes from the shown document. One part stays: the left component ids of a patch are its own, those in `pendingChanges` and the component ids of the document aside, without each id that is a component of the new document.
- `ReportQueue.kt`: at most one waiting `PatchNotApplied`. It goes out before the waiting reports and the acknowledgement, outside the limit of 20 messages per second and with no number in `QueueProgress`. The table in "While `PatchNotApplied` waits" says when it stays and when it is dropped: `clear` drops it, `clearKeepingAcknowledgement` and `dropWaiting` do not. A send that is being held by the connection must not lose it.
- `PatchNotApplied` is encoded in the decoding context as other reports are (`encodeReport`).
- A `false` `measurable` is not a reason for `PatchNotApplied`. `SsrScreen` calls `reportUnreadable` for it.

## Files to change

- `ConsumerSession.kt`, `SessionState.kt`, `PendingDocument.kt`, `SessionDocuments.kt`, `ReportQueue.kt`. Put the step from a patch to a result in a file of its own when `ConsumerSession.kt` would grow by more than about 60 lines.
- New test: `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSessionPatchTest.kt`, and a second file if it gets long. Use `Harness.kt`, `FakeConnection.kt`, `HeldDispatcher.kt` and `SessionTestValues.kt` there.
- `specs/001-consumer-catalog-bridge/contracts/messages.md`: rule 17 loses "Not built yet (T144)." and keeps "The producer's part is not built yet (T143).". The row of `PatchNotApplied` loses "Not built yet (T144): no consumer sends it.". The line under "Sending only what changed" becomes "Not built yet (T143): the consumer applies the message, and no producer sends it.". The sentence before rule 15 ends with "Not built yet (T143)." in place of "Not built yet (T143, T144).".
- `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`, first paragraph after the title: say that the consumer applies a patch and that no producer sends one yet.

## Example

The screen shows revision 41 with a text and a component. The document of revision 42 was declined and is aside. A `ScreenPatch(revision = 43, base = 41, pending = false)` that changes the text arrives. The session shows revision 43 with the new text, the component keeps its state, and nothing of revision 42 is on it. A `ScreenPatch(revision = 44, base = 42, ...)` gets the answer `PatchNotApplied(revision = 44)`, and revision 43 stays on screen.

## Commands

- `./gradlew :consumer:jvmTest --tests '*ConsumerSessionPatchTest'` while you work. A pass is exit 0.
- `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:check` on each commit.
- The full check of `common.md` once, on the last code commit.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

- The tests 1 to 8 and 10 to 17 of the table in "Slice 3" exist with the names of the design. Each was seen red before the code and red again with the break the table names. Give the failed assertion of each in the report. The paragraph under the table says how tests 5 and 10 to 17 are set up. Follow it.
- The new test class passes 20 times in a row.
- The existing session tests pass without a change of what they assert.
- At most 1,200 changed lines.

## What could go stale

The KDoc of `ConsumerSession`, `SessionDocuments`, `ReportQueue` and `PendingDocument` describes whole screens only. Read each and correct what is wrong now, short.

## Out of scope

Everything in `producer` and `core`, `docs/limitations.md`, the skill, the ADR, figures from a phone. No event for the server developer.

## When stuck

Two tries on the same problem, then stop and write what you saw into the report.

## Report

As `common.md` says, `crew/report-382-patch-session`.
