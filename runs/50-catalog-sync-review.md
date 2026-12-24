# Review of 50-catalog-sync

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/50/catalog-sync:refs/remotes/origin/feat/50/catalog-sync crew/report-50-catalog-sync:refs/remotes/origin/crew/report-50-catalog-sync`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `50-catalog-sync.md`
   - work branch: `feat/50/catalog-sync`
   - head: 42a90eb394abccc86347d7fa48a0f45abd70680c
   - base: fb75ea90 on `main`
   - review name: `50-catalog-sync-review`, so your report branch is `crew/report-50-catalog-sync-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. The other end is not trusted. Try a manifest and a part that are larger than the cap, that never end, that are cut off, that have another fingerprint than the lock file or the manifest says, and a part name that leaves the folder. Is anything of it left on disk, and does the cap apply before the memory is used?
2. What is on disk when the sync fails after the first of three parts, and when two syncs run at the same time?
3. No message, log line or exception text may show a password or a token that is part of an address.
4. The font steps now share code with this. Does any font message or file differ from before, also where no test looks?
5. No network when the lock file and the saved bundle agree already.
6. Accepted, so not a finding: `CatalogVersions.kt` and `CatalogLock.kt` are written in the same words on the branches of #49 and #50, and `CatalogStepNames.kt` has other names on each. They are joined later.
7. The delivery adds a public function, `CatalogBundleReader.readManifest`, that the brief did not name. Is it the smallest way to get the fingerprints of the parts, and does it check everything that `read` checks about a manifest? I accept a public function here if both are true.
8. The full check failed once with `ClosedSendChannelException` in `ChangingScreenContractTest`. Nothing in this delivery touches it. Do not look into it: another run does.
