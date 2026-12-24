# Review of 423-functional-inputs

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs test/423/functional-test-inputs:refs/remotes/origin/test/423/functional-test-inputs`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The values your task needs:
   - item brief: `423-functional-inputs.md`
   - work branch: `test/423/functional-test-inputs`
   - head: c4883f7376a9fe7eb1b7d7199a351109bc48230b
   - base: 725bf09b2 on `main`
   - review name: `423-functional-inputs-review`, so your report branch is `crew/report-423-functional-inputs-review`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Edit one line of code in `producer`, in `core` and in `producer-text-layoutlib`, one at a time, with a local build cache and `--configuration-cache`. `:gradle-plugin:functionalTest` must run again each time. Use `--tests '*NamedBridgeSourcesTest'` to keep it short.
2. Edit a comment in `producer` and a line in `consumer`. The task must stay up to date or come from the cache.
3. Is there an input that differs between two machines or two checkouts, such as an absolute path, a file under `build/` or `.gradle/`? Check with a second checkout in another folder and the same cache.
4. The task graph: does the new configuration start work that a plain `./gradlew build` did not start before?
5. Run the whole `:gradle-plugin:functionalTest` once on the head.
