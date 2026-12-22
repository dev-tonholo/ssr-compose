Crew role: qa · Dispatched by: engineering-manager · Item: pull requests #503, #511, #517, #518 and #519, a build of each commit

# Goal and why

Pull requests are rebase merged here, so each commit must build and pass its tests alone. These commits were folded and moved onto a new base, one test was moved from one pull request to the next, and CI builds only the last commit of each pull request. The owner merges the whole stack after this.

# Size

Small. No code changes.

# Skills

`build-and-verify` before the first Gradle command.

# Facts

`git fetch origin crew/346-final-stack`. Its head is `1b1ad4cf`. The commits are `git rev-list --reverse d965ce15..1b1ad4cf`, 14 of them. The first four change desktop test code of `consumer` only.

The commit `6ee3d679` lost one test, `given a later measure that waits, when the document is replaced, then the new one is measured once`, with its helpers, and `f659d1ac` adds it again.

# Commands

On each commit, in order, with a normal checkout and no clean between them:

`./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest :contract-tests:detekt --configuration-cache --continue`

On `6ee3d679`, `3ff6ce97` and `1b1ad4cf` also: `./gradlew :consumer:compileAndroidDeviceTest --configuration-cache`

On `f659d1ac` check in the test results that the test named above ran and passed.

If Maven Central answers 429, wait two minutes and run the same command again. If a test fails, run it alone three times on the same commit and give all results.

# Also read

On `6ee3d679`, read `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PendingMeasureTest.kt` and list each import, constant or helper that nothing in the file uses. An empty list is a good answer.

# Done

A table with the commit, its subject, the exit code, the number of `consumer` desktop tests that ran and the time. The verdict is GO when all exit 0 and the list is empty, NO-GO when one fails for a reason in the code, and INCOMPLETE when the machine stopped you.

# What could go stale

Nothing.

# Out of scope

Changing code, a phone or an emulator.

# When stuck

Report what ran, with the exact error.

# Report

`crew/report-stack-520-commit-builds`, made from `1b1ad4cf`. There is no work branch.
