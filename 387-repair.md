Crew role: worker · Dispatched by: engineering-manager · Item: #387, repair after the combined review

# Goal and why

A tap on a server node runs the developer's code on the server. The review of the whole branch found that the order of taps and device changes holds, and asked for a repair: one commit is red on its own, no text says that a click lambda must not block, and four small points. After this the work goes out as four pull requests, so the commits also get a new order.

# Size and reason

Medium. Little new code, about 80 lines, and a new order of ten commits, each of which must build and pass alone.

# Skills

`build-and-verify`, `system-architecture`. If you have it: `kotlin-coroutines-guidance`. Follow `common.md`.

# Facts and decisions

- Start: branch `crew/base-387`, head 114c5bbad9442f1aa18ef753cc6cf2f74d14132c. It has ten commits on `987ace83a`, which is the base of all your work. `git log --oneline 987ace83a..origin/crew/base-387`. Your branch: `fix/387/remote-clicks`, from that head.
- The review: `git show origin/crew/report-387-remote-clicks-review:cloud-report.md`. It read an older state of the same work (`32d54e64`), so its commit ids differ. Its line numbers can be off by a few.
- `P` is `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal`.

The points:

1. Finding 1, red commits. `a3c97b096 test(producer): keep the order of a tap and a device change` expects what only `114c5bbad feat(producer): run taps and device changes in the order they arrive` does. Fold it into that commit.
2. Finding 2, a blocking click lambda. `docs/limitations.md`, section "Single scene thread": say that the lambda of a click runs on the scene thread too and must not block, that slow work goes to a coroutine of the screen (`rememberCoroutineScope()` and `withContext(Dispatchers.IO)` inside it), and that work started that way is not undone when the lambda throws. `specs/001-consumer-catalog-bridge/contracts/producer-api.md`, the point that starts with "Every screen of the process is composed": one sentence that a click lambda must not block either, with a link to that section. The details stay in one place, `docs/limitations.md`.
3. Finding 4, a missing test. Add the test of the review to the test class that holds the device changes, `DeviceChangeTest`: `given a report and then a device change, when both wait, then the report is stale`. The break: in `P/LiveScreen.kt`, `applier.apply(...)` before `takeInputs(...)`. Expected with the break: the width is 300.0 in place of 0.0.
4. Finding 5, a read for nothing. In `P/LiveScreen.kt`, `takeInputs` sets `readOwed = true` after every tap. `runClick` returns whether it rendered or ran a lambda, `runTap` becomes `(ActionId) -> Boolean`, and only then a read is owed. New test in `LiveScreenTriggerTest`: `given a shown screen, when a trigger for an unknown action arrives, then the screen is not read again`. Look at how the other tests of that folder count reads or renders. Break: set `readOwed` for every tap.
5. Finding 6, reports without a limit. In `P/session/Triggers.kt` a trigger whose action ID is too long is refused and reported, and the report takes a unit of the budget: with no unit left nothing is reported. Rule 7b of `specs/001-consumer-catalog-bridge/contracts/messages.md`: "refuses and reports an action ID longer than 32 characters" becomes "refuses an action ID longer than 32 characters and reports it within the same limit". New test next to the ones of the long action ID: with a budget of 2, five such triggers give two `MessageRefused` events. Break: report without asking the budget.
6. Nits: `specs/001-consumer-catalog-bridge/tasks.md:353` loses ", and its click case waits for T126". `LiveScreenTriggerTest.kt:63` gets at most 120 characters.

Do not change anything else of the review. The order of reports against taps stays as it is.

# The order of the commits

| Pull request | Commits, oldest first |
|---|---|
| 1. The producer reads a click and has a way to run it | `149da0bfb`, `77a0572a3`, `d9f2e13be`, `cd06fd3cf` |
| 2. The producer runs a click | `37e93edb2`, with points 2 and 5 and the nits folded in |
| 3. Taps and device changes in one order | `114c5bbad` with `a3c97b096`, points 3 and 4 folded in |
| 4. The app sends taps | `55d833324`, `ff70f7d26`, `476b2e14c` |

- So `114c5bbad` moves before the two consumer commits and the contract test. What it changes in `consumer` or `contract-tests`, if anything, goes into the commit that made those lines.
- Keep the subjects. Nine commits in the end, one line each, no trailer.
- At most 1,200 changed lines for each of the four groups (`git diff --shortstat` over the group).
- `git diff origin/crew/base-387 <your head>` must show the six points and nothing else.

# Files to change

The ones named above, and their tests.

# Commands

- `./gradlew :producer:check --configuration-cache` on each of the first six commits
- `./gradlew :producer:check :consumer:check :contract-tests:check --configuration-cache` on each of the last three
- The full check of `common.md` once, on the head.
- `python3 .ai/scripts/check-links.py`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. The build plugins and the TestKit home need it too.

# Done

- Nine commits, each green with the command of its group. Give the exit code of each.
- Each new test was seen red with its break. Give the failed assertion.
- `DeviceChangeTest`, `LiveScreenTriggerTest` and `RemoteClickContractTest` pass 10 times in a row on the head.

# What could go stale

The KDoc of `LiveScreen.trigger`, `takeInputs` and `Triggers`. Read them after the change and correct only what is wrong.

# Out of scope

A limit on `TriggerDropped` events, the order of reports against taps, `consumer` code, `docs/adr`.

# When stuck

Two tries on the same problem, then stop and report what you saw. If the new order of commits gives a conflict you cannot settle by keeping both sides, keep the old order, fold only `a3c97b096`, and say so.

# Report

As `common.md` says, `crew/report-387-repair`. Verdict: DONE, PARTLY DONE or BLOCKED. A table of the nine commits with their check, and the lines of each group.
