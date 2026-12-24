# Review of 423-functional-inputs

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs test/423/functional-test-inputs:refs/remotes/origin/test/423/functional-test-inputs crew/report-423-functional-inputs:refs/remotes/origin/crew/report-423-functional-inputs`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `423-functional-inputs.md`
   - work branch: `test/423/functional-test-inputs`
   - head: HEAD_COMMIT
   - base: fb75ea90 on `main`
   - review name: `423-functional-inputs-review`, so your report branch is `crew/report-423-functional-inputs-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. The aim: after a change in a module that the functional tests use, they run again, and with no change they do not. Prove both by running, with the build cache on, for a change in the producer, in the consumer, in `core`, in the compiler plugin and in the build logic.
2. Does the workflow in `.github/workflows/pull_request.yml` still start the functional tests for each of these changes?
3. Does the change make a normal build slower or run more than before?
4. Absolute paths in task inputs would break the cache between machines. Look for them.
