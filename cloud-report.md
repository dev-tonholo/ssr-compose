CHANGES REQUESTED

Review of `docs/345/patch-design` at `9f2259bbd163b5f79c184cf0776270643a0ba621`, base `9aaa610acb795737d6fe3f8f685c1998ca2d1c37`. The seven approved choices are not judged again. Below, `R20` is `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`.

## Findings

### 1. Medium: the warning about declined changes names only one of the two places that add them

`R20:213` says that `SessionDocuments.holdAside` adds the changes of a pending document, and that for a patch they "must be dropped, not added". On `main`, `SessionDocuments.replace` adds them too: `changes = changes + showing.changes` from `pendingChanges`. The working paper said "`SessionDocuments` adds the changes". The shorter text narrowed it to one function.

The case that goes wrong: revision 41 is shown with component 7. Pending revision 42 leaves it out and is declined. The next frame is usually not pending (rule 3f), so a patch from 41 goes to `replace`, not to `holdAside`. A builder who changes only `holdAside` still forgets component 7, and its state is lost. Slice 3 test 5 (`R20:441` table) does not say whether its second patch is pending, so it can pass with that fault.

Proof: a throwaway test in `consumer/src/commonTest` showed revision 1 with component 7, held aside a revision without it, then called `replace` with changes counted from the shown document. `./gradlew :consumer:jvmTest --tests '*ZzReplaceProbeTest' --configuration-cache` exited 1 with `AssertionError`: `leftComponentIds` was not empty. A whole-screen reconcile against the shown document stood in for the patch. The test is removed.

Fix: say that both `holdAside` and `replace` add the changes held aside, and that neither may for a patch. Say in test 5 that the patch is not pending, or test both.

### 2. Medium: the device's side of the size rule is in no step and no test

`R20:292` and contract rule 17 (`R20:590`) say that the device refuses a patch that passes the size rule. It is also the only answer to "growing the document with small patches" from a hostile producer. But the consumer's data flow (six steps before `R20:213`) never checks it, nothing says where the consumer keeps the sum of frame bytes, and no test of slices 1 to 3 covers it. Slice 5 tests 10 and 11 cover only the producer. `ConsumerSession` passes a decoded message on and drops the frame size today, so this needs new state.

A builder can ship slices 2 and 3 with no device bound and every listed test passes. This is by reading. The working paper has the same gap.

Fix: add the step to the consumer's data flow (where the sum is kept, that a whole `Screen` resets it) and a slice 3 test, for example "given patches whose bytes pass the size rule, when the next one arrives, then PatchNotApplied is sent", with the break "do not add up the bytes".

### 3. Minor: the "whole screen" table states a weaker size rule

`R20:224` says "The patch and the last whole screen together are over the size rule". The limit (`R20:292`, rule 16) is the last whole `Screen` plus every patch after it. A builder who follows the table row never adds up earlier patches. Fix: "The last whole screen and every patch since, this one included, are over the size rule".

### 4. Minor: things from the working paper are gone, and the report's reason does not cover them

- Part 11 asked slice 2 to report the device's memory for the extra map (`parentsById`). `R20` asks for no such figure in slice 2.
- Part 11 named rules 3, 5 and 7 of `.ai/rules/security.md`. `R20` names none.
- Part 17 point 12, "after a patch no code visits each node, except the two walks", is stated nowhere. The index table implies it, but no sentence forbids a third walk and no slice 2 test would catch most of them.
- Part 15, slice 6: the SC-020 run needs "its fixture moved to the new base". The replay fixture patches `683103dd`. `R20:494` leaves this out.

The worker's report says part 11 "restates the constitution" and that part 17's points are in other sections. Neither is true for these. Fix: add one line for each.

### 5. Minor: contract texts and design sections disagree on what is refused

- Rule 17 (`R20:590`) lists what makes the device answer `PatchNotApplied`. It omits "a node in `nodes` has another kind" and "a changed node is also removed", which `R20:285` and slice 1 test 8 have.
- Rule 18 (`R20:591`) omits an empty run of `places` and an empty splice, which the limits table says the decoder refuses.
- `R20:283` and `R20:285` read as if a node Compose cannot measure makes the patch "not fit". Today such a document ends the conversation as unreadable (rule 10), and slice 2 test 4 only expects a "not measurable" flag.

The first two come word for word from the paper, which the brief asked to keep. They should still be fixed before the text lands.

### 6. Minor, a question: does a waiting `PatchNotApplied` survive a problem?

Slice 3 puts it in `ReportQueue`. `replaceWithProblem` clears that queue except for the acknowledgement and what it waits behind. If a problem replaces the screen while `PatchNotApplied` is still waiting and the clear drops it, the producer waits for ever: the window is full and no other message opens it. `R20` does not say what a clear does with it. By reading only. Fix: say that only a new `OpenScreen` or the end of the conversation may drop it.

### 7. Nits

- `R20:360`: the pending ticker's 267 bytes also lack the `type` field. Only two of the three patch figures say how they count it.
- T143 gives slice 5 the ADR, `docs/limitations.md` and "the rest of the contract text" but not the `system-architecture` skill, which `R20:474` lists. T144 does not say that the contract texts land with slice 3.
- Slice 6's new case that adds a row on top must use `key(...)`. The probe screens in `samples/server` build rows in a plain loop, so copying them would measure a whole screen.

## The checks

1. Brief lines: all done. SC-020 has the suggested words, the `research.md` entry is 10 lines, T143 to T145 keep their numbers and nothing is marked done. Only the four expected files changed. The paper's sections are accounted for, except finding 4.
2. Wrong behaviour: followed the five cases. A pending patch is the same in contract, flow and tests. A declined pending document then a patch: finding 1. A problem on screen: consistent, see finding 6. A retry with a patch on its way: consistent (`Measurements.openingScreen` forgets the awaited revision, also while a send is in progress). A patch over the size rule: findings 2 and 3.
3. Proofs: finding 1 by a probe. The others by reading, marked as such.
4. Tests: no code tests were delivered.
5. Each of the three commits: `python3 .ai/scripts/check-links.py` exit 0 (286 links, 0 broken), `python3 .ai/scripts/sync-agents.py --check` exit 0, and a throwaway link and anchor check of the changed files, 0 broken. No detekt or module tests, because only Markdown changed.
6. Rules: one-line Conventional Commit subjects with no trailer. No em dash in `R20`. `git diff --check` exit 0.
7. Documents: searched `specs/`, `docs/` and `.ai/` for `ScreenPatch`, `SC-020`, T143 to T145 and "patch". Nothing now says the opposite. The older SC-020 wording in `R20-working-by-change.md` and the "patch would not remove the loop" lines are dated records. SC-020, T143 to T145, the `research.md` entry and `R20` agree.

## Facts and figures checked

- The names, paths and behaviour of `ConsumerSession.decode`, `FrameNumbering`, `Conversation`, `ReportQueue` and `Measurements` match `main`, except finding 1. `ConsumerSession.shownDocument` does not exist, as the worker says. `2107c848` is on `main`. Rule numbers match `contracts/messages.md`.
- Limits (128 levels, 10,000 components and slots, 8 MiB, 20 per second, 100,000 dp) match.
- The phone figures match `measurements.md`: SC-020 checkpoint, T149, T152 and SC-019, with their units. `rows-1000` does change the ticker above the rows (`ProbeScreens.kt`), so `R20` is right where `measurements.md` says "one row".
- The desktop figures match the paper. They were not run again. 1,007 + 656 + 2,214 = 3,877.
- All five JSON blocks parse with the cut numbers left out. Example 1 and the contract's one-text example are 230 bytes, which is 209 plus the `type` field. The positions of examples 1 and 2 fit together: 1,000 rows of 23 dp give 23,032, one more gives 23,055, and `places` runs from 39 to 23,016.

## Skipped and noticed

- The full Gradle check, as the task says. Nothing on a phone.
- The first four Gradle runs of the probe failed on HTTP 429 from Maven Central. A later run got through.
- The questions in the worker's report (the gap between 30 and 50 ms, `measurements.md` on what the run changed) are still open.
