DONE

# Report of 387-repair

Branch `fix/387/remote-clicks`, last code commit `df4426d`, nine commits on `987ace83a`. `git diff origin/crew/base-387 df4426d` shows only the six points and their tests.

## What was done

1. `a3c97b096` is folded into the commit that orders taps and device changes. Its test is replaced there by the tests that commit already had.
2. `docs/limitations.md` says that a click lambda must not block. `producer-api.md` has one sentence with a link to it.
3. `DeviceChangeTest` has the test of the review.
4. A tap owes a read only when it rendered or ran a lambda.
5. A long action ID is reported only while the budget gives a unit. Rule 7b says so.
6. `tasks.md` lost the old T126 words. The long test signature is wrapped, its name is unchanged.

One existing test changed its expectation because of point 5: `given no trigger left this second, when an action ID of 33 characters arrives, then no event carries it` now expects no event at all, not one `MessageRefused`.

The new order applied with conflicts in `LiveScreen.kt` and `DeviceChangeTest.kt` only. No later commit touches them, so both files were taken from `114c5bbad` and point 4 was applied again.

## Commits and their checks

A is `./gradlew :producer:check --configuration-cache`. B is `./gradlew :producer:check :consumer:check :contract-tests:check --configuration-cache`. All ran with `-I <mirror init script>`.

| # | Commit | Subject | Check | Exit |
|---|---|---|---|---|
| 1 | `149da0bfb` | feat(producer): send the click of a clickable node as a remote click | A | 0 |
| 2 | `77a0572a3` | feat(producer): run a remote click in a snapshot | A | 0 |
| 3 | `d9f2e13be` | feat(producer): refuse a node with more than one click modifier | A | 0 |
| 4 | `cd06fd3cf` | feat(producer): queue a trigger for the scene thread | A | 0 |
| 5 | `d60b0a690` | feat(producer): run a remote click when its trigger arrives | A | 0 |
| 6 | `6048e40d7` | feat(producer): run taps and device changes in the order they arrive | A | 0 |
| 7 | `dbee92b36` | feat(consumer): make a server node with a remote click tappable | B | 0 |
| 8 | `65eae429e` | feat(consumer): send a trigger when a remote click is tapped | B | 0 |
| 9 | `df4426d8a` | test(contract): tap a remote click on a real pair | B | 0 |

| Pull request | Commits | `git diff --shortstat` |
|---|---|---|
| 1 | 1 to 4 | 20 files, 633 insertions, 29 deletions |
| 2 | 5 | 25 files, 835 insertions, 64 deletions |
| 3 | 6 | 9 files, 389 insertions, 106 deletions |
| 4 | 7 to 9 | 17 files, 772 insertions, 55 deletions |

## Other commands on `df4426d`

| Command | Exit |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (expected as root) |
| `:producer:test` (`DeviceChangeTest`, `LiveScreenTriggerTest`) and `:contract-tests:jvmTest` (`RemoteClickContractTest`), with `--rerun`, 10 times | 0 each time |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

Maven Central did not serve some artifacts, so every Gradle run after the first used an init script outside the repository that points at its Google mirror. The first run without it exited 1.

## New tests, red before the code and with their breaks

| Test | Red before the code | Break and failed assertion |
|---|---|---|
| `given a shown screen, when a trigger for an unknown action arrives, then the screen is not read again` | `expected: <1> but was: <2>` | owe a read for every tap: fails on the same assertion, tried on commit 5 and on commit 6 |
| `given a limit of 2, when five action IDs of 33 characters arrive, then two are reported` | two `MessageRefused` expected, five seen | report without asking the budget: same assertion. The changed test failed too, `expected: <[]>` with one `MessageRefused` |
| `given a report and then a device change, when both wait, then the report is stale` | passes on the old code, it is a missing test | `applier.apply` before `takeInputs`: `expected: <0.0> but was: <300.0>` |

Each break was undone.

## Skipped

Everything that needs a device or an emulator.

## Noticed and not changed

- A valid click that writes nothing still costs one read, since its lambda ran. The review says the same.
- No test covers an ignored trigger that had to render first, which now still owes a read.
- The other nit of the review about two breaks that no test catches is not part of this brief.

## Open questions

None.
