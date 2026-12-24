# Review of 50-catalog-verify

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/50/catalog-verify:refs/remotes/origin/feat/50/catalog-verify crew/report-50-catalog-verify:refs/remotes/origin/crew/report-50-catalog-verify`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `50-catalog-verify.md`
   - work branch: `feat/50/catalog-verify`
   - head: HEAD_COMMIT
   - base: fb75ea90 on `main`
   - review name: `50-catalog-verify-review`, so your report branch is `crew/report-50-catalog-verify-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Go through every way in which a saved bundle can be wrong: a changed manifest, a changed part, a missing part, one part too many, a folder of a version the lock file does not name, a lock file that names a version with no folder, no lock file, an empty folder, a file where a folder is expected. Does each one fail, and does the message name the file and what to do?
2. The font verify step now shares code with this. Does any font message differ from before, also where no test looks?
3. It must never use the network and never write.
4. Accepted, so not a finding: `CatalogVersions.kt` and `CatalogLock.kt` are written in the same words on the branches of #49 and #50, and `CatalogStepNames.kt` has other names on each. They are joined later.
