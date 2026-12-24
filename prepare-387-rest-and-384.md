Crew role: worker · Dispatched by: engineering-manager · Item: #387 and #384 (prepare the briefs for the rest of remote clicks and for the local switcher)

# Goal and why

Story 1 is the priority of the project. Two of its parts are left besides measuring: remote clicks on server nodes (T126, #387) and the local switcher (T127, #384). Two runs build the first halves of #387 right now. You write the briefs for everything after them, so that each can start the minute its base is there. The engineering manager checks your briefs and sends them to workers who know nothing but the brief.

# Size

Reading, and about seven briefs. Each brief is for at most 600 changed lines, tests included.

# Skills

`write-brief` for each brief, `system-architecture`.

# Base

`main`, the commit fb75ea90. Read also:

- `git show origin/crew/report-triage-story-3:cloud-report.md`, the part "The way to #387", and the briefs `387-read-remote-clicks.md` and `387-draw-remote-click.md` on `crew/cloud-briefs`. Their branches `feat/387/read-remote-clicks` and `feat/387/draw-remote-click` may be on origin when you read this. If they are, use the names in the code.
- `486-scene-task-watch.md` on `crew/cloud-briefs`: it changes `LiveScreen.kt`, `ScreenOpening.kt`, `ProducerLimits.kt` and a few lines of `Conversation.kt`.
- `343-send-off-main.md` on `crew/cloud-briefs`: it changes how `ConsumerSession` sends.
- `105-device-changes.md` on `crew/cloud-briefs`: it changes `Conversation.kt`, `OpenedScreen.kt` and the report limiter.

You change nothing on those branches.

# Part 1: the rest of #387

Steps 3, 4 and 5 of "The way to #387": the session handles a `Trigger`, the consumer sends it, and the contract test proves the whole way. For step 3 also settle: which thread runs the lambda, what happens to a trigger that arrives while a frame waits for its acknowledgement, the order of several triggers, and what the limit does. Rules 4 to 7b of `specs/001-consumer-catalog-bridge/contracts/messages.md` say what must be true.

# Part 2: the switcher

The design is accepted: `docs/adr/0018-local-switcher-for-interactions-without-a-round-trip.md`, and in `specs/001-consumer-catalog-bridge/design/R20-server-rendered-content.md` the table row `Switcher`, the point about `Local` clicks, `Switched`, `LocalSwitcher` and slice 7. T127 in `tasks.md` lists the tests. Do not design it again. Where the design leaves something open, write the question with your advice.

1. Find out what exists: `core` has the node, its checks and the message, the consumer has some of the drawing (`DocumentSwitcherTest`, `DrawnDocument.kt`, `MeasurableDocument.kt`, `DocumentReconciler.kt`), the producer has nothing that sends one. Say with `path:line` what is built and what is not.
2. The design is older than several changes: app components are measured on the device (ADR 0031), one frame is in flight at a time (ADR 0039), only the rows that changed are looked at (#554), and the consumer keeps confirmed sizes. Check each sentence of the design against them and name what no longer fits.
3. Cut the work into parts that stand alone, for example: the producer composes and lays out every variant and sends the node; the consumer shows a variant at once, keeps the choice and sends `Switched`; the session takes `Switched` with its limit and its order; the contract test. Say what can run side by side.

# What a brief must have

Follow the section of that name in `triage-open-tasks.md` on `crew/cloud-briefs`.

# Report

On `crew/report-prepare-387-rest-and-384`: `cloud-report.md` with the order of the briefs, what each waits for, which files two briefs share, what in the design no longer fits, and the questions for the owner. The briefs in `briefs/387-<short name>.md` and `briefs/384-<short name>.md`. Push after each finished brief. The first line says `UNFINISHED` until the last push.

# Done

A worker could start each brief the minute its base is on a branch.

# Out of scope

Writing product code, callbacks of app components (T065 to T068 beyond the click), a new design.

# When stuck

If a branch you need is not there yet, write the brief against the brief of that branch and mark what could change.
