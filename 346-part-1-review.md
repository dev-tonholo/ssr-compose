Crew role: reviewer · Dispatched by: engineering-manager · Item: #346, slice 1 of 4 (show a confirmed document once its report is queued)

# Goal and why

Review two commits you did not write. They sit on the path every screen update takes in every app. The app used to wait until its size report had left before it showed a confirmed document. Now it shows the document as soon as the report is in the queue.

# Base

Branch `crew/346-part-1`: base `32636dd5`, head `e5a218dc`, two commits. You change nothing, so you have only the report branch, `crew/report-346-part-1-review`.

# Read first

In the branch `crew/cloud-briefs`: `346/design.md`, the sections "Question 3", "Constraints", "Invariants" and "Slice 1: show when the report is queued". `346/brief-part-1.md` is what the worker was asked to do. The design and the notes point to some files under `.crew/`. You do not have them and do not need them.

`346/deviations.md` has the two places where the engineering manager accepted something else than the design. They are decisions, so do not report them as such, but do try to break them.

# Try to break each of these

1. The order on the wire: the report of a revision always leaves before `ScreenApplied` for it, also when the report is held by the 50 ms spacing, by the limit of 20 per second, or when the frame is handled before the sender has taken the report.
2. The limit of 20 reports in any second still holds, now that a report that an acknowledgement waits behind skips the 50 ms spacing. Can a server that sends documents fast make the app send without limit?
3. A problem, a retry, a decline and a mismatch that arrive just before, during and just after a confirm: never the wrong document on screen, never an old one back, never two answers for one revision, never none.
4. The connection ends between the show and the send of the report: the problem screen replaces the document, and nothing is acknowledged.
5. A revision number used again by a new conversation after a retry.
6. Everything runs on the main thread as ADR 0040 says, and nothing suspends between the check and the show.
7. The tests that were removed or renamed. The list is in the commit itself: compare `git diff 32636dd5..e5a218dc -- consumer/src/commonTest consumer/src/jvmTest`. For each removed test, is its situation still held by another one? Prove the doubtful ones with a break.
8. The new tests: does each one fail for the reason in its name when you break what it protects? Do at least six breaks of your own choice, other than waiting in `confirm`.
9. The texts: `contracts/messages.md` rules 3b, 3f and 13, `contracts/consumer-api.md`, `research.md`, ADR 0039, `.ai/skills/system-architecture/SKILL.md`. Is every sentence true for this code? `git grep -n "report has left\|report leaves\|have left" -- specs docs .ai consumer` finds the ones that may be old.
10. Code rules in the common file, and each commit is one line, with no trailer.

# Commands

- `./gradlew :consumer:jvmTest --tests '*ConsumerSession*' --tests '*ReportQueueTest' --tests '*ConfirmedShow*'` for your breaks
- `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest` on each of the two commits
- The full check of the common rules on the head. Here you are also the one who runs it for the pull request.

# Verdict

First line of the report: exactly `PASS` or `CHANGES REQUESTED`. A critical, major or medium finding means `CHANGES REQUESTED`. Minor findings and nits do not block. Then the findings by severity, each with `path:line`, what goes wrong, how you saw it and the fix you want. Then one or two sentences for each of the ten points. Then what you did not check.

# Out of scope

Slices 2 and 3, phones, changing the code.
