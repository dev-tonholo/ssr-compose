Crew role: worker · Dispatched by: engineering-manager · Item: pull request #475 (split of `research.md`: references that now cross files)

# Goal and why

Pull request #475 moved each design out of `research.md` into its own file. Sentences like "the plan above" or `"First slices of L2b" below` used to lead to a part of the same file. Some of those parts are in another file now, so the reader looks for them and finds nothing. Turn each of these into a link. The review bot named three, and there are more to look for.

# Size

Medium: 28 Markdown files to read, small edits, one commit.

# Skills

None beyond the common rules: nothing is built.

# Base

Branch `docs/split-research`, commit `afe75ec6`. Your branch: `crew/475-references`, made from it. One new commit on top: `docs(spec): link the references that now cross design files`.

# Facts

- The designs are in `specs/001-consumer-catalog-bridge/design/`. The device results are at the end of `specs/001-consumer-catalog-bridge/measurements.md`. `specs/001-consumer-catalog-bridge/research.md` keeps a short entry for each decision.
- The old file is `git show 3a6fc9f2:specs/001-consumer-catalog-bridge/research.md`. It shows what each "above" and "below" meant.
- The three that the bot named:
  - `R20-text-laid-out-by-layoutlib.md`, line 99: "First slices of L2b" is in `R20-text-engine-on-foundation.md`
  - `T141-placing-near-the-viewport.md`: decision 4 "below" is in `R20-child-lambda-drawing.md`
  - `R20-probes.md`: the Compose 1.13.0 notes "above" are in `T125-app-components.md`

# What to do

1. In every file of `design/`, in the moved part of `measurements.md` and in `research.md`, find each sentence that points at another part of the text: above, below, earlier, later, next, previous, "see", "section", "point 3", a heading in quotes, "this file", "this document". Search with a script first, then read each design once from top to bottom, because some references use other words.
2. For each one, look in the old file for the place it meant. If that place is in the same file now, leave the sentence as it is. If it is in another file, replace the direction word or the quoted heading with a relative link to that file and heading. Change nothing else in the sentence.
3. A reference that was already wrong or unclear in the old file stays as it is. List it in the report.
4. Each new link opens the heading that holds the text, not only the file.

# Checks

- `python3 .ai/scripts/check-links.py` exits 0
- a script of yours, not committed, that resolves each link you added, file and heading, with GitHub's rule for heading anchors
- `git diff --word-diff afe75ec6` shows only references: no other word changes, no line is added or removed. Say in the report how you checked it.
- the report has a table: file, the old words, the new link, and one line for each reference that you left because its target is in the same file, as a count per file

# Out of scope

The meaning of any design, outdated statements, code, `tasks.md`, `spec.md`, `plan.md`, the contracts.

# When stuck

If you cannot tell which part a reference meant, leave it and put it in the report.
