# Review of 387-session-trigger

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs crew/base-387-trigger:refs/remotes/origin/crew/base-387-trigger feat/387/session-trigger:refs/remotes/origin/feat/387/session-trigger crew/report-387-session-trigger:refs/remotes/origin/crew/report-387-session-trigger`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `387-session-trigger.md`
   - work branch: `feat/387/session-trigger`
   - head: bd49d952
   - base: d71d576c on `crew/base-387-trigger` (it joins #486, #105 and the reading of remote clicks, all reviewed already; review only the two commits after it)
   - review name: `387-session-trigger-review`, so your report branch is `crew/report-387-session-trigger-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

The size (822 lines, over the 600 of the brief) is accepted.

# Look at these points first

1. Security: the action ID and the number of messages come from an app nobody trusts. Try IDs that were never sent, IDs of an older frame, of another screen and of another session, an ID over the limit, a frame full of triggers, and triggers before the first screen, while a screen is opening and after it closed. Nothing may run that the open screen does not offer, and nothing may stop the session.
2. The wake signal: `offerTrigger` sends to the trigger channel and then wakes; `takeAll()` clears the signal, `takeTriggers()` runs right after it. Look for an order of events where a trigger waits with nobody waking the loop. Prove it with a test with real threads if you can.
3. `runClick` renders while the send window is full. ADR 0039 and SC-021 say that the producer does no rendering for a screen whose device has not acknowledged its last update. Up to 100 triggers give up to 100 renders in one pass, on the one scene thread that all screens share. Measure the time of 100 queued triggers on a screen of 1,000 rows where each one changes one text, and say how long the other screens wait.
4. `remoteActions()` walks the whole document for each frame that is sent. Measure it for 1,000 rows of eight nodes, with no click and with a click on each row.
5. The offered IDs are those of the latest frame that was sent and not of the one the device shows. A tap on the older frame, still on the way, can meet a node ID that now belongs to something else. Can Compose use a semantics ID again inside one scene?
6. A lambda that throws, one that writes and then throws, one that throws `CancellationException`, one that blocks for 10 seconds, and one that starts a coroutine. For `CancellationException` the screen stops today. Say what it would take to report it as `ActionFailed` when the session goes on. It must not swallow a real cancellation of the screen.
7. Two triggers in one pass where the first removes the node of the second.
8. `Measurements.kt`: `componentSlots` now uses the shared walk. Same result, also for components in slots and in every variant of a switcher.
9. `messages.md` rules 4 to 7b and `producer-api.md` say what the code does.
