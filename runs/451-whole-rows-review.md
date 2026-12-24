# Review of 451-whole-rows

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs test/451/whole-rows-on-every-screen:refs/remotes/origin/test/451/whole-rows-on-every-screen`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The five values your task needs:
   - item brief: `451-whole-rows.md`
   - work branch: `test/451/whole-rows-on-every-screen`
   - head: 0e243e664198c0ba18dfe406313603c1632c4c7c
   - base: fb75ea90 on `main`
   - review name: `451-whole-rows-review`, so your report branch is `crew/report-451-whole-rows-review`

There is no worker's report. The item brief says what was found and what was run.

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Does the fixed density hide a real fault that a service would meet on a phone with another density? The new test for a cut row is the answer to that. Say if it is enough.
2. Does `CompositionLocalProvider(LocalDensity provides ...)` reach everything the test measures, so the scroll distance in pixels is right?
3. Does `assertDpEquals` still catch a wrong size of 1 dp? Read its tolerance.
4. You have no device. Compile with `./gradlew :consumer:compileAndroidDeviceTest :consumer:detekt` and judge the rest by reading. Do not start the full check, since only device tests changed.
