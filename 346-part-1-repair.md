Crew role: worker · Dispatched by: engineering-manager · Item: #346, slice 1 of 4 (repair after the review)

# Goal and why

Slice 1 shows a confirmed document as soon as its size report is in the queue. Its review found one real fault: the acknowledgement of that document can leave without the report. Fix it, and three small things, inside the two existing commits.

# Base

Branch `crew/346-part-1`, commit `e5a218dc`, two commits on `main` at `32636dd5`: `70a05e93` (the change) and `e5a218dc` (a clean-up). Your branch: `perf/346/show-when-queued`, made from that head. It ends with the same two commits and messages, with your changes folded in: `git commit --fixup=<sha>`, then `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 32636dd5`.

Paths start at `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/`.

# The fault

1. A pending document is confirmed and shown while its report still waits, because the limit of 20 per second is reached or an earlier send is slow.
2. It is drawn and handled, so `ScreenApplied(shown = true)` is queued behind the report.
3. `ScreenUnavailable` or a mismatch arrives. `SessionDocuments.replaceWithProblem` calls `replace(keepAcknowledgement = true)`, which calls `ReportQueue.clearKeepingAcknowledgement`. The report is dropped, the acknowledgement no longer waits for anything, and it leaves alone.

This breaks `specs/001-consumer-catalog-bridge/contracts/messages.md` rule 3f: `ComponentMeasured` always leaves before `ScreenApplied` with `shown = true`.

# The fix

The rule: a waiting report that an acknowledgement waits behind is never dropped alone. Both leave, or both are dropped.

- `clearKeepingAcknowledgement` keeps the waiting reports when an acknowledgement waits behind them, and drops them as today when none does.
- `sendPaced` drops a report whose revision is not current. It must not do that either while an acknowledgement waits behind it.
- `clear`, used when the conversation starts again or another document replaces this one, still drops both.
- Careful: `SessionDocuments.clearReports` also empties `queuedGenerations`, and `markSent` reads it with `checkNotNull`. A kept report would crash there. `replace` has already cleared `stateLed.components` at that point, so a report that outlives its screen must not write anything back into it. It is sent and marks nothing.
- The same rule holds for an acknowledgement with `shown = false`. Check what that changes in the existing tests of declined documents. If a test holds the old order on purpose, stop there, keep today's behaviour for `shown = false`, and explain it in the report.

# Tests first

In `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/`, in `ConsumerSessionConfirmedShowTest` and `ReportQueueTest`, with their helpers:

1. `given a shown document whose report still waits, when the screen becomes unavailable, then the report goes first`. Hold the connection's send so that an earlier acknowledgement is in flight. Then: a pending revision, its report, confirm, handled as shown, `ScreenUnavailable`, release. Assert the exact messages of that revision, in order: `ComponentMeasured`, then `ScreenApplied(shown = true)`. It is red on your base.
2. The same with a mismatch reported by a component, in place of `ScreenUnavailable`. Red on your base.
3. The same as 1, with the limit of 20 reports per second reached. Red on your base. The limit still holds: count the reports of any second.
4. `given a waiting report with no acknowledgement behind it, when a problem replaces the screen, then it is dropped`, unless an existing test already holds this. Name that test in the report.
5. A retry after the problem starts a new conversation and sends nothing of the old one.

Breaks: drop the reports in `clearKeepingAcknowledgement` always (1 and 2 red), drop reports that are not current always (1 or 3 red), read `queuedGenerations` with `checkNotNull` for a kept report (a crash), keep reports always (4 red), keep both in `clear` (5 red).

Then one check with the real producer in `contract-tests`, throwaway or kept if it is short and does not depend on time: the producer gets the report and the acknowledgement of a screen it has just made unavailable. It must ignore both without closing the session. Say what you saw.

# Small things from the review

- `ReportPacer.kt`: the value `shownWait` and the constant `SHOWN_REPORT_INTERVAL` have old names, now that the parameter is `isSpaced`. Rename both to match it. In `70a05e93`.
- `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md`, the paragraph that starts with "Amended on 2026-12-21": replace `the report is queued ahead of the acknowledgement, and the producer acts only on the acknowledgement.` with `the report is queued ahead of the acknowledgement and always leaves before it, and the producer sends no further `Screen` until the acknowledgement arrives.` In `70a05e93`.
- `specs/001-consumer-catalog-bridge/research.md`, invariant 25, which starts with "One lifecycle.": replace `is published only after the pending document's reports left and while its revision` with `is published only after the pending document's reports are queued and while its revision`, and `or whose session or confirm is cancelled,` with `or whose session is cancelled,`. In `70a05e93`.
- `ConsumerSessionConfirmedShowTest`, the test about a declined document whose answer does not wait: two conditions protect it, and it fails only when both are removed. Say in the report whether one of them is now needless. Remove it only if every test stays green and you can say in one sentence why it can never matter.

Leave `MeasureCollector.kt` alone, also its `suspend` parameter: another branch changes that file.

# Commands

- `./gradlew :consumer:jvmTest --tests '*ConsumerSession*' --tests '*ReportQueueTest' --tests '*ConfirmedShow*'`
- On each of the two final commits: `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest`
- The full check of the common rules on the last one
- `git range-diff 32636dd5..e5a218dc 32636dd5..HEAD`, and paste the summary lines

`ConfirmedShowContractTest` can fail on a busy machine with a missing `AppliedReceived`. Another run fixes that. If exactly that one fails, run it once more and say so.

# What could go stale

`git grep -n "acknowledgement still goes out\|acknowledgement still waiting to be sent is kept\|drops the waiting reports" -- consumer specs docs`: every KDoc and sentence left must be true.

# Out of scope

Slices 2 and 3, the producer, public API, any new wait or timer.
