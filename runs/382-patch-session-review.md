# Review of 382-patch-session

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/383/patch-session:refs/remotes/origin/feat/383/patch-session crew/base-383:refs/remotes/origin/crew/base-383 crew/report-382-patch-session:refs/remotes/origin/crew/report-382-patch-session`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The values your task needs:
   - item brief: `382-patch-session.md`
   - work branch: `feat/383/patch-session`
   - head: 10cdbeed323e4833aa91db2f70f2a38463fff778
   - base: b83e9bbe0de1b73dab62ee4f021b909da5963c85 on `crew/base-383`
   - review name: `382-patch-session-review`, so your report branch is `crew/report-382-patch-session-review`

The skills for this review: `build-and-verify`, `system-architecture`, and if you have them `kotlin-coroutines-guidance` and `kotlin-flow-state-event-modeling`.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. The build plugins and the TestKit home need it too.

The base was reviewed on its own and gets small repairs at the moment. Do not report faults of the base. The design, `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`, is approved. The producer does not send patches yet, another worker builds that.

# Look at these points first

1. A session under random traffic. Write a throwaway test that drives `ConsumerSession` with the fakes of the delivery and a producer you simulate: whole screens and patches, `pending` true and false, confirms, declines, a second patch before the answer, a base that is not on screen, a retry, a screen that is unavailable, a missing font family, a density change while a patch is decoded. After each step the shown document must equal the one your producer thinks the device holds, and each patch must get exactly one of: shown, held aside, `PatchNotApplied`, or a mismatch. At least 200 seeds of 100 steps.
2. A refused patch changes nothing: `previousScreenRevision`, `answers`, the state, the frame that `HandledFrames` waits for, the document aside, the waiting reports and the acknowledgement. Prove it for a refusal that comes before the decode, inside it, and after it because the shown document changed.
3. `PatchRefusal.take()` clears the answer before `send` has returned. What happens when the connection holds the send, and the session is then retried, ends, or the scope is cancelled? The table "While `PatchNotApplied` waits" says what must stay and what must go.
4. The left component ids of a patch: `countedFromShown` in `SessionDocuments.kt`. Try three declined documents in a row, each with a component of its own, then a patch that is shown, and one that is held aside and then confirmed. No component state may be forgotten that is still on screen, and none may stay that is on no document.
5. The size rule: the sum of `BuiltBytes` after a chain of patches that are shown, held aside, confirmed and declined. It must be the sum of the producer in the same case. `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/HeldDocument.kt` has that side.
6. What runs on the main thread for a patch of one changed text on a screen of 10,000 rows, from the frame to the published state? Name each walk over every node or every component, `aside?.componentsById?.keys` and `patched.componentsById.keys` in `countedFromShown` among them. A walk there that a whole screen does not have is a finding.
7. The flag `isPatched` goes through `publish`, `replace` and `holdAside`, and each of the two branches on it. Say if there is a simpler shape that does not add a type, and if it is worth it.

# Limits

Do not run the full build, only `:consumer:check` and `:contract-tests:check`. The engineering manager runs the rest. Nothing needs a device.
