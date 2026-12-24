# Review of four small deliveries

You are an independent reviewer for the ssr-compose repository. You did not write these deliveries. Each one is small, so you review all of them in one run. All start from fb75ea90 on `main`.

1. Fetch `main`, `crew/cloud-briefs`, and for each row below its work branch and `crew/report-<item brief without .md>`.
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly for each row, one row after the other.
3. The rows:

| Item brief | Work branch | Head |
|---|---|---|
| `88-introduction-limits.md` | `fix/88/introduction-limits` | 35773264fedfc60035d33c580d745bbd3d2f17ee |
| `90-several-versions.md` | `test/90/several-versions` | 3a181e00e1b8dd5e548d37af511f41eed8422f70 |
| `91-guard-after-state-change.md` | `test/91/guard-after-state-change` | 8c0b5f93d3291bdbfc60fe7d86b5a89931e249fc |
| `104-device-change-reporting-tests.md` | `test/104/device-change-reporting` | 790aaeff6e35d64de340e955cdce8ed4e1e3ee8f |

4. Your review name is `small-third-wave-review`, so your report branch is `crew/report-small-third-wave-review`. The first line of the report is `PASS` when each row passes, or `CHANGES REQUESTED`. Then one part for each row with its own verdict, its findings and its checks. Push the report after each row, with `UNFINISHED` as its first line until the last one.

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. 88: is the limit checked before anything is decoded, for each codec? Can a valid introduction of a real app with many fonts be over 8,192 bytes? Make the largest one the rules allow and give its size.
2. 88: a control character in each field, and characters outside the first Unicode plane. Is the refusal the same as for the other bounds?
3. 90, 91 and 104 only add tests. For each test: does it fail for the reason in its name when the code it protects is broken? Would it still pass after a change that keeps the behaviour?
4. Run each new test class 50 times and give the number of failures.
5. Which test repeats one that exists already? Name both.
