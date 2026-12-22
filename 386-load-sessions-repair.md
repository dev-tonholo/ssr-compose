Crew role: worker · Dispatched by: engineering-manager · Item: #386 (T129, load test, slice 1), repair after the review

# Goal and why

The load test is the only proof that one server holds 10,000 open screens (SC-011). The review found that it can say "SC-011 met" for screens that prove nothing, that a failed run ends with exit code 0, that a dead session can count as held, and that one of its own tests fails at times. A measurement that can lie is worse than none. Repair it, with a test for each hole.

# Size

Small to medium: about 100 lines, all in `producer/src/loadTest` and two documents. The care is in the order of the commits, because the work becomes two pull requests.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you touch `research.md`.

# Base

Branch `crew/386-load-sessions-base`, six commits on top of `main` at `8cc24efb`. Your branch: `crew/386-load-sessions-repair`, made from it. You may rewrite these six commits on your own branch. Do not push to the base branch or to `test/386/load-sessions`.

# Read first

1. The review: `git fetch origin crew/report-386-load-sessions-review`, then `git show FETCH_HEAD:cloud-report.md`.
2. The design: `git show origin/crew/cloud-briefs:386/design.md`, sections 2, 7, 8 and 9.

All paths below are under `producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/` unless they say otherwise.

# What to do

1. `LoadRunTest.kt`, "given a producer that refuses the app": it fails at times, because the client's text ("was refused") and the event's text ("the producer reported Refused(...)") race for the first place. Assert on `CatalogVersionNotSupported`, which both texts must name. Do not order the two sources, and do not add a wait. Show the name in both texts by reading `LoadClient.kt` and the event class. Run `./gradlew :producer:loadHarnessTest --rerun` 20 times and give the count of failures.
2. `SessionsVerdict.kt`: a run with any screen but `rows` says "SC-011 not checked: the empty screen has no text of its own session, so a mix-up would not be seen" (use the label of the screen). Only the `rows` screen can meet SC-011. Test it with 10,000 held and the `empty` screen.
3. `LoadRun.conclude`: return 1 when SC-011 was checked and not met, and 0 when it is met or not checked. For this, the verdict must say more than a text. A small type with the text and whether the check failed is enough. Test both through `LoadRun.run()` or `sessionsVerdict`, whichever shows the exit status. A stop for heap or memory in a run that asked for fewer than 10,000 sessions still returns 0, as the design says.
4. `HeldSession.ended`: today every `CancellationException` is ignored, so a session that ends by itself with one (for example a `withTimeout` inside the producer) counts as held. Report it as a problem, unless the harness closed the session or the run is over. Note that `LoadRun.run` ends the sessions with `cancelChildren()`, and the scope is still active at that moment, so `isActive` alone does not tell the two apart. The simplest way that a reader understands wins.
5. Tests that are missing:
   - A session that ends early ends the run with status 1 and "ended early". Use a `Producer` whose `serve` returns after the first screen for one session, and a second case where it ends with a `CancellationException` that the harness did not cause.
   - A swapped run with 10,000 held is not "met".
   For each one show the break: make `ended` never report, and make the swap condition always true.
6. `HeldSessions`: a session that ended must not stay in `count`. Either take it out, or say in the summary line how many ended. Choose the one with less code. The line `held N of M` must never count an ended session.
7. The report, `LoadReport.kt`:
   - In each stage, one line with the memory in use after a collection for each session, beside the budget of 2,867 KB. The budget is the owner's, written in `research.md` near "89 KB under the budget of 2,867 KB". Give the constant a name that says it is a budget for each session. The line says that it is compared by eye and not a check, for example: `stage 3: in use after a collection 1976 KB per session with the one-off costs, budget 2867 KB (reported, not checked)`.
   - At the end, one line that says what this run does not check: the ten catalog versions (T103), the time to the first screen (SC-005), the frames sent while idle and the memory budget.
   - One sentence in `research.md`, at the place the slice landed its text, about the fake app's own share: about 1.5 KB for each session, measured by the review with 4,000 clients, which is 0.2% of a `rows` session and 3% of an `empty` one.
8. `specs/001-consumer-catalog-bridge/quickstart.md` section 8: delete the line "Not built yet (T103): there is no `loadTest` task.", since the paragraph after it describes the task.
9. `research.md`: add the command of the full run (design section 9) if it is not there.

# Commits

Two pull requests, each below 1,200 changed lines, each commit building and passing `:producer:check` alone:

- First pull request: the source set and its settings, the fake app, the memory in stages. These are the commits `4f265db9`, `1f1ad3ea` and `1b114428`. One thing moves out of them: the tasks `loadTest` and `loadTestArgs` in `producer/build.gradle.kts` name the main class `SessionLoadKt`, which only arrives in `3cac6a05`. Move both tasks to that commit, so that `main` never has a task that cannot run. The source set and `loadHarnessTest` stay in the first commit. Leave the rest as it is, unless a file needs a change from the list above.
- Second pull request: the run, the report and the verdict, and the documents. Fold each repair into the commit that brought the code. A test goes with the code it covers.

One line Conventional Commit messages with no trailer. Keep the titles of today when the content is the same thing.

# Proof

- Each new test red first, and red again under its own break, with the message.
- `./gradlew :producer:loadTest -PloadArgs="sessions=300 stage=100"`: copy the lines it printed into the report.
- `./gradlew :producer:loadTest -PloadHeap=256m -PloadArgs="sessions=10000 stage=100"` must end with a failed build now, and say "SC-011 not met".
- `./gradlew :producer:loadTest -PloadArgs="sessions=10000 stage=2500 screen=empty"` held 10,000 on the review's machine. It must say "SC-011 not checked".

# Commands

- `./gradlew :producer:check` on each commit
- `./gradlew :producer:loadHarnessTest --rerun`, 20 times on the last commit
- The full check of the common rules, once, on the last commit. `LayoutlibRuntimeUnpackTest` "read-only home with no cache" fails on your machine because it runs as root.
- `python3 .ai/scripts/check-links.py`

# What could go stale

`plan.md`, `quickstart.md`, `research.md` and `tasks.md` already name the task. Search them for "loadTest" and "SC-011" and correct what your change makes wrong.

# Out of scope

Slices 2 to 6 of the design, library code in `producer/src/main`, a claim about SC-011 from your machine, the ten catalog versions (T103).

# When stuck

If a test can only pass with a sleep or a retry, stop and report why. Do not add one.

# Report

As in the common rules. Add a table that says, for each of the nine findings of the review, the commit that repairs it and the test that guards it.
