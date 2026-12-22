Crew role: worker · Dispatched by: engineering-manager · Item: #194 (contract documents that say something the code no longer does)

# Goal and why

The contract documents were written before the code. Some sentences describe an older design, and server and app developers will read them as the truth. Find those sentences, prove each one with the code, and correct it.

# Base

`main` at `32636dd5`. Your branch: `docs/194/contract-text`.

# Part 1: the contracts

Files, in `specs/001-consumer-catalog-bridge/`: `contracts/producer-api.md`, `contracts/consumer-api.md`, `contracts/messages.md`, `contracts/font-bundle.md`, `quickstart.md`. Also `docs/limitations.md`.

Read every sentence that states what the code does, and check it against `core`, `consumer`, `producer`, `producer-text-layoutlib` and `samples` at the base commit: names, signatures, default values, limits, order of messages, what happens on an error.

- A sentence is wrong only when the code or a test shows it. Note the `path:line` for each one.
- Some text describes work that is not built yet: the switcher (T127), fonts from the app (T128), resize of an open screen (#340), patches (T143 and T144), and other user stories. Leave it, unless it reads as if it already works. Then add in few words that it is not built yet, with the task or issue number.
- Correct a sentence with the fewest words. Do not restructure, do not polish style, do not touch sentences that are right.
- When the code looks wrong and the document looks right, change nothing. Put it in the report under "the code may be wrong".
- Two other branches change these places. Leave them alone: rules 3b, 3f and 13 of `messages.md` and the paragraph above rule 1, the paragraph of `consumer-api.md` that explains when a pending document is shown (near line 45), and everything about resizing or `ScreenSpace`.
- Run each command of `quickstart.md` that needs no phone, and say what it printed.

# Part 2: three records still marked "Proposed"

`docs/adr/0021`, `0022` and `0023` say "Status: Proposed", although the code seems to be built that way. Do not change their status: only the owner accepts a record. For each one, write in the report: the decision in one sentence, whether the code does it (with `path:line`), which parts of the record are no longer true, which later record changed it, and what the owner would be accepting. Keep each one under 15 lines.

# Commits

One per document that changed, for example `docs(spec): correct the producer contract to match the code`. No commit when nothing was wrong.

# Checks

- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check` exit 0
- `git diff --stat 32636dd5` shows only Markdown files
- the full Gradle check is not needed, because no code changes

# Report

A table: file and line, the old words, the new words, the proof in the code. Then "the code may be wrong", then part 2, then what you did not check.

# Out of scope

`research.md`, `plan.md`, `spec.md`, `tasks.md`, `measurements.md`, the text of any ADR, `.ai/`, code.
