# Second look at the small third wave (#88, #90, #91, #104)

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs fix/88/first-frame-limits:refs/remotes/origin/fix/88/first-frame-limits crew/report-small-third-wave-review:refs/remotes/origin/crew/report-small-third-wave-review`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The values your task needs:
   - work branch: `fix/88/first-frame-limits`, six commits
   - head: 53eb577afffd76e009f82e4a04abcb5e09044dab
   - base: 725bf09b2 on `main`
   - review name: `small-third-recheck-review`, so your report branch is `crew/report-small-third-recheck-review`

The first review looked at four branches, which are now one: `git show origin/crew/report-small-third-wave-review:cloud-report.md`. Its findings, minor points and nits were folded into the six commits. The briefs of the four items: `88-introduction-limits.md`, `90-several-versions.md`, `91-guard-after-state-change.md` and `104-device-change-reporting-tests.md` on `origin/crew/cloud-briefs`.

Look at these points first:

1. For each finding, minor point and nit of the first review: is it done? For the ones that name a break, do the break and see the test fail.
2. The main thing: the test of #104 that never did its act. Does it now, and does it fail when the consumer does not send the device change?
3. Do the six commits together say the same thing in `messages.md`, `data-model.md`, `tasks.md`, the two design files and `docs/limitations.md`?

Run the full check on the head: `./gradlew build --continue --configuration-cache`, `./gradlew -p build-logic test`, `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`. Give each exit code and each failed test by name. `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", fails when it runs as root. That one is known.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.
