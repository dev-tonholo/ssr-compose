# Second look at #82

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs fix/82/name-every-required-slot:refs/remotes/origin/fix/82/name-every-required-slot crew/report-small-second-wave-review:refs/remotes/origin/crew/report-small-second-wave-review`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The values your task needs:
   - work branch: `fix/82/name-every-required-slot`, two commits
   - head: 461c9d98b9bcde935c16a31b14f9968975bd5a29
   - base: b4d22e86a on `main`
   - review name: `82-recheck-review`, so your report branch is `crew/report-82-recheck-review`

The first review is the section "Row 82" of `git show origin/crew/report-small-second-wave-review:cloud-report.md`. The brief of the item is `82-name-every-required-slot.md` on `origin/crew/cloud-briefs`.

Look at these points first:

1. The medium finding: `BridgeSlotsTest` passed with the feature taken out. Do the break that the first review describes and see the test fail. Then do the break of the brief's table.
2. The nit about the words in `spec.md` and `research.md`. `spec.md` belongs to the owner, so a line there that was left alone is not a finding.
3. With one slot the message must be word for word what it was.

Run the full check on the head: `./gradlew build --continue --configuration-cache`, `./gradlew -p build-logic test`, `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`. Give each exit code and each failed test by name. `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", fails when it runs as root. That one is known.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. The functional tests need the same script in their TestKit home.
