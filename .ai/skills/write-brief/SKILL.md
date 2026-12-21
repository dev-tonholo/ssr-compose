---
name: write-brief
description: Use when writing a brief for a worker, reviewer, qa, repair or bot-fix dispatch in this repository, before sending it.
---

# Write a brief

The engineering manager owns every rejected delivery and finds the missing fact, example, command or check that would have prevented it. Write a clear brief with every detail the agent needs to succeed, even on the cheapest model.

## Brief template

Start with this exact line, filling in the role and item ID:

```text
Crew role: <role> · Dispatched by: engineering-manager · Item: <id>
```

`<role>` is one of `worker`, `reviewer`, `qa`, `advisor` or `system-architect`. A repair or a bot fix goes to `worker`.

Fill every slot in order. Mark a slot as not applicable with a reason when it has no work.

| Slot | What to write |
|---|---|
| Goal and why | Name the result, who needs it and the problem it solves. |
| Size and reason | Give the size and say what makes the work that size. |
| Skills | Name every skill this task needs, including in follow-up briefs. |
| Facts and decisions | Paste the specific values, signatures, rules and decisions the agent needs, each with `path:line`. Name the worktree, pinned base or head, and any setup the agent needs. Use short excerpts. Supply every needed fact the engineering manager already knows. A worker in its own worktree has no `.crew/` folder, and `.crew/` is not in git. Give a path you have checked on the worker's own host, or paste the excerpt the worker needs, including from the common worker rules. |
| Files to change | List each repo-relative path to add, edit or remove, including generated outputs and the command that updates them. |
| Exact text or example | Give the words to use or a worked example with inputs and outputs where the wording or shape matters. Include a boundary or failure case when it changes the result. |
| Commands | Give one plain command per line, with the working directory, setup, who runs it and what a pass looks like. Say when a fresh run or a second run matters. Say who runs each check. Gradle builds in separate worktrees may run in parallel; add `--no-daemon` when they share a machine, and coordinate only when a shared resource such as memory or a device needs it. For work that commits, give the signing test and what to do if it fails. |
| Done | List observable results and the proof for each, including per-commit checks when required. For behavior changes, name the exact break, the test command and the assertion that must fail without the change. |
| What could go stale | Name affected callers, contracts, tests, generated copies, docs and task records. Give the exact paths or search and the expected result. |
| Out of scope | Name the nearby files, behaviors and actions outside this task. Say where to report follow-up work. |
| When stuck | Say when to stop, how to reach the engineering manager and what evidence to include. |
| Report | Give the verdict choices and ask for the revision, changed paths, commands with exit codes, expected failure evidence, skipped checks with reasons and any output paths. |

## Fill the slots for the role

- Reviewer: Give the pinned base and head, the read-only scope and the rules and decisions to check. Ask for one deep pass, evidence for every finding at `path:line`, and the verdict rule: any critical, major or medium finding means `CHANGES REQUESTED`; minor findings and nits do not block, and the worker fixes them if quick. For a re-review, include prior findings, the repair range and what to check for new regressions.
- System architect: Name the mode (`design`, `validate` or `escalation`) and its inputs. Design needs the goal, exclusions and decisions already made. Validate needs the pinned delivery range and the design's validation checklist. Escalation needs the one question, the design it concerns and the evidence.
- QA: Give the build revision, target and setup, the exact steps and expected result at each step, and where to save evidence. Say which verdict to use if a required step is blocked.
- Repair: List every finding with `path:line`, the fix wanted and the check that proves it. Give the expected behavior in affected edge cases and any decisions that changed since the review.
- Bot fix: Give the thread IDs, the exact claims to check and the pinned head. Name a reproduction or check for each claim. Ask for a fix and proof for each confirmed claim, or evidence for leaving it open or skipping it.

## Codex workers

Give Codex a sequence it can finish without a person's approval. The engineering manager handles steps that require approval and runs the full `build check`. Keep every required gate in the brief, and for each one the engineering manager runs, name the exact command, the checkout to run it in and the revision.

Give the exact break and undo instructions together. Undo the break with `git apply -R` or by editing. In a linked worktree, reserve writes to `.git` for commands that start with `git add`, `git commit` or `git rebase`.

## Before sending

Read the brief as the cheapest model with no other context. Replace every vague "it", "the fix", "as before" and "the relevant" with the exact thing it means. Use commands you have run or read in this repo. For each earlier rejection on the item, put the missing line in the slot that would have prevented it.

## After the task

Append one tab-separated line to `.crew/brief-log.tsv` with these fields in order. Use `none` for the main finding and missing line if review found no issues.

```text
date<TAB>task<TAB>brief file<TAB>model<TAB>effort<TAB>review rounds<TAB>main finding<TAB>the line the brief was missing
```
