# Review of 372-acceptance

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs docs/372/acceptance-results:refs/remotes/origin/docs/372/acceptance-results`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The values your task needs:
   - work branch: `docs/372/acceptance-results`
   - head: a5c50c27fd6fedef875f2813acd85416fdd68dc8
   - base: 725bf09b2 on `main`
   - review name: `372-acceptance-review`, so your report branch is `crew/report-372-acceptance-review`

There is no item brief and no worker's report. What was asked: a sample screen with 1,000 rows where each change adds a row on top and drops the last one, for SC-020, and a record of the results of SC-017 to SC-021 on the Moto G6 in `specs/001-consumer-catalog-bridge/measurements.md`, with the state of the start condition in `design/R20-sending-only-what-changed.md`. Nothing in the library changes.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Compare each number in the new table with the other places that name the same number: `measurements.md`, `spec.md`, `tasks.md`, `research.md`, the design. Name each pair that differs.
2. Does each row say what the run proves and what it does not? A verdict "met" must follow from the limit in `spec.md`, read there word for word.
3. The new sample screen: does it keep `key(...)` around each row, does its test fail when the row on top is missing, and when the last row is not dropped?
4. Run `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` and then `./gradlew -p samples/server build`. Do not start the full check, since the library does not change.
5. The figures come from a phone, so you cannot repeat them. Do not ask for new runs.
