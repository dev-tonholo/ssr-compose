# Run report: 508-513 bot points

## Result

All five points are repaired. The full check has only the one expected failure for a root user.

- Work branch `crew/508-513-bot-points`, on `1eac5328`. Last code commit and branch tip: `9e98119`.
- Folded branch `crew/508-513-folded`, the 13 subjects on `9aaa610a`, tip `c199a38`. Its tree equals the work branch tree (`3957a4d9`).

Changed lines after folding (added plus removed): #508 1,194 (was 959), #513 1,155 (was 1,168), arrivals 1,200 (was 1,178), writes 577 (was 562). The arrivals part has no room left. The work itself is 316 added and 63 removed lines, which is over the brief's 250. Most of it is tests and the moves for point 5.

## Commits on the work branch

| Commit | Fixup of | Holds |
|---|---|---|
| `87ba080` | `e9cdbd1c` | point 3 |
| `a187148` | `22808b9a` | point 1 |
| `8fee40d` | `7bda1044` | point 4 |
| `ab1cc35` | `c3061894` | point 2, the warm up asks the host |
| `1ce24be` | `e9cdbd1c` | point 2, one sentence in the design |
| `b6e5729` | `9f668c3b` | point 2, no SC-005 claim after a warm up stop |
| `b93d2af` | `e04a3ea7` | point 2, no hold and no write after a warm up stop |
| `d0f933a` | `1eac5328` | point 2, the design sentence names the timed phases |
| `9e98119` | `c3061894` | point 5 |

Each code fixup passed `loadHarnessTest` and `detekt` on top of the ones before it. The other three only change text. I rewrote my own work branch once, with `--force-with-lease`: the first version of point 1 failed detekt (`TooManyFunctions`), so its three tests now live in `ProjectionBudgetTest.kt`.

## How the folded branch differs from a plain squash

- `SwapReadings.kt`, `SessionsVerdict.kt` and `SessionsVerdictTest.kt` moved from the `c3061894` commit into the `22808b9a` commit, because #513 came to 1,281 lines. `SwapUse` is used there by the verdict, and `SwapReadings` itself is first used one commit later. `Host` alone was not enough to move.
- `Host` gets `loadAverage()` in the `9f668c3b` commit, where the run starts to read it.
- In the `9f668c3b` commit the warm up stop guards `arrivals.newScreens`, and `e04a3ea7` turns that into a guard of `timedPhases`.
- The new test in `LoadRunArrivalTest` passes a producer until `e04a3ea7` gives the fixture a default one. The first fold failed to compile on this, and I fixed it.

## Point 1: sums

Example of the brief (100,000 KB heap and 200,000 KB native fixed, 1,000 KB each per session, budget 22,077,647 KB): the answer was 10,000 sessions and 11,604 MiB (22,082,496 KB). It is now 9,997 sessions and 11,601 MiB (22,076,424 KB).

One pinned figure changed, in `given a one-off cost in the first stage`:

- old: 856 sessions, 1,069 MiB: 1,094,656 + 250,000 + 856,000 = 2,200,656 KB of 2,200,000 KB
- new: 855 sessions, 1,068 MiB: 1,093,632 + 250,000 + 855,000 = 2,198,632 KB

The number is found by halves in `MemoryNeed.sessionsWithin`.

## Point 2: what the base reading is

No base is read when the warm up stops. No stage is read, so no projection is printed. The run prints "held 0 of N sessions ...; the ramp stopped for the memory of the machine". A run that asked for 10,000 sessions ends with status 1.

## Red output before the code

Point 1, `./gradlew :producer:loadHarnessTest --rerun`, exit 1:

```
given a budget short of one session in whole MiB: expected: <Projection(sessionsFit=0, heapSessions=0, heapMb=115)> but was: <Projection(sessionsFit=1, heapSessions=1, heapMb=117)>
given a budget that holds a run exactly: expected: <Projection(sessionsFit=9997, heapSessions=9997, heapMb=11601)> but was: <Projection(sessionsFit=9999, heapSessions=9999, heapMb=11603)>
given many sessions: The run takes 22082496 KB
```

Point 2, same command, exit 1:

```
given room that ends in the warm up: expected: <5> but was: <25>
given no room from the start: expected: <0> but was: <20>
```

The two other point 2 tests (`given a rate and no room` in `LoadRunArrivalTest`, `given no room in the warm up` in `LoadRunHeldTest`) were written together with their code, so they have no red run from before it. Their breaks below turn them red.

## Breaks

Each was undone before the next step.

| Break | Failed assertion |
|---|---|
| `<=` to `<` in `sessionsWithin` | `a budget that holds a run exactly`, projection equality |
| heap MiB rounded down | all three new tests, among them `runKb <= budget` in `given many sessions` |
| search starts at 1 | `a budget short of one session`, projection equality |
| warm up passes `{ true }` again | `no later session was served` expected 5 was 25, `no room from the start` served count, and the two other point 2 tests |
| warm up never returns a stop | `no later session was served` expected 5 was 10, and the two other point 2 tests |
| `timedScreens` ignores the warm up stop | `a rate and no room`, the line names SC-005 |
| timed phases run after a warm up stop | `no room in the warm up`, list of hold and write lines not empty |
| counter text fixed at 0 | `LoadClientTest`, a state change gives a second screen, and nine tests of writes and SC-011 |

Point 5 is a change of shape with no new test. The existing tests pass.

The fixture now has `hasRoomInWarmUp`. `mayOpenAfter` answers from the base reading on. Several tests model a full machine by the number of held sessions, which the warm up reaches too. Their bodies and assertions did not change.

## Point 4: compositions

I added `println` probes to the screen, to rows and to `CounterText`, ran `loadHarnessTest --tests '*LoadRunHeldTest'` (exit 0), and removed them. 120 sessions composed the screen 120 times, row 0 120 times and rows 1 to 49 5,880 times, which is once each. `CounterText` composed 120 times with 0 and again after the writes (60 with 1, 40 with 2, 40 with 3).

## Commands

| Command | Exit |
|---|---|
| `./gradlew :producer:loadHarnessTest --rerun`, on the last code | 0 |
| `./gradlew detekt` | 0 |
| `./gradlew :producer:loadTest -PloadArgs="sessions=60 stage=20"` | 0, held 60 of 60, 0 frames in the hold, 3 writes reached 60 of 60 |
| `./gradlew :producer:check --configuration-cache` on each of the 10 folded code commits, in a throwaway worktree | 0 for all |
| `./gradlew build -x functionalTest --continue --configuration-cache`, on `9e98119` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache", which the rules allow for root |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The first Gradle run failed many times with HTTP 429 from Maven Central, sometimes shown as "plugin not found". I waited two minutes and ran the same command again each time. It took several hours.

## Skipped

- Anything that needs a device.
- A run with 10,000 sessions and new figures, as the brief says.

## Noticed and not changed

- `given measured stages, when projected, then the suggested run fits beside the reserve` still allows 1 MiB over the budget.
- `HostGuard.mayOpenAfter` reads the machine only every 25th count, so a real warm up of 20 sessions asks it once, before the first one.
- After a warm up stop the report still says "the ramp stopped for", although the ramp never started.

## Open questions

- Is the verdict a good piece to move into the memory commit? I took it because it stands alone with its test.
- The texts of point 3 still name revision `28e8be35`. GitHub has it, but it is not an ancestor of the base. I kept the name, as the texts already used it.
