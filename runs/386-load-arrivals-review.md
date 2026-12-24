# Review of 386-load-arrivals

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs test/386/state-write-cost:refs/remotes/origin/test/386/state-write-cost crew/report-386-load-arrivals:refs/remotes/origin/crew/report-386-load-arrivals`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `386-load-arrivals.md`
   - work branch: `test/386/state-write-cost`
   - head: 15e3e97350970ed823bcb93b46f1ef0ae145e3f4
   - base: fb75ea90 on `main`
   - review name: `386-load-arrivals-review`, so your report branch is `crew/report-386-load-arrivals-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. This branch is two parts, `test/386/first-screen-times` and `test/386/state-write-cost` on top. Review both, commit by commit. Each part must be at most 500 changed lines.
2. The short form of the load test that runs in the normal build must stay short, stay the same in what it checks, and not become flaky on a slow machine.
3. The figures: is the time to the first screen measured from the arrival and not from the moment the test got to it? A server that falls behind must show in the figure. Check the percentiles by hand on a small set.
4. A session that never gets its screen: does the run end, and does the report say so?
5. Run the long form once at a size your machine holds, and compare with the figures in the worker's report.
