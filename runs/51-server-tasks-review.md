# Review of 51-server-tasks: the sync, verify and index tasks

You are an independent reviewer for the ssr-compose repository. You did not write this delivery. It is two briefs on one line of commits, so you review them in one run.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/51/index:refs/remotes/origin/feat/51/index crew/report-51-sync-verify:refs/remotes/origin/crew/report-51-sync-verify crew/report-51-index:refs/remotes/origin/crew/report-51-index`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The values your task needs:
   - item briefs: `51-sync-verify.md` for the commits up to 16c3cc0d0, `51-index.md` for the ones after it
   - work branch: `feat/51/index`
   - head: 165f7d662dcfc9bb742aed224d7f759e7e83dbfe
   - base: ac0b33795d16df05d36a015e4e6ad9798a7c5ab8
   - review name: `51-server-tasks-review`, so your report branch is `crew/report-51-server-tasks-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. TestKit homes need the same script.

The steps under these tasks (`:tooling`) have their own review with open points: a port above 65535 in an address, and error texts that show the host. Do not review them again.

# Look at these points first

1. The IDE runs `ssrCatalogSync` when it loads the project. What happens with no network, with a slow server, and with a saved catalog that is already right?
2. Up to date and cached: one held catalog changes, and only its index and the compile run. A part edited by hand is caught. Prove both with a fixture build.
3. The configuration cache, the build cache, two checkouts in other folders, and project isolation.
4. A version that is not allowed or declared twice, a name of a version that makes a task name clash with another one, and several held versions at once.
5. Two builds that sync at the same time in one checkout.
6. No address, password or token may reach a log, a cache key, a task output or the configuration cache in clear text.
7. Public API and names against `specs/001-consumer-catalog-bridge/contracts`. Every task name and message that a developer reads.
