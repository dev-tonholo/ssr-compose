# Review of five small deliveries

You are an independent reviewer for the ssr-compose repository. You did not write any of them.

1. Fetch `main`, `crew/cloud-briefs`, and for each row of the table the work branch and `crew/report-<brief name>`, each into `refs/remotes/origin/<the same name>`.
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both for each row on its own. The base of all of them is fb75ea90 on `main`.
3. Your review name is `small-second-wave-review`, so your report branch is `crew/report-small-second-wave-review`. Give one verdict for each row, with its own findings. Push the report after each row.

| Brief | Work branch | Head |
|---|---|---|
| `78-slot-state-change-test.md` | `test/78/state-change-in-slot` | 5c9c6388d93ecc348280a95f8192e19b20f59206 |
| `79-nested-slot-consumer-test.md` | `test/79/nested-slots-on-the-consumer` | d28a03603367f3bb3881f2548da5299b6a4c90fb |
| `80-slot-contract-test.md` | `test/80/two-level-slot-contract` | 9a7e0d94600ea6ea854dc8b43721d9e6de381e15 |
| `82-name-every-required-slot.md` | `fix/82/name-every-required-slot` | 2c7fb140705cbfae804bbcddcd0b55a96aa738e2 |

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. The tests: apply each break that the brief names and see the test fail for the reason the brief gives. Then think of one break of your own for each test. A test that also passes with the feature taken out is a finding.
2. Expected positions and texts are written by hand in the test, never read from the code under test.
3. 78 and 80 tick a line in `tasks.md`. Is everything that line asks for built and tested, or is something of it still open?
4. 82: with one slot the message is word for word what it was.
5. Put all four branches together on `fb75ea90` in one throwaway branch and run the full check once. Do they fit? Do not push that branch.
