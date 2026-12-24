# Review of the four joined catalog branches (#49 and #50)

You are an independent reviewer for the ssr-compose repository. You did not write any of them.

1. Fetch `main`, `crew/cloud-briefs`, `crew/report-49-50-join` and the four branches of the table, each into `refs/remotes/origin/<the same name>`.
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both.
3. The item brief is `49-50-join.md`. The report of the join is `cloud-report.md` on `crew/report-49-50-join`. The base is fb75ea90 on `main`.
4. Your review name is `49-50-join-review`, so your report branch is `crew/report-49-50-join-review`. Give one verdict for each branch.

| Order | Branch | Head |
|---|---|---|
| 1 | `crew/catalog-chain-1-part` | 0b32122d28ed3e7abd6d7128ba06b380a9633528 |
| 2 | `crew/catalog-chain-2-check` | 03c64bc796ec738ef4c31fcc15afe54397b557ba |
| 3 | `crew/catalog-chain-3-sync` | bb26e30138b944701a2f8d3176a8b77c547548c9 |
| 4 | `crew/catalog-chain-4-verify` | 0c60b932a5f220377634f74c4984eaa5c43f4048 |

Each delivery was reviewed on its own before the join: `crew/report-49-catalog-part-and-bundle-review`, `crew/report-49-check-and-dump-review`, `crew/report-50-catalog-sync-review` and `crew/report-50-catalog-verify-review`. Do not repeat that work. Review what the join changed: `git range-diff` between each delivery and its joined branch is in the report of the join.

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Each finding of the four earlier reviews: is it fixed as asked, or is it named in the report of the join with a reason?
2. The secrets of an address: a user name and password, a query, a fragment, an address that is not valid, an address with an `@` or a `?` in odd places, a redirect target, and the cause of an exception. None may appear in a message, a report or a stack trace. Fetching must still use the full address.
3. A bundle that was never built: the message is "No catalog bundle is built in <folder>. Run ssrCatalogBundle to build it.", for fonts with the fonts' own step. A bundle that exists but is broken still gives the old message.
4. Nothing was lost in a conflict: compare the tests of the four deliveries with the tests of branch 4, by name. Each test of a delivery is there or is named in the report.
5. Each of the four branches builds and passes its tests alone, and no branch needs something of a later one.
6. Font behaviour did not change, except for the two messages above.
7. Each branch has at most 1,200 changed lines against the one before it.
