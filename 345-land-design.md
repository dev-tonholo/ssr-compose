Crew role: worker · Dispatched by: engineering-manager · Item: #345, the approved design of the message that sends only what changed

# Goal and why

The design of the patch message is finished, and the owner approved its seven choices on 2026-12-22. It exists only as a long working paper outside the repository. Bring it into the spec folder, so that the people who build it later read one short, true text. No code changes, and no contract changes yet.

# Size

Medium: one new design file, one short entry in `research.md`, and small edits in `spec.md` and `tasks.md`. Under 900 changed lines in total.

# Skills

`system-architecture` first.

# Base

`main` at `9aaa610acb795737d6fe3f8f685c1998ca2d1c37`. Your branch: `docs/345/patch-design`. Conventional Commits with type `docs`.

# Read

- The working paper: `git show origin/crew/cloud-briefs:345/design.md`, all of it.
- `.ai/rules/documentation.md`, and how `research.md` and one design file work together: the entry "A short child loop (T152, #343)" and `design/T152-short-child-loop.md`.
- SC-017 to SC-021 in `spec.md`, tasks T143, T144 and T145 in `tasks.md`, `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md`.

# The seven choices, approved

1. SC-020 is about an update that changes one row of a 1,000-row screen, at the median and at the 95th percentile. A row added on top is measured in the same run and reported next to it. It does not decide the result.
2. A device that cannot use a patch answers with a new message, `PatchNotApplied`.
3. The patch is part of contract version 1, before the first release.
4. The producer checks every patch before it sends it.
5. The whole `Screen` that follows `PatchNotApplied` keeps the revision of the patch.
6. No public event tells the server developer about a refused patch, for now.
7. The device's indexes (slice 2) are built even when slice 1 is fast.

The start condition did not change: no code of T143 or T144 before SC-017 and SC-019 are met and SC-020 still fails. Part 16 of the paper lists what must be true.

# What to do

1. New file `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`. It holds, in plain words: why; the two messages with the two examples; what counts as one change; the data flow on both sides; when the whole screen is sent; the limits and the hostile sides; what the device holds and its indexes; the slices with their tests; the start condition of part 16; the figures of part 7, each marked as measured on a desktop, measured on the phone, or worked out; the texts to land in the contracts, kept word for word as a last section "Texts for the contracts", so that nobody has to write them again; the rejected ideas in one line each. Say at the top that nothing of this is built.
   Leave out: the prototype's code, the raw figures of each run, the story of the run, the questions that are now answered. Where the paper offers options for a choice above, write only the choice and its reason.
2. `research.md`: an entry in the part R20 in the form of its neighbours (Decision, Why, Alternatives considered, Details with a link), at most 12 lines.
3. `spec.md`, SC-020: choice 1 changes its wording. Suggested: "Decoding and preparing one update of a 1,000-row screen that changes one row takes at most 50 ms at the median and at the 95th percentile on the reference device, off the main thread. An update that adds a row on top is measured in the same run and reported next to it. If the first takes longer once SC-017 and SC-019 are met, the producer sends only what changed."
4. `tasks.md`: T143 and T144 name files that this design replaces. Give them the slices of the design, with the file names of its part 15 and the link to the new file, and keep the start condition. T145 names the second case of choice 1. Keep the task numbers, and do not mark anything done.
5. Look for other sentences that the choices make wrong: `git grep -nE "ScreenPatch|SC-020" -- specs docs .ai`. Fix only what is wrong now. Contracts, `data-model.md`, `docs/limitations.md`, the skill and the ADRs stay as they are until the code exists.

Check each fact against `main` before you write it. The paper was written on `0f7722c8`, and since then the first show of a document (#483) and the drawing loop (#468) changed. Where a line number or a file moved, write the current one or leave it out. The phone figures of T152 are in `measurements.md` now. If they change a figure of the paper, use the new one and say so in the report.

No em dash, no bold label at the start of a paragraph or a bullet, short sentences, no wordy phrases.

# Commands

- `python3 .ai/scripts/check-links.py`
- `python3 .ai/scripts/sync-agents.py --check`
- `git diff --stat 9aaa610a..HEAD`
- A search for the em dash character in the new file, which must find nothing

The full Gradle check is not needed: only Markdown changes.

# Done

A developer who never saw the paper can build slice 1 from the new file. The report has a table with each section of the paper and where it went, or why it was left out, and a list of the facts you corrected.

# What could go stale

Links to headings in `research.md`, and the sentences found by the search of point 5.

# Out of scope

Code, the contracts, an ADR, issue texts, SC-017, SC-018, SC-019 and SC-021.

# When stuck

If a choice above contradicts the paper or the spec, follow the choice, and name the contradiction in the report.
