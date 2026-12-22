Crew role: qa · Dispatched by: engineering-manager · Item: pull requests #516 and #503, a build of each commit

# Goal and why

Pull requests are rebase merged here, so each commit must build and pass its tests alone. These ten commits were moved onto a new base in a stack, and only the last one of each pull request is built by CI.

# Size

Small. No code changes.

# Skills

`build-and-verify` before the first Gradle command.

# Facts

`git fetch origin test/35/drawn-screen`. The commits are `git rev-list --reverse 2eafc4092b9ceecab296eb30922f2469aea554cc..f5af05a9fcd2b8c50247b6551729b00bd8afce7f`: two of #516 and eight of #503. They change desktop test code of `consumer` only.

# Commands

On each commit, in order, with a normal checkout and no clean between them:

`./gradlew :consumer:jvmTest :consumer:detekt :contract-tests:jvmTest --configuration-cache --continue`

If Maven Central answers 429, wait two minutes and run the same command again. If a test fails, run it alone three times on the same commit and give all results.

# Done

A table with the commit, its subject, the exit code, the number of `consumer` desktop tests that ran and the time. The verdict is GO when all ten exit 0, NO-GO when one fails for a reason in the code, and INCOMPLETE when the machine stopped you.

# What could go stale

Nothing.

# Out of scope

Changing code, the other commits of the stack.

# When stuck

Report what ran, with the exact error.

# Report

`crew/report-stack-commit-builds`, made from `f5af05a9`. There is no work branch.
