# Review of 46-placed-component-test

You are an independent reviewer for the ssr-compose repository. You did not write this delivery. It is small: one device test and one line of `tasks.md`.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs test/46/component-at-its-box:refs/remotes/origin/test/46/component-at-its-box crew/report-46-placed-component-test:refs/remotes/origin/crew/report-46-placed-component-test`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both, with the changes below.
3. The values your task needs:
   - item brief: `46-placed-component-test.md`
   - work branch: `test/46/component-at-its-box`
   - head: e76a08f4b7b9f8373983b7ea4880e76f64f4591a
   - base: b9eaa4677082ce5a68320fbf16d16bafac973672
   - review name: `46-placed-component-test-review`, so your report branch is `crew/report-46-placed-component-test-review`

The skill for this review: `build-and-verify`.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. The build plugins need it too.

# What to check

1. The test follows the rules for tests: its name, the three sections, named arguments, named constants, and helpers that exist already are used and not written again.
2. It would fail when `SsrScreen` places a component wrong, by reading the path from `SsrScreen` to `PlacedNodes.kt`. You have no phone. The engineering manager runs the test on two phones, with and without a break, so do not count the missing run as a finding.
3. The two lines on `right` and `bottom` can fail, and the numbers leave room for the text at a large font scale of the phone.
4. The changed T042 line in `specs/001-consumer-catalog-bridge/tasks.md` is true: each part T042 asks for has a test, by name.
5. `./gradlew :consumer:compileAndroidDeviceTest :consumer:detekt --configuration-cache` and `python3 .ai/scripts/check-links.py` on the head.

Do not run the full build. The verdict is PASS or CHANGES REQUESTED: a critical, major or medium finding means CHANGES REQUESTED.
