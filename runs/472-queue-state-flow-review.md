# Review of 472-queue-state-flow

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs refactor/472/measuring-event-queue:refs/remotes/origin/refactor/472/measuring-event-queue crew/report-472-queue-state-flow:refs/remotes/origin/crew/report-472-queue-state-flow`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `472-queue-state-flow.md`
   - work branch: `refactor/472/measuring-event-queue`
   - head: HEAD_COMMIT
   - base: fb75ea90 on `main`
   - review name: `472-queue-state-flow-review`, so your report branch is `crew/report-472-queue-state-flow-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Is an event ever lost, doubled or seen out of order? Write a throwaway test with several writers on real threads and one reader, and run it 500 times.
2. What does one more event cost when 10,000 wait? An immutable list that is copied for each event makes that quadratic. Measure it.
3. Does a reader wake for each value it needs, although a state flow leaves out values in between?
4. What happens on cancel, on a second start, and when the owner goes away while events wait?
5. Is behaviour the same for each caller? Follow each one, before and after.
