Crew role: qa · Dispatched by: engineering-manager · Item: pull requests #466 and #509, a build of each commit

# Goal and why

Pull requests are rebase merged here, so each commit must build and pass its tests alone. #466 is about to be split in two, and its commits were folded and moved onto a new `main`. The second commit becomes the head of a pull request of its own.

# Size

Small. No code changes.

# Skills

`build-and-verify` before the first Gradle command.

# Facts

`git fetch origin crew/466-fold-check`. Its head is `ac2461fc`, on `9aaa610acb795737d6fe3f8f685c1998ca2d1c37`. The commits, oldest first:

| Commit | Changes |
|---|---|
| `a479d2c0` | tests of `consumer` |
| `14058aa5` | how `consumer` finds the near rows of a scroll. It becomes the head of the first pull request. |
| `8425fa17` | row layers in `consumer` |
| `c36f23da` | documents only |
| `f0c616af` | documents only |
| `ac2461fc` | one device test of `consumer` |

# Commands

On `a479d2c0`, `14058aa5`, `8425fa17` and `ac2461fc`, in this order, with a normal checkout and no clean between them:

`./gradlew :consumer:check :contract-tests:jvmTest --configuration-cache --continue`

On `ac2461fc` also compile the device tests of `consumer`. Find the task with `./gradlew :consumer:tasks --all | grep -i "compile.*DeviceTest"` and give its name.

On all six commits: `python3 .ai/scripts/check-links.py`, and a check that each relative link and anchor in the Markdown files that the commit changes resolves, also in `specs/`, which that script does not read.

If Maven Central answers 429, wait two minutes and run the same command again. If a test fails, run it alone three times on the same commit and give all results.

# Also read

On `14058aa5`, read the documents that the commit and the one before it change, and the KDoc of `ScrollIndex.kt` and `ScrollWindow.kt`. List each sentence that speaks of row layers, a pool of layers or another thing that only a later commit adds. An empty list is a good answer.

# Done

A table with the commit, its subject, the exit code, the number of `consumer` desktop tests that ran and the time, then the list of the section above. The verdict is GO when all builds exit 0 and the list is empty, NO-GO when one fails for a reason in the code or the list has an entry, and INCOMPLETE when the machine stopped you.

# What could go stale

Nothing.

# Out of scope

Changing code or documents, a phone or an emulator.

# When stuck

Report what ran, with the exact error.

# Report

`crew/report-466-commit-builds`, made from `ac2461fc`. There is no work branch.
