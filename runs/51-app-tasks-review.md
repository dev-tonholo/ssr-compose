# Review of 51-app-tasks: the part task, and the bundle, check and dump tasks

You are an independent reviewer for the ssr-compose repository. You did not write this delivery. It is two briefs on one line of commits, so you review them in one run.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/51/bundle-check-dump:refs/remotes/origin/feat/51/bundle-check-dump crew/report-51-part-task:refs/remotes/origin/crew/report-51-part-task crew/report-51-bundle-check-dump:refs/remotes/origin/crew/report-51-bundle-check-dump`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The values your task needs:
   - item briefs: `51-part.md` for the commits up to 1037c0683, `51-bundle-check-dump.md` for the ones after it
   - work branch: `feat/51/bundle-check-dump`
   - head: 545c186679234eeb43fb0197c2853228461ddfc3
   - base: 0c60b932a5f220377634f74c4984eaa5c43f4048
   - review name: `51-app-tasks-review`, so your report branch is `crew/report-51-app-tasks-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. TestKit homes need the same script.

# Look at these points first

1. The small reader that finds the package and the file name of each source file: comments, strings, file annotations, a package in backticks, a file with no package, Windows line ends, a file with only a comment. Does it give the same name as the compiler's fragments? Is there a simpler way that is as right?
2. `check` of an app module now compiles every compilation that is not a test, all variants included, and fails until a bundle is saved. Is that what the brief and `quickstart.md` say? What does a developer see who sets `catalogVersion` for the first time?
3. The configuration cache, the build cache, two checkouts in other folders, and project isolation. Prove each with a fixture build.
4. `ssrCatalogCheck` and `ssrCatalogDump` asked for in one command have no order between them. Can the check pass or fail by chance?
5. A renamed or removed module: does its old part stay in the bundle?
6. Public API and names against `specs/001-consumer-catalog-bridge/contracts`. Every task name and message that a developer reads.
