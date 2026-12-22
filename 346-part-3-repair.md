Crew role: worker · Dispatched by: engineering-manager · Item: #346, slice 3 of 4, repair after the validation

# Goal and why

Slice 3 measures a pending document as soon as it arrives. The validation and the review found the same fault. After a "no" on arrival, the older path decides one frame later, and it can use sizes that were measured before a component wrote state. The user then sees a card in its old box, and the server gets the old size. The repair is written out and was tested. Your work is to land it, correct the texts, and arrange the commits so that they fit in three pull requests.

# Size

Medium. The code of the repair is given. The care is in the order of the commits: each one must build and pass its tests alone.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you touch the texts about the confirm rule.

# Base

Branch `perf/346/measure-on-arrival`, head `6d4a512a`. Its seven commits start after `0dbfce46`, which is slices 1 and 2. Your branch: `crew/346-part-3-repair`, made from `6d4a512a`. You may rewrite these seven commits on your own branch. Do not change `0dbfce46` or anything below it, and do not push to `perf/346/measure-on-arrival`.

# Read first

1. The validation report: `git fetch origin crew/report-346-part-3-validation` and `git show FETCH_HEAD:cloud-report.md`. Read all of it. It holds the rulings, the two patches and the new texts.
2. The design: `346/design.md` in the branch `crew/cloud-briefs`, sections 2 to 5 and "Text to land".

# What to do

1. Apply "Patch B", the test, on `6d4a512a` and see both new tests fail. Expected: `ScreenApplied(revision=2, shown=false)`, and the actual one is `shown=true` for revision 1.
2. Apply "Patch A" and see them pass.
3. Arrange the commits in this order. The names in brackets are the commits of today.
   - First group, at most about 750 changed lines: `4b2d786`, `f6b9374`, `cc88eff`, and then the rule for `composeHeld` with "Patch B". `composeHeld` alone already has the fault, so the repair belongs here. For this, `owns` in its three files and a callback with the off-screen sizes move forward from the second group.
   - Second group, below 1,200 changed lines: `f58bac5` with `2ee9fcd` and `6d4a512` folded in, and the rule for `follow`.
   - Third group: `f0c11d0`, the contract test. It must come after the second group.
4. Correct the texts, each in the commit whose behaviour it describes:
   - The KDoc in `internal/measure/StateWrites.kt`: `The distinct states written while [block] runs, at most [limit] of them. It also hears the writes of an off-screen composition.`
   - `specs/001-consumer-catalog-bridge/contracts/messages.md`, rule 3f, after "from what that frame measured": `A size measured before a component was seen writing Compose state is neither used for that decision nor reported. The component is measured again first.`
   - `specs/001-consumer-catalog-bridge/design/R20-measuring-on-arrival.md`: `Many components write state while they are composed or measured for the first time: one that draws a slot, uses a SubcomposeLayout such as BoxWithConstraints, a vector painter, an infinite transition, a scroll or a lazy list. A document that changes such a component is decided one frame later.`
   - In the same file, wherever it speaks about the notification after a no or about what the write observer hears, use the wording of rulings 4, 6 (question 3) and 8 of the report. Do not add a section for each of them. One or two sentences at the right place are enough.

If a text passes the second group over 1,200 changed lines, move the text about the write observer to the first group.

# Points of the code review

The review is the report on `crew/report-346-part-3-review`. It asked for changes. Read it after the validation.

1. Finding 1 (major) and finding 2 (medium) are the fault that Patch A repairs: a size from before a component wrote state is still used for the decision. The reviewer found it on two more paths, with proofs. Another thread can take the apply notification of the write to `held`, so no decision may depend on when a notification arrives. Repeat both proofs as throwaway probes, before and after Patch A:
   - The forced order of finding 1. Before: `shown=true` with a report of 40. After: `shown=false` and no report of 40.
   - The background thread that loops `Snapshot.withMutableSnapshot {}` with no sleeps, 3,000 rounds. Before: 1 of 400 and 2 of 1,500 wrongly shown. After: 0 of 3,000.
   - Finding 2, the host that stopped measuring and a card that an effect grows from 40 dp to 60 dp. Before: `ComponentMeasured [40]`. After: the first report says 60 and no report says 40.
   Patch B holds the case of finding 2 as a test. If a probe is still red after Patch A, stop and report the log. Do not add a sleep, a retry or a second notification to hide it.
2. Finding 3 (medium): in `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md`, move the paragraph "The device also decides sooner" out of the header list, to the part "Decision", after the paragraph that slice 1 added.
3. From the minor points: removing `DisposableEffect(measure) { onDispose { measure.release() } }` in `PendingHost.kt` and removing `offScreen = null` in `PendingMeasure.follow` fail no test. For each one, write a test that fails without the line, or take the line out if nothing needs it. Say which you did and why.
4. `messages.md`: the paragraph about the state of 2026-12-16 says "after their reports leave". Slice 1 corrects that sentence on its own branch. Leave it.

The other minor points stay as they are.

# Tests

Patch B has two tests. For each one show the break: leave out the call of `forgetSizesBefore` in `composeHeld`, and the one in `follow`, one at a time. Write which test fails for which break. If no test fails for the one in `follow`, write one more test for a host that is measured, on `Dispatchers.Main`, and say in the report how often it fails without the rule. The report of the validation says that the fault there is a race: it failed in 2 of 90 cold runs under load. If you cannot make it fail in every run, do not add a flaky test. Say so.

Run `ConfirmedShowContractTest` in 40 separate JVMs on the last commit, three at a time, and give the count of failures. One loop inside a single JVM does not show the fault.

# Commands

- While you work: `./gradlew :consumer:jvmTest --tests '*MeasureOnArrival*' --tests '*PendingMeasure*' --tests '*PendingHost*' --tests '*NotMeasured*' --tests '*ConfirmedShow*'`
- On each commit: `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest`
- The full check of the common rules on the last commit.

"Given a home tick with unchanged size" in the contract tests is a known race of the test itself, already repaired on `main` in `51f0fcba`. Your base does not have that repair. You may ignore this one failure, and you say so.

# Done

- Both tests of patch B are green on every commit from the one that adds them.
- The three probes of the review, before and after, with their counts.
- Each commit builds and passes the commands above alone. Give the exit code for each.
- `git diff --stat` for each of the three groups, in changed lines, without your report.
- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check` exit with 0.

# What could go stale

`git grep -n "composeHeld\|statesWrittenWhile\|from what that frame measured\|does not see writes" -- consumer specs docs .ai`: every hit must be true after your change, or be listed in the report.

# Out of scope

The change that lets a component with a slot be shown on arrival (question 2 of the report), anything for `SubcomposeLayout`, icons and transitions, slice 1 with its report queue, slice 4 on the phone, `tasks.md`, public API.

# When stuck

If a commit of the first group cannot pass alone without code of the second, stop there, keep the commits that work, and say in the report what is missing and which cut you would take instead.

# Report

The list of the common rules, and: the three groups with their commits and changed lines, and for each ruling of the validation what you did.
