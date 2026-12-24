Crew role: worker · Dispatched by: engineering-manager · Item: named in your prompt (find what can start now)

# Goal and why

Many tasks of this project are open, and the crew can build several at the same time. Before that somebody must know, for each one, what is built already, what is missing, what blocks it and which files it touches. Your prompt names the tasks. You give back a table with the state of each one, and a finished brief for each one that can start now. The engineering manager checks your briefs and sends them to workers who know nothing but the brief.

# Size

Reading only, wide rather than deep, except where you write a brief: there every fact must be right.

# Skills

`write-brief` (in `.claude/skills/write-brief/SKILL.md`) for each brief, `system-architecture` before you judge a boundary or a contract. `build-and-verify` only if you run something.

# Base

`main`, the commit your prompt names. You change nothing in the repository. You have only your report branch.

# How to look at a task

1. Read its line in `specs/001-consumer-catalog-bridge/tasks.md` in full, and what it points to: the contracts, `data-model.md`, `research.md`, the design documents and the ADRs. A task without a line there is a GitHub issue. Read it with a plain web request to the public API, `https://api.github.com/repos/dev-tonholo/ssr-compose/issues/<number>`, and its comments under `/comments`.
2. Search the code for each class, function, file and test it names. A task is often half built by another task. Say what exists, with `path:line`.
3. Many lines are older than decisions that came later. Newer wins in this order: ADRs, `contracts/`, the design documents, `tasks.md`. Examples: events are a flow, not an observer (ADR 0034), CBOR is the only codec for screens (ADR 0042), the producer renders the screens (ADR 0010 and `design/R20-*`). When a line of `tasks.md` is out of date, say what it should say now.
4. Decide its state: done, partly done, open, or blocked. For blocked name the exact blocker: a task that is not merged, a decision only the owner can take, or a phone.

These items are being built now, so treat what they add as coming soon, and name them as the blocker when a task needs it: #49 and #50 (the steps for catalog bundles in `tooling`), #52 (bridge parameters for values, choices and lists), #59 (renderers, only its design), #386 (load tests), #423, #486 (`ProducerLimits.sceneTaskLimit`, `LiveScreen`, `ScreenOpening`), #343 (`ConsumerSession.kt`, `ReportQueue.kt`, `PlacedNodes.kt`, `DocumentReconciler.kt`, `HandledEffect.kt`).

# What can start now

A task, or a part of it that stands alone, that needs nothing which is not on `main`, needs no decision of the owner and does not change a file of the list above. Prefer parts of at most 500 changed lines, never more than 1,000. Tests come with the code they test, never as a task of their own, unless the code exists already.

A change of the public API that the contracts describe word for word may start. One that they do not describe is a decision of the owner: write the question instead of a brief, with the options and your advice.

# What a brief must have

Every slot of `write-brief`, in its order, and these points, because earlier briefs failed on them:

- every signature, rule and limit pasted, with `path:line`, not "see the contract"
- each test as one row of a table: its name as `given X, when Y, then Z`, and the break of the code that must make it fail
- each file to add, change or remove, with its full path
- the texts that the change makes wrong: contracts, ADRs, KDoc, `docs/`, the line in `tasks.md`
- one commit message for each step, each step green alone
- what is out of scope, and what to do when a fact does not fit
- the worker has 4 cores, no phone and no emulator, and reads `common.md` of the branch `crew/cloud-briefs` first, so do not repeat what is there

Write each brief as you would want to get it: plain words, short sentences, nothing that the worker has to guess. Two briefs must not change the same file. If they have to, say which one goes first.

# Report

Put all of this on your report branch, `crew/report-<the name your prompt gives>`, in two commits or more:

- `cloud-report.md`: one table with a row for each task (number, title, state, what exists with `path:line`, what is missing, blocker, changed files, size), then the list of the briefs in the order you would start them, then the questions for the owner, then lines of `tasks.md` that are wrong
- `briefs/<issue number>-<short name>.md`: one file for each task or part that can start now, at most eight. Choose the ones that unblock the most

Push after each finished brief. The first line of the report says `UNFINISHED` until the last push.

# Done

Each task of your prompt has a row. Each brief can be sent as it is. Each fact in it was read in the code of the base commit, not taken from memory or from `tasks.md`.

# Out of scope

Writing product code, changing `tasks.md`, issues or labels, opening a pull request.

# When stuck

If the API of GitHub refuses you, use the text of `tasks.md` and say so. If two documents disagree and neither is newer, write it as a question for the owner and leave the brief out.
