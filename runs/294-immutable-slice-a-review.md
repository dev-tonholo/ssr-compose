# Review of 294-immutable-slice-a

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs refactor/294/immutable-slice-a:refs/remotes/origin/refactor/294/immutable-slice-a crew/report-294-immutable-slice-a:refs/remotes/origin/crew/report-294-immutable-slice-a`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `294-immutable-slice-a.md`
   - work branch: `refactor/294/immutable-slice-a`
   - head: 9f7e6ced74fff4a7397b950291a437c8047bd645
   - base: fb75ea90 on `main`
   - review name: `294-immutable-slice-a-review`, so your report branch is `crew/report-294-immutable-slice-a-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Is each public type that changed still easy to make for its users? List each changed public signature and one call of it, before and after.
2. Where is a list copied now that was not copied before? Follow the path of a frame with 1,000 rows on both sides and count the copies.
3. Is the wire format the same, byte for byte? Prove it with one document encoded on the base and on the head.
4. Can a caller still change a list after it was handed over, anywhere in this slice?
5. Do the samples, the contract tests, the Gradle plugin's fixtures and the compiler plugin's test sources still compile?
