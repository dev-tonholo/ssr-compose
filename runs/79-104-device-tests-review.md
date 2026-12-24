# Review of the two device tests of #79 and #104

You are an independent reviewer for the ssr-compose repository. You did not write this delivery. It is small: two test files, one change to a fake, two lines of `tasks.md`.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs test/78/state-change-in-slot:refs/remotes/origin/test/78/state-change-in-slot test/104/device-change-on-a-phone:refs/remotes/origin/test/104/device-change-on-a-phone`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both, with the changes below.
3. The values your task needs:
   - item brief: `79-104-device-tests.md`
   - first commit to review: d70e03987af3c35008f43dc7ac46ae5710a89dbd on `test/78/state-change-in-slot`, base caad0ae118000bed37f128917f217f9163144659. Only this one commit; the commits below it are reviewed.
   - second commit to review: cd20b48d4d7780ef479ebfb0710949b1bca08145 on `test/104/device-change-on-a-phone`, base 013ca174fe9ea517484eafc1fb42ada2fba35ff5. Only this one commit.
   - review name: `79-104-device-tests-review`, so your report branch is `crew/report-79-104-device-tests-review`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Known facts

- All three tests pass on a Galaxy S8 (Android 9) and a Pixel 7 Pro, run by the engineering manager. You have no phone, so do not try to run them. Compile them with `./gradlew :consumer:assembleAndroidDeviceTest`.
- Breaks run on both phones: slot content drawn at x = 8 dp turns the slot test red (36 dp in place of 20 dp). Without the line that sends `DeviceChanged`, both device change tests time out. Without `dropWhile { current -> current == device }`, both device change tests fail with two changes in the list.
- A shift of one pixel is within the 1 dp the slot test allows. The desktop test `SlotRenderingTest` in `commonTest` covers that. This is a choice, not a finding.

# What to check

1. Does each test hold what its name says, and what T073 and T096 in `tasks.md` ask of a device? Both tasks are marked as done by these commits. Check on each head that every other case the two tasks name has a test, with the file and the test name for each. A case without a test is a medium finding.
2. Can a test pass for the wrong reason, or fail on a slower phone, with a dark theme, another font size, another language or a window that is not full screen? Read `FakeConnection` and the helpers for races between the main thread and the connection's thread.
3. The change to `FakeConnection`: is it needed, is it safe between threads, and does no other test read it wrong?
4. The rules in `common.md` for tests: names, Arrange, Act and Assert, named values, named arguments, at most 120 characters a line, comments.
5. `./gradlew :consumer:detekt :consumer:assembleAndroidDeviceTest` on both heads, and `python3 .ai/scripts/check-links.py`. Do not run the full build.

The verdict is PASS or CHANGES REQUESTED, one for each commit.
