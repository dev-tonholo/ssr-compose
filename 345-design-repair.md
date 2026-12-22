Crew role: system-architect · Dispatched by: engineering-manager · Item: #345, repair of the written design of the patch message

# Goal and why

The design of the patch message is in the spec folder, on a branch that is not a pull request yet. A review found two gaps that would let a builder ship a fault with every listed test green, and smaller places where two sections disagree. Close them, so that the document can go to `main`.

# Size

Small in text, about 60 to 120 changed lines. Two points need a design decision, so take the time to read the code they touch.

# Skills

`system-architecture`, and `write-brief` only for how a test row must be written so that a builder needs no question.

# Read first

1. The review: `git show origin/crew/report-345-land-design-review:cloud-report.md`. `R20` in it is `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`.
2. The whole design file on your base.
3. The approved working paper: `git show origin/crew/cloud-briefs:345/design.md`.
4. On `main`: `SessionDocuments.kt`, `ConsumerSession.kt`, `ReportQueue.kt` and `PendingDocument.kt` in `consumer`, and `Conversation.kt` and `Measurements.kt` in `producer`.

# Base and branch

Your branch is `crew/345-design-repair`, made from `9f2259bbd163b5f79c184cf0776270643a0ba621`, the head of `docs/345/patch-design`. Never push to `docs/345/patch-design`.

The base has three commits: `70696623` (the design file and the `research.md` entry), `6fb10696` (SC-020 in `spec.md`) and `9f2259bb` (T143 to T145 in `tasks.md`). Each repair is a commit with the message `fixup! <the full subject of the commit it repairs>` (`git commit --fixup=<sha>`). This is the one exception to the Conventional Commit rule. Do not fold them.

# Decisions that stay

The owner approved these seven choices on 2026-12-22. No repair changes them:

1. SC-020 is about one changed row, at the median and at the 95th percentile. A row on top is measured beside it.
2. A device that cannot use a patch answers with the new message `PatchNotApplied`.
3. The patch is part of contract version 1, before the first release.
4. The producer always checks each patch before it sends it.
5. The whole screen after a refused patch keeps the same revision.
6. No public event for a refused patch, for now.
7. Slice 2 is built even if slice 1 is fast on the phone.

# What to repair

1. Finding 1. Say that both `SessionDocuments.holdAside` and `SessionDocuments.replace` add the changes of a document held aside, and that neither may do that for a patch. Slice 3 needs a test for each: one where the second patch is pending and one where it is not. Give each its own break.
2. Finding 2, a design decision. The device must refuse a patch that passes the size rule. Decide where the sum of frame bytes is kept on the device, who adds to it, what resets it, and what happens to it on `PatchNotApplied`, on a declined pending document and on `OpenScreen`. Both sides must come to the same sum in each of those cases, or a correct producer would send patches that the device refuses. Work each case out and write the rule once, in "Limits", with the step in both data flows. Add the test to slice 3 with its break, and the state to the list of files that slice 3 changes. Say what the device can know about the size of a frame today, with the place in the code.
3. Finding 3. The table row must name the last whole `Screen` and every patch since, this one included.
4. Finding 4, one line for each: slice 2 reports the memory of the added map, the security rules that hold, the sentence that no code visits every node after a patch except the two walks that the design names (with a test in slice 2 if one is possible without counting calls inside a class), and that slice 6 needs its replay fixture moved to the new base. Drop one of these only when you can show that it is wrong or already said, and give the place.
5. Finding 5. Rules 17 and 18 of the contract text name every case that "Limits" and the end of "The device's indexes" name, and the other way round. Settle what happens with a patched document that Compose cannot measure: read what `main` does with such a whole `Screen` and keep the same behaviour for the user, then say it in one place and point to it from the others.
6. Finding 6, a design decision. Read what `ReportQueue` clears and when. Say what happens to a waiting `PatchNotApplied` in each of these cases, and add a slice 3 test for the one that could stop the screen for ever.
7. Finding 7, the three nits. T143 and T144 in `tasks.md` name the skill file and the contract texts.
8. One more, from the first run: `measurements.md`, section "SC-020 release checkpoint", says `rows-1000` ran "with one row changing each second", while the screen changes the ticker above the rows. Correct that sentence only. It goes into a commit of its own: `docs(spec): say what changes in the SC-020 checkpoint run`.

Do not stop at the list. After the repairs, read the whole design file once as the person who builds slice 3, and once as the person who builds slice 5, with only this file and the code on `main`. Repair what you would have to ask.

# Exact text

Plain, short English. No em dash. No bold text at the start of a line or a bullet. No sentence about the review, about this repair or about earlier versions of the text.

# Commands

- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`
- Resolve each relative link and anchor in the changed files with a throwaway script, since `check-links.py` does not read `specs/`.
- Parse each JSON block of the design file, with the cut numbers left out.

You may write a throwaway test in `consumer` or `producer` to prove a statement about today's code. Do not commit it.

# Done

- A table in the report: each finding, what you changed, and the place.
- For the two design decisions, the cases you worked through, as a table with the sum or the waiting message on both sides after each step.
- `git diff 9f2259bb..HEAD --stat` shows only the design file, `tasks.md` and `measurements.md`, and `research.md` only if its entry became wrong.

# What could go stale

SC-020 in `spec.md`, the entry in `research.md` and T143 to T145 in `tasks.md` must still agree with the design file.

# Out of scope

Code, the contract files themselves, `spec.md`, ADRs, a pull request, comments on issues.

# When stuck

If a repair would need one of the seven choices to change, leave that point as it is, and say in the report what the choice makes impossible and what you would ask the owner.

# Report

`crew/report-345-design-repair`, made from the head of your work branch, as the common rules say.
