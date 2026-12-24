# Review of the repair of the joined catalog branches (#49 and #50)

You are an independent reviewer for the ssr-compose repository. You did not write this repair.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs crew/catalog-chain-3-sync:refs/remotes/origin/crew/catalog-chain-3-sync crew/catalog-chain-4-verify:refs/remotes/origin/crew/catalog-chain-4-verify crew/report-49-50-join-review:refs/remotes/origin/crew/report-49-50-join-review`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both, for the repair only.
3. The values your task needs:
   - branch: `crew/catalog-chain-4-verify`, head ac0b33795d16df05d36a015e4e6ad9798a7c5ab8. The repaired commit is "fix(tooling): leave the address of a bundle out of messages", the last one of `crew/catalog-chain-3-sync`, on top of 9e8968cc. The three commits after it are the ones you may know from `0c60b932`, moved onto it.
   - earlier review with the findings: `git show origin/crew/report-49-50-join-review:cloud-report.md`
   - review name: `49-50-addresses-review`, so your report branch is `crew/report-49-50-addresses-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# The decision

No message and no report shows an address any more, not even a cleaned one. They name the bundle, for example "catalog.json of catalog version 1". A file that is not found also names the folder where relative paths start. The error for a lock file that is not valid has no cause, since the cause quotes the file. Do not ask for the address back.

# Look at these points first

1. Findings 1 and 2 of the earlier review: run every row of its table again, through `LocationFetcher.fetch`, through a whole catalog sync and through a font sync, and search the whole stack trace with all causes and suppressed exceptions for parts of the user name, the password and the token. Think of more shapes: a redirect that carries a token, an address with a port that is not a number, with spaces, with a backslash, in capital letters, and a Windows path.
2. Every other place that can print an address: `git grep -n "location" -- tooling/src/main gradle-plugin/src/main`. The Gradle tasks too: a task input that Gradle prints with `--info` is out of scope, but say so when you see one.
3. Are the messages still good enough? A developer has three catalogs declared and one address is wrong. Does the message tell which one, and what to do?
4. Finding 3 (a test that the server gets the query) and finding 4 of the earlier review: done, or still open and small?
5. The three moved commits are what they were: `git range-diff bb26e301..0c60b932 HEAD~3..HEAD` on the head.
