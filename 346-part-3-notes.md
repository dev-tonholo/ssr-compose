Crew role: worker · Dispatched by: engineering-manager · Item: #346 (measure a document on arrival, slice 3), the minor findings of the last review

# Goal and why

The review of slice 3 passed. It left four minor findings. Two of them are sentences in our documents that promise more than the code does, and the review bot reads those documents against the code. Repair the four before the pull request opens.

# Size

Small: about 40 lines. No change of behaviour, except that memory is freed sooner.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you touch `messages.md`, `rafaeltonholo-skills:kotlin-coroutines-guidance` if it is there.

# Base

Branch `crew/346-part-3`, head `2be7cf2540de3e4f169706320c193615febd1d99`. Your work branch: `crew/346-part-3-notes`, made from it. Do not push to the base branch. The commits up to `a2095c1e` are in pull requests already and must keep their content. Only `0c07baa1` and, if you must, `2be7cf25` may change.

# Read first

The review: `git fetch origin crew/report-346-part-3-repair-review`, then `git show FETCH_HEAD:cloud-report.md`, findings 1 to 4. The design: `git show origin/crew/cloud-briefs:346/design.md`.

# What to do

Paths start at `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/`, unless they say otherwise.

1. A pending document that follows a rejected one. The rejected document stays held and its tree uses the slot, so `precompose` gives nothing for the next one, and it is decided one frame later from the frame path. The review read this from the code and did not run it. Show it with a throwaway probe: how many frames pass from the arrival to `ScreenApplied` for a matching document that comes right after a rejected one, against one that comes after a shown one. Give both numbers in the report.
   On that path no written state is tracked, so a size from before a state write can decide when another thread takes the snapshot notification. The base did the same before slice 3. Do not fix it. Make these two texts exact, in plain words:
   - `specs/001-consumer-catalog-bridge/design/R20-measuring-on-arrival.md`: "no decision and no report may depend on when a notification arrives" holds only for the path on arrival and for a held document that is composed outside a measure pass. Say what happens for a document that directly follows a rejected one: it is measured in the next frame and decided after it, and a write that another thread announces late can still give an old size there.
   - `specs/001-consumer-catalog-bridge/contracts/messages.md`, rule 3f: "The component is measured again first." is not true on that path. Rule 3f is a contract, so keep it short: say what the consumer does when it saw the write, and that a write it did not see in time is corrected by the next measurement, which the server still applies.
   - `docs/limitations.md`: one sentence, beside the other limits of #346 there.
2. Rule 3f says the consumer "sends what it measured and then `ScreenApplied`". `ScreenApplied` with `shown = false` can leave before its report, when the sizes were dropped and nothing measured again yet. Say so in one sentence, and that the server applies the late report. Check that in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/ReportApplier.kt` before you write it.
3. `screen/PendingMeasure.kt`, `follow`: after a document is shown or dropped, `offScreen` still holds the last tree, with its collector and sizes, until the next pending document. Free it where `release()` runs at the start of `follow`. Check that nothing between that line and the next composition of the slot reads it. No test for the memory, but every existing test stays green.
4. `screen/PendingMeasure.kt`, `confirms`: `shown === this.shown` has no test that fails without it. Find out if the live document can change between `canMeasure` and `confirms`, that is during the two `yield()` calls. If it can, write the test, red without the line. If it cannot, remove the line and the parameter, and say in the report why it cannot.

# Commits

Fold everything into `0c07baa1` (`perf(consumer): measure and decide on a pending document when it arrives`). Keep its title and the order of the seven commits. That commit has 1,177 changed lines and must stay at 1,200 or less. If the test of item 4 does not fit, put it into `2be7cf25` when it belongs there, or say so in the report. One line messages, no trailer, author and committer as `common.md` says.

# Commands

- On the changed commits: `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest --continue`.
- On the head: `./gradlew build -x functionalTest --continue --configuration-cache` (one known failure as root, `common.md` names it), `python3 .ai/scripts/check-links.py`, `python3 .ai/scripts/sync-agents.py --check`.

# Done

- The two frame counts of item 1.
- The changed sentences, quoted in the report before and after.
- The answer to item 4 with its proof.

# What could go stale

`git grep -n "measured again first\|when a notification\|as soon as it arrives" specs docs .ai consumer/src` for other copies of the same claims, `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md` and `.ai/skills/system-architecture/SKILL.md` among them.

# Out of scope

Making a document after a rejected one faster, tracking writes on the frame path, the producer, public API, `tasks.md`, phone checks.

# When stuck

If a repair changes when a document is shown, stop, leave that item out and describe it in the report.

# Report

`crew/report-346-part-3-notes`, file `cloud-report.md`, as `common.md` says: the new head, the commits with their line counts, one part per item, commands with exit codes, and anything you noticed and left alone.
