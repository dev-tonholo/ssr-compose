# Review of 52-bridge-module-option

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/52/bridge-module-option:refs/remotes/origin/feat/52/bridge-module-option crew/report-52-bridge-module-option:refs/remotes/origin/crew/report-52-bridge-module-option`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `52-bridge-module-option.md`
   - work branch: `feat/52/bridge-module-option`
   - head: 4511d82dbd54093e99eb5e689986b3ea3db5eef3
   - base: fb75ea90 on `main`
   - review name: `52-bridge-module-option-review`, so your report branch is `crew/report-52-bridge-module-option-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. The option reaches the compiler plugin through Gradle and through the command line. Does a missing, empty, doubled or wrong value fail with a message that says what to write?
2. Does a change of the option compile the module again, and does no change leave it alone?
3. Two modules of one server that name the same component, and a component that no module names: what does the developer see?
4. Absolute paths in the option would break the build cache between machines. Look for them.
