# Report: 498 memory verdict

## Result

Done. `SC-018 memory:` prints `PASS`, `FAIL`, `NOT PROVEN` or `not measured` only for a run that qualifies. Nothing was run on a device.

Work branch `crew/498-memory-verdict`, last code commit `f879067`, four commits on `925cd12`:

- `18c0dd2` test(samples): record the native and process memory peaks in the benchmark app. Adds `longestGapMs` and names the two values in `FrameLogTest.kt`.
- `cb42be1` test(samples): time the first screen from the start of the connection. Only a merge of the expected result line.
- `20ae737` test(samples): keep the screen on during a benchmark run. Clears `FLAG_KEEP_SCREEN_ON` when the run ends.
- `f879067` test(samples): pass a network delay on and print the new figures in the matrix. The verdict rules, the column and the script header.

`git diff --shortstat 925cd124..HEAD`: 22 files, 956 insertions, 127 deletions (1083, below 1150).

`TickLatencies` keeps the last change and the longest gap in a `MutableStateFlow`, because `reset` and `figures` run off the main thread while `onDrawn` runs on it. Its doc now says that ticks are drawn on one thread in both modes.

## Commands

| Command | Exit |
|---|---|
| `./gradlew -p samples/app testCurrentBenchUnitTest --configuration-cache`, tests written, gap still a stub | 1 (8 of 45 failed, as meant) |
| `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench --configuration-cache` on `18c0dd2` | 0 |
| the same on `cb42be1` | 0 |
| the same on `20ae737` | 0 |
| the same on `f879067` | 0 |
| `bash -n samples/scripts/run-update-matrix.sh` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

Each Gradle run had `LANG` and `LC_ALL` set to `C.UTF-8`. Gradle reported one refused connection to `repo.gradle.org` in the first green run; the build passed.

## Red output of the new tests

The stub returned 0.0 for the gap and did not write the field.

```
given memory numbers, when written as a line, then they follow the unchanged old figures :: org.junit.ComparisonFailure: expected:<...rssHighWaterKiB=6145[ longestGapMs=1500.0]> but was:<...rssHighWaterKiB=6145[]>
given a long wait between two ticks, when reading the longest gap, then it is that wait :: java.lang.AssertionError: expected:<[12000.0, 12000.0]> but was:<[0.0, 0.0]>
given no tick in the phase, when reading the longest gap, then it is the whole phase :: java.lang.AssertionError: expected:<[30000.0, 30000.0]> but was:<[0.0, 0.0]>
given ticks at even times, when reading the longest gap, then it is the time between two of them :: java.lang.AssertionError: expected:<[1000.0, 1000.0]> but was:<[0.0, 0.0]>
given a phase long after the last tick, when reading the longest gap, then it counts from the start :: java.lang.AssertionError: expected:<[8000.0, 8000.0]> but was:<[0.0, 0.0]>
given fixed counts and a tick drawn again, when reading the longest gap, then they are no change :: java.lang.AssertionError: expected:<[8000.0, 8000.0]> but was:<[0.0, 0.0]>
given ticks that stop, when reading the longest gap, then it lasts to the end of the phase :: java.lang.AssertionError: expected:<[18000.0, 18000.0]> but was:<[0.0, 0.0]>
given a late first tick, when reading the longest gap, then it counts from the start of the phase :: java.lang.AssertionError: expected:<[9000.0, 9000.0]> but was:<[0.0, 0.0]>
```

## Breaks

Each was applied alone to `TickLatencies.kt`, the unit tests were run, and the file was restored.

```
## end of phase not counted exit 1
given no tick in the phase, when reading the longest gap, then it is the whole phase :: java.lang.AssertionError: expected:<[30000.0, 30000.0]> but was:<[0.0, 0.0]>
given fixed counts and a tick drawn again, when reading the longest gap, then they are no change :: java.lang.AssertionError: expected:<[8000.0, 8000.0]> but was:<[1000.0, 1000.0]>
given ticks that stop, when reading the longest gap, then it lasts to the end of the phase :: java.lang.AssertionError: expected:<[18000.0, 18000.0]> but was:<[1000.0, 1000.0]>
## reset keeps the old last change exit 1
given a phase long after the last tick, when reading the longest gap, then it counts from the start :: java.lang.AssertionError: expected:<[8000.0, 8000.0]> but was:<[67000.0, 67000.0]>
## start to first tick not counted exit 1
given a phase long after the last tick, when reading the longest gap, then it counts from the start :: java.lang.AssertionError: expected:<[8000.0, 8000.0]> but was:<[1000.0, 1000.0]>
given a late first tick, when reading the longest gap, then it counts from the start of the phase :: java.lang.AssertionError: expected:<[9000.0, 9000.0]> but was:<[1000.0, 1000.0]>
## last gap instead of longest exit 1
given a long wait between two ticks, when reading the longest gap, then it is that wait :: java.lang.AssertionError: expected:<[12000.0, 12000.0]> but was:<[1000.0, 1000.0]>
given a phase long after the last tick, when reading the longest gap, then it counts from the start :: java.lang.AssertionError: expected:<[8000.0, 8000.0]> but was:<[1000.0, 1000.0]>
given a late first tick, when reading the longest gap, then it counts from the start of the phase :: java.lang.AssertionError: expected:<[9000.0, 9000.0]> but was:<[1000.0, 1000.0]>
## fixed counts count as a change exit 1
given fixed counts and a tick drawn again, when reading the longest gap, then they are no change :: java.lang.AssertionError: expected:<[8000.0, 8000.0]> but was:<[4000.0, 4000.0]>
## same tick counts as a change exit 1
given a memory only run, when many ticks are drawn, then none is kept and each is counted once :: java.lang.AssertionError: expected:<36000> but was:<72000>
given a phase long after the last tick, when reading the longest gap, then it counts from the start :: java.lang.AssertionError: expected:<[8000.0, 8000.0]> but was:<[5000.0, 5000.0]>
given fixed counts and a tick drawn again, when reading the longest gap, then they are no change :: java.lang.AssertionError: expected:<[8000.0, 8000.0]> but was:<[5000.0, 5000.0]>
given counted ticks, when reset, then only later ticks are counted :: java.lang.AssertionError: expected:<1> but was:<2>
## gap only when not keepsEach exit 1
given a long wait between two ticks, when reading the longest gap, then it is that wait :: java.lang.AssertionError: expected:<[12000.0, 12000.0]> but was:<[15000.0, 12000.0]>
given ticks at even times, when reading the longest gap, then it is the time between two of them :: java.lang.AssertionError: expected:<[1000.0, 1000.0]> but was:<[4000.0, 1000.0]>
given a phase long after the last tick, when reading the longest gap, then it counts from the start :: java.lang.AssertionError: expected:<[8000.0, 8000.0]> but was:<[9000.0, 8000.0]>
given fixed counts and a tick drawn again, when reading the longest gap, then they are no change :: java.lang.AssertionError: expected:<[8000.0, 8000.0]> but was:<[9000.0, 8000.0]>
given ticks that stop, when reading the longest gap, then it lasts to the end of the phase :: java.lang.AssertionError: expected:<[18000.0, 18000.0]> but was:<[20000.0, 18000.0]>
given a late first tick, when reading the longest gap, then it counts from the start of the phase :: java.lang.AssertionError: expected:<[9000.0, 9000.0]> but was:<[10000.0, 9000.0]>
```

The two lists in an assertion are for `keepsEach` true and false.

## Made-up result sets

The functions were sourced from a copy of the script without the `main` call and without the `adb` cleanup trap. The files were not committed. The header of each block shows the changed settings, the dead runs and the gaps.

```
### qualifying, PASS [ dead_runs=0 gaps=1200.0/1100.0]
SC-018 memory: PASS, 10000 KiB more, at most 16384 allowed
### qualifying, FAIL [ dead_runs=0 gaps=1200.0/1100.0]
SC-018 memory: FAIL, 30000 KiB more, at most 16384 allowed
### qualifying, NOT PROVEN [ dead_runs=0 gaps=1200.0/1100.0]
SC-018 memory: NOT PROVEN, 10000 KiB more, at most 16384 allowed
The peak came before the phase in 3 run(s)
### qualifying, not measured [ dead_runs=0 gaps=1200.0/1100.0]
SC-018 memory: not measured
### gap exactly at the limit [ dead_runs=0 gaps=10000.0/10000.0]
SC-018 memory: PASS, 10000 KiB more, at most 16384 allowed
### short still phase [STILL_SECONDS=599 dead_runs=0 gaps=1200.0/1100.0]
SC-018 memory: not a qualifying run (the still phase was shorter than 600 s), 10000 KiB more
### not memory only [MEMORY_ONLY=0 dead_runs=0 gaps=1200.0/1100.0]
SC-018 memory: not a qualifying run (MEMORY_ONLY was not 1), 10000 KiB more
### network delay [NETWORK_DELAY_MS=1 dead_runs=0 gaps=1200.0/1100.0]
SC-018 memory: not a qualifying run (there was a network delay), 10000 KiB more
### two runs [RUNS=2 dead_runs=0 gaps=1200.0/1100.0]
SC-018 memory: not a qualifying run (there were fewer than 3 runs of each case), 10000 KiB more
### more than enough [RUNS=4 STILL_SECONDS=601 dead_runs=0 gaps=1200.0/1100.0]
SC-018 memory: PASS, 10000 KiB more, at most 16384 allowed
### a run died [ dead_runs=1 gaps=1200.0/1100.0]
SC-018 memory: not a qualifying run (1 run(s) died), 10000 KiB more
### screen stopped in one run [ dead_runs=0 gaps=one-stopped/1100.0]
SC-018 memory: not a qualifying run (the screen stopped changing in 1 run(s)), 10000 KiB more
### screen stopped in every run [ dead_runs=0 gaps=50000.0/60000.0]
SC-018 memory: not a qualifying run (the screen stopped changing in 6 run(s)), 30000 KiB more
### no gap figure [ dead_runs=0 gaps=absent/1100.0]
SC-018 memory: not a qualifying run (the screen stopped changing in 3 run(s)), 10000 KiB more
### two reasons [STILL_SECONDS=60 MEMORY_ONLY=0 dead_runs=0 gaps=1200.0/1100.0]
SC-018 memory: not a qualifying run (the still phase was shorter than 600 s; MEMORY_ONLY was not 1), 10000 KiB more
### not qualifying and not measured [ dead_runs=2 gaps=1200.0/1100.0]
SC-018 memory: not a qualifying run (2 run(s) died), n/a KiB more
```

The new column, first and last field of the still table for the set "screen stopped in one run". The figure is the median, so one stopped run does not show there:

```
case longestGapMs
rows-16 1000.0
rows-1000 1100.0
```

## Skipped

- `shellcheck`: the machine does not have it.
- A run on a phone, and a whole run of the script: no device. The verdict was checked with made-up files only.
- Clearing the screen flag has no test. It is in the Activity, which needs a device. It was only built.
- The full root check: the brief says only the samples change.
- The report branch was not pushed early. It was pushed once, with the finished report.
- Drafts of the work branch are on `crew/498-memory-verdict-draft-1`, `-2` and `-3`. They can be deleted.

## Noticed and not changed

- `specs/001-consumer-catalog-bridge/quickstart.md` does not mention SC-018, so it was not edited.
- When `CASES` lacks one of the two cases, no verdict line is printed, as before.
- When each tick time is kept, a tick from the phase before that is drawn again still counts in `shown`, as before. It does not count as a change for the gap.

## Open questions

- A run that does not qualify and has no memory figure, for example when all runs of a case died: the line ends with `n/a KiB more`.
- A still result with no `longestGapMs`, for example from an old app build, counts as a stopped screen, so that it cannot pass.
- A network delay is named as `there was a network delay` for any value other than `0`.
