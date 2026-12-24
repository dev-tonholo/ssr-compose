# Review of 69-describe-callbacks

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/69/describe-callbacks:refs/remotes/origin/feat/69/describe-callbacks crew/report-69-describe-callbacks:refs/remotes/origin/crew/report-69-describe-callbacks`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `69-describe-callbacks.md`
   - work branch: `feat/69/describe-callbacks`
   - head: 6698afaf1442cac91116c0e468d4358d661de885
   - base: the last commit of `feat/81/slot-arguments-in-catalog`. Review only what comes after it
   - review name: `69-describe-callbacks-review`, so your report branch is `crew/report-69-describe-callbacks-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Every shape of a callback type: none to five arguments, a nullable argument, `ByteArray`, a list of `ByteArray`, an enum, a type alias, a receiver, a context parameter, `suspend`, `@Composable`, a nullable callback, a result that is not `Unit`, `Nothing` as the result. For each, does the build give a catalog or a clear error at the right line?
2. `ByteArray` stays refused as a value parameter and as a slot argument.
3. A component with a callback: which renderer does the app get, and does the build of the app still pass? The brief says that such a component gets no renderer. Is there a warning, or does the developer learn of it only at run time? Report what you see, it is not a fault of this delivery.
4. The server side: a server that holds a catalog with such a component gives the bridge's compile error and no crash of the compiler.
