# Review of 105-device-changes

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/105/device-changes:refs/remotes/origin/feat/105/device-changes crew/report-105-device-changes:refs/remotes/origin/crew/report-105-device-changes`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `105-device-changes.md`
   - work branch: `feat/105/device-changes`
   - head: c154dd2180840cade0fc8262422359d76760dd41
   - base: fb75ea90 on `main`
   - review name: `105-device-changes-review`, so your report branch is `crew/report-105-device-changes-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. `consumer.device` is written by the conversation and read in composition on the scene thread. Can a frame show the new values and be accepted with sizes that were measured for the old ones? Write a throwaway test with real threads and random waits, and run it 500 times.
2. Read what the real consumer sends when a phone turns: the order of `DeviceChanged`, the viewport and the sizes (`consumer/src/commonMain`). Follow that exact order through the new code, with the rate limit reached and not reached.
3. A device change while no screen is open, while a screen is opening, and right after the user opened another screen.
4. Can a flood of `DeviceChanged` messages make the producer do more work than the limit allows, or hold more than one value?
5. Is a screen without app components left alone when nothing it reads has changed, so no frame is sent?
6. Run `./gradlew :contract-tests:check` too. The consumer's own tests of device changes must still agree with the producer.

One more point, from the worker's report: with the real scene thread, a frame could be rendered after `contextChanged()` and before the new device value is written. Nobody tried it. Look at `DeviceChanges.apply` and `LiveScreen`, say what the device would get in that case (a frame laid out for the old device, sent as if it were settled for the new one?) and prove it with a test that holds the scene thread, or say why it cannot happen.
