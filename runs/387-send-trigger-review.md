# Review of 387-send-trigger

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs crew/base-387-send:refs/remotes/origin/crew/base-387-send feat/387/send-trigger:refs/remotes/origin/feat/387/send-trigger crew/report-387-send-trigger:refs/remotes/origin/crew/report-387-send-trigger`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `387-send-trigger.md`
   - work branch: `feat/387/send-trigger`
   - head: 954c51b8121913150c8d0b60b570a3871bd7aef8
   - base: fde11232 on `crew/base-387-send` (the sending change of #343 with the drawing of remote clicks on top, both reviewed already; review only the one commit after it)
   - review name: `387-send-trigger-review`, so your report branch is `crew/report-387-send-trigger-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Threads. `ConsumerSession` lives on the main thread (ADR 0040) and messages leave in `decodingContext` through one `MessageSender`. The new loop runs with `launchSending(context = decodingContext)` and reads a channel that the main thread fills and `clear()` empties. Look for a tap that is lost, sent twice or sent in another order, also when a conversation ends while the loop holds a tap it already took out of the channel.
2. A tap of an ended conversation must never leave in the next one. Try it: a tap waits behind a held send, the connection ends, the app is introduced again. Look at the moment between the end and `onAccepted()`, when the screen may still be `Showing`.
3. The bound: 32 waiting taps plus the one on its way. More taps are dropped without an error and without holding up the main thread.
4. `endingOf` moved out of the class into an extension on `SessionDocuments`, because of the detekt limit. Its behaviour must be the same as on the base, also for a report about a screen that is no longer held.
5. Recomposition: `LocalRemoteClick` is a static composition local. `ScreenReports.onRemoteClick` must be the same function on every recomposition of one session, or the whole screen is composed again. Check it with a count of composed nodes for two documents that differ in one text.
6. A tap costs the main thread nothing that a user can feel, and a screen without a click costs nothing new.
7. The texts in `messages.md` and `T125-app-components.md` say what the code of this branch does, not more.
