# Review of three deliveries of texts

You are an independent reviewer for the ssr-compose repository. You did not write these deliveries. Each one is small, so you review all of them in one run. All start from fb75ea90 on `main`.

1. Fetch `main`, `crew/cloud-briefs`, and for each row below its work branch and `crew/report-<item brief without .md>`.
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly for each row, one row after the other.
3. The rows:

| Item brief | Work branch | Head |
|---|---|---|
| `116-catalog-adrs.md` | `docs/116/catalog-adrs` | 5cebae0188ae7893d2646623b942defa122b0270 |
| `118-agent-files.md` | `docs/118/registry-and-build-skill` | bb47abdc987b0b9a02e992cc9ab217101fb3e87a |
| `115-editor-setup.md` | `docs/115/editor-setup` | bd3b5a251eb537fec0df16df794fb068081adb51 |

4. Your review name is `docs-116-118-115-review`, so your report branch is `crew/report-docs-116-118-115-review`. The first line of the report is `PASS` when each row passes, or `CHANGES REQUESTED`. Then one part for each row with its own verdict, its findings and its checks. Push the report after each row, with `UNFINISHED` as its first line until the last one.

These deliveries change only texts, so do not run the full check. Run what the texts tell the reader to run.

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. Check each statement about the code against the code, with `path:line`. A sentence that is not true today is a finding, also when it will be true later.
2. Follow each instruction as a reader would, with the commands as written. Say which ones you could not run.
3. Is anything said twice, in two files that can drift apart? Is anything said that a reader does not need?
4. The writing rules: short sentences, everyday words, no em dash, no paragraph and no bullet that starts with a bold label, no line that is wrapped by hand.
5. `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check` on each branch.
