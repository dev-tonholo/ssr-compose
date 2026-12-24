# Review of 382-send-patches-session

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/382/send-patches:refs/remotes/origin/feat/382/send-patches crew/base-383:refs/remotes/origin/crew/base-383 crew/join-patches:refs/remotes/origin/crew/join-patches crew/report-382-send-patches-session:refs/remotes/origin/crew/report-382-send-patches-session`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The values your task needs:
   - item brief: `382-send-patches-session.md`
   - work branch: `feat/382/send-patches`
   - head: 069a1582ccc00fc5ba85d163f327ac3134a5bdbf
   - base: b83e9bbe0de1b73dab62ee4f021b909da5963c85 on `crew/base-383`
   - review name: `382-send-patches-session-review`, so your report branch is `crew/report-382-send-patches-session-review`

The skills for this review: `build-and-verify`, `system-architecture`, and if you have them `kotlin-coroutines-guidance` and `write-clean-code`.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. The build plugins and the TestKit home need it too.

On the work branch 8 tests of `contract-tests` are red, because the consumer of that base cannot read a patch. This is known. `crew/join-patches` at `baa92f3d2` has the same three commits on top of the consumer that can. Another reviewer reads that consumer, and another worker writes the contract tests and the texts now. The base was reviewed and gets small repairs, so do not report faults of the base. The design, `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`, is approved.

# Look at these points first

1. The base of each patch is what the device shows. Drive the real session with a simulated device under random traffic: it shows, declines, answers `PatchNotApplied`, answers late, twice or with a wrong revision, opens the screen again, changes its viewport, device and fonts, and holds the connection so that a frame is still leaving. After each frame the device applies it to its own document. A patch must fit whenever the device kept to the rules, and both sides must hold the same document. At least 200 seeds of 100 steps.
2. `encodeWaiting` runs after each handled input in `Conversation.run`, when `sending == null`. Is there an order of events in which the whole screen waits for ever, goes out twice, goes out for a screen that is closed, or overtakes another message? Look at `handleNext`, `latestOpenWhileSending`, `unheldVersion` and `reject`.
3. The whole screen after `PatchNotApplied` goes out without `measurements.sending`. Do the reports the device sends for it still apply, and does the wait for its `ScreenApplied` end?
4. A hostile device: thousands of `PatchNotApplied`, for the patch in flight and for others, and one after each patch. What does it cost the server per message, and can it make the server send more than one whole screen for each change?
5. Threads. Finding, checking and encoding a patch run in the session's context, never on the scene thread (ADR 0021). `ScreenOutbox` and `HeldDocument` have no locks: prove that one coroutine at a time uses them.
6. Memory. `waitingWhole` holds a `ScreenFrame.Sent`. Is there a state in which the session holds three documents, and for how long?
7. The worker's open question: nothing covers the one call of `openingScreen` in `Conversation.open` for its effect on the base. Find a test that fails when `forget()` is left out of `openingScreen`, or say why none is needed.
8. On `crew/join-patches`, run `./gradlew :contract-tests:check :producer:check :consumer:check --configuration-cache`. All must pass.

# Limits

Do not run the full build. The engineering manager runs it. Nothing needs a device.
