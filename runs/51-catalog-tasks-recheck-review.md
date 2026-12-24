# Second look at the catalog tasks of #51, app and server together

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs crew/check-51:refs/remotes/origin/crew/check-51 'crew/report-51-*:refs/remotes/origin/crew/report-51-*'`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both, with the changes below.
3. The values your task needs:
   - item briefs: `51-app-tasks-repair.md` and `51-server-tasks-repair.md`
   - branch: `crew/check-51`, head: 0491616bbb7e7177add0bb1b8e0aa1349608de01
   - base of the review: ac0b33795d16df05d36a015e4e6ad9798a7c5ab8, which is in the history of the head. What is before it was reviewed elsewhere.
   - first reviews: `git show origin/crew/report-51-app-tasks-review:cloud-report.md` and `git show origin/crew/report-51-server-tasks-review:cloud-report.md`
   - repair reports: `crew/report-51-app-tasks-repair` and `crew/report-51-server-tasks-repair`, same file name
   - review name: `51-catalog-tasks-recheck-review`, so your report branch is `crew/report-51-catalog-tasks-recheck-review`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. Copy it into the TestKit home for the functional tests.

The two halves were written apart, reviewed apart and repaired apart. The app half was then put on top of the server half. Nobody has built the result yet.

# What to do

1. Build it: `./gradlew :tooling:test :tooling:detekt :gradle-plugin:test :gradle-plugin:detekt`, then `./gradlew :gradle-plugin:functionalTest --continue`, then `./gradlew build -x functionalTest --continue --configuration-cache`, `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`.
2. Each finding of the two first reviews, one row each: fixed, not fixed, or fixed in a way that brings a new problem. Reproduce the medium and major ones again with the steps of the first review.
3. What only the joined result can show, each with a throwaway fixture build:
   - One module with `consumer { }` and another with `producer { }` in one build. The server syncs the catalog that the app dumps into a folder, in one command: `ssrCatalogDump` and `ssrCatalogSync` and `ssrCatalogVerify`. What order do they run in, and is the result right the first time?
   - `./gradlew check` in that build with nothing saved yet, then after a dump, then after a parameter was added to a component.
   - The kapt stubs task, the index inputs and the fragments output together, with the configuration cache, twice.
4. The shared parts both halves touched: `SsrComposePlugin.kt`, the class that replaces a saved folder, and the texts of `quickstart.md` line 5, `tasks.md` T047 and `docs/limitations.md`. Is each sentence true for the joined code?
5. Leftovers older than one hour are deleted. Can that delete a folder the developer made, such as `ssr/catalogs/1.previous`?

Verdict as in `review-delivery.md`. Do not report again what the first reviews marked as a question or as older than the change.
