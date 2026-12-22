# Run report: 386-load-times

Verdict: both slices are built, tested and pushed. The full check fails on each branch only on the one test that the rules allow (running as root).

## What was done

`test/386/arrivals` adds the arrival rate, the first screen percentiles and the SC-005 line, the phase meter and the burst of new screens. `test/386/state-write`, from its last commit, adds the hold and the three state writes.

Commits of `test/386/arrivals` since `b44f0996`. Its last commit is documentation, and the one before it is its last code commit.

```text
687850e test(producer): read any percentile of the waits by the nearest rank
104ac4a test(producer): open load test sessions at a rate or all at once
b76e1e7 test(producer): measure what a phase of the load test takes
8f5a9f0 test(producer): time the first screens of the load test at an arrival rate
6c514a1 docs(spec): describe how the load test times first screens
```

Commits of `test/386/state-write` since `test/386/arrivals`. The last code commit is the one that times the state write.

```text
36598a2 test(producer): hold the load test sessions and fail on any frame sent meanwhile
b047d96 test(producer): time one state write that every session of the load test reads
7d30a03 docs(spec): describe the hold and the state write of the load test
```

Size: the first branch changes 888 lines in and 38 out, the second 444 in and 50 out. Neither needed a third branch. `producer/src/main` has no change. The only import from `producer.internal` is `SCENE_THREAD_NAME`.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :producer:loadHarnessTest --configuration-cache` on the untouched base | 0 |
| `./gradlew :producer:check --configuration-cache`, before each code commit | 0 |
| `./gradlew :producer:loadTest -PloadArgs="sessions=300 stage=100 rate=10" --configuration-cache` | 0 |
| The same with `screen=empty` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache`, on `test/386/arrivals` | 1, one test |
| The same on `test/386/state-write` | 1, one test |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The one failing test in both full checks is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache".

## Red before the code

Each new test was run against a stub or the old code first, except one. "given no rate" guards behaviour that did not change, so it passed at once. Only its break shows it can fail.

Percentile, with a stub that returned the maximum:

```text
LatenciesTest > given times of 1 to 100 ms, when the 99th percentile is read, then it is 99 ms() FAILED
    org.opentest4j.AssertionFailedError at LatenciesTest.kt:20
```

Arrivals, with stubs that opened nothing:

```text
ArrivalsTest > given sessions that arrive at once, when served after a pause, then each waits that pause() FAILED
    org.opentest4j.AssertionFailedError at ArrivalsTest.kt:107
ArrivalsTest > given sessions that arrive faster than they are served, when counted, then the most waiting is given() FAILED
    org.opentest4j.AssertionFailedError at ArrivalsTest.kt:74
ArrivalsTest > given a rate, when a stage starts, then its first session is due at once, not after the last stage() FAILED
    org.opentest4j.AssertionFailedError at ArrivalsTest.kt:39
ArrivalsTest > given a producer slower than arrivals, when sessions arrive, then each wait counts from its due time() FAILED
    org.opentest4j.AssertionFailedError at ArrivalsTest.kt:21
ArrivalsTest > given a refusal after two sessions, when more are to arrive, then only two are opened() FAILED
    org.opentest4j.AssertionFailedError at ArrivalsTest.kt:88
ArrivalsTest > given one session that never answers, when sessions arrive, then the stage ends and says one is missing() FAILED
    org.opentest4j.AssertionFailedError at ArrivalsTest.kt:58
```

Phase meter and client time, with stubs:

```text
LoadClientTest > given a screen a client answers, when the fake apps' time is read, then the answer is in it() FAILED
    org.opentest4j.AssertionFailedError at LoadClientTest.kt:150
PhaseMeterTest > given work on another thread, when a phase is metered, then the scene thread's time does not include it() FAILED
    org.opentest4j.AssertionFailedError at PhaseMeterTest.kt:29
PhaseMeterTest > given a scene thread time that cannot be read, when a phase is told, then it says unknown() FAILED
    org.opentest4j.AssertionFailedError at PhaseMeterTest.kt:79
PhaseMeterTest > given clients that took over a tenth of the process, when a phase is told, then it says they disturbed() FAILED
    org.opentest4j.AssertionFailedError at PhaseMeterTest.kt:67
PhaseMeterTest > given work on the scene thread, when a phase is metered, then the scene thread's time includes it() FAILED
    org.opentest4j.AssertionFailedError at PhaseMeterTest.kt:44
```

Rate in the run and the SC-005 line, with stubs:

```text
FirstScreenVerdictTest > given a 99th percentile under one second, when judged, then SC-005 is only not ruled out() FAILED
    org.opentest4j.AssertionFailedError at FirstScreenVerdictTest.kt:30
FirstScreenVerdictTest > given a 99th percentile of one second, when judged, then SC-005 cannot hold at this rate() FAILED
    org.opentest4j.AssertionFailedError at FirstScreenVerdictTest.kt:18
LoadRunArrivalTest > given a rate, when the ramp ends, then the held sessions leave and as many arrive at once() FAILED
    org.opentest4j.AssertionFailedError at LoadRunArrivalTest.kt:73
LoadRunArrivalTest > given a machine that is not idle, when a time is printed, then the line says it is not valid() FAILED
    org.opentest4j.AssertionFailedError at LoadRunArrivalTest.kt:89
LoadRunArrivalTest > given a load average that cannot be read, when a time is printed, then the line says not valid() FAILED
    org.opentest4j.AssertionFailedError at LoadRunArrivalTest.kt:89
LoadRunArrivalTest > given a rate, when a stage ends, then its first screens are told and judged against SC-005() FAILED
    java.util.NoSuchElementException at LoadRunArrivalTest.kt:58
```

Hold and state write, with stubs:

```text
LoadRunHeldTest > given a frame during the hold, when the hold ends, then the run fails() FAILED
    org.opentest4j.AssertionFailedError at LoadRunHeldTest.kt:32
LoadRunHeldTest > given the rows screen, when the run ends, then three writes reached every session held() FAILED
    org.opentest4j.AssertionFailedError at LoadRunHeldTest.kt:50
LoadRunHeldTest > given idle sessions, when they are held, then no frame is counted() FAILED
    org.opentest4j.AssertionFailedError at LoadRunHeldTest.kt:19
LoadSettingsTest > given a hold in seconds, when settings are read, then the hold lasts that long() FAILED
    java.lang.IllegalArgumentException at LoadSettingsTest.kt:28
StateWritePhaseTest > given the empty screen, when the state write is due, then it is skipped and says why() FAILED
    org.opentest4j.AssertionFailedError at JUnitSupport.kt:32
StateWritePhaseTest > given a session that stops acknowledging, when written twice, then the second round says one is missing() FAILED
    org.opentest4j.AssertionFailedError at JUnitSupport.kt:32
StateWritePhaseTest > given ten sessions that read one state, when written once, then the round ends when all have the value() FAILED
    org.opentest4j.AssertionFailedError at JUnitSupport.kt:32
```

Frame counted before it is answered:

```text
ClientWorkTest > given a frame still being answered, when the frames are read, then it is already counted() FAILED
    org.opentest4j.AssertionFailedError at ClientWorkTest.kt:16
```

## Breaks

Each break was applied, the tests were run, and the break was undone. The text after each name says which assertion failed.

Count from the launch of `serve`: the list of waits differs.

```text
ArrivalsTest > given a producer slower than arrivals, when sessions arrive, then each wait counts from its due time() FAILED
    org.opentest4j.AssertionFailedError at ArrivalsTest.kt:21
```

Count from the start of the run: the waits of the second stage differ.

```text
ArrivalsTest > given a rate, when a stage starts, then its first session is due at once, not after the last stage() FAILED
    org.opentest4j.AssertionFailedError at ArrivalsTest.kt:39
```

Arrivals wait with no limit: the test never ends and `runTest` gives up.

```text
ArrivalsTest > given one session that never answers, when sessions arrive, then the stage ends and says one is missing() FAILED
    kotlinx.coroutines.test.UncompletedCoroutinesError at TestBuilders.kt:353
```

Most waiting stays at 1: the count of 3 is not met.

```text
ArrivalsTest > given sessions that arrive faster than they are served, when counted, then the most waiting is given() FAILED
    org.opentest4j.AssertionFailedError at ArrivalsTest.kt:74
```

Ignore `mayOpenAfter`: more than 2 sessions open.

```text
ArrivalsTest > given a refusal after two sessions, when more are to arrive, then only two are opened() FAILED
    org.opentest4j.AssertionFailedError at ArrivalsTest.kt:88
```

Spread the "at once" arrivals one second apart: the elapsed 30 ms is not met. The first form of this test did not catch it, so the elapsed time was added.

```text
ArrivalsTest > given sessions that arrive at once, when served after a pause, then each waits that pause() FAILED
    org.opentest4j.AssertionFailedError at ArrivalsTest.kt:107
```

Read the process time as the scene thread time: the scene thread time is not under half of the work.

```text
PhaseMeterTest > given work on another thread, when a phase is metered, then the scene thread's time does not include it() FAILED
    org.opentest4j.AssertionFailedError at PhaseMeterTest.kt:29
```

Count no scene thread time: it is under the work done on it.

```text
PhaseMeterTest > given work on the scene thread, when a phase is metered, then its time includes that() FAILED
    org.opentest4j.AssertionFailedError at PhaseMeterTest.kt:44
```

Raise the 10% share to 100%: the line does not say the clients disturbed the times.

```text
PhaseMeterTest > given clients that took over a tenth of the process, when a phase is told, then it says they disturbed() FAILED
    org.opentest4j.AssertionFailedError at PhaseMeterTest.kt:67
```

Print 0 ms for a time that cannot be read: "scene thread unknown" is missing.

```text
PhaseMeterTest > given a scene thread time that cannot be read, when a phase is told, then it says unknown() FAILED
    org.opentest4j.AssertionFailedError at PhaseMeterTest.kt:79
```

Add no client time: the time spent is zero.

```text
LoadClientTest > given a screen a client answers, when the fake apps' time is read, then the answer is in it() FAILED
    org.opentest4j.AssertionFailedError at LoadClientTest.kt:150
```

Compare with "greater than": one second is judged "not ruled out".

```text
FirstScreenVerdictTest > given a 99th percentile of one second, when judged, then SC-005 cannot hold at this rate() FAILED
    org.opentest4j.AssertionFailedError at FirstScreenVerdictTest.kt:18
```

Say "SC-005 met" under one second: the verdict differs.

```text
FirstScreenVerdictTest > given a 99th percentile under one second, when judged, then SC-005 is only not ruled out() FAILED
    org.opentest4j.AssertionFailedError at FirstScreenVerdictTest.kt:30
```

Print the bare time: lines with a time lack "times not valid".

```text
LoadRunArrivalTest > given a machine that is not idle, when a time is printed, then the line says it is not valid() FAILED
    org.opentest4j.AssertionFailedError at LoadRunArrivalTest.kt:90
LoadRunArrivalTest > given a load average that cannot be read, when a time is printed, then the line says not valid() FAILED
    org.opentest4j.AssertionFailedError at LoadRunArrivalTest.kt:90
```

Treat an unreadable load average as idle: lines lack "times not valid".

```text
LoadRunArrivalTest > given a load average that cannot be read, when a time is printed, then the line says not valid() FAILED
    org.opentest4j.AssertionFailedError at LoadRunArrivalTest.kt:90
```

Open at a rate always: stage lines carry times.

```text
LoadRunArrivalTest > given no rate, when the program runs, then its stages print their memory and no time() FAILED
    org.opentest4j.AssertionFailedError at LoadRunArrivalTest.kt:45
```

Keep SC-005 in the "not checked" line: that line names it.

```text
LoadRunArrivalTest > given a rate, when a stage ends, then its first screens are told and judged against SC-005() FAILED
    org.opentest4j.AssertionFailedError at LoadRunArrivalTest.kt:58
```

Skip the burst: the "new screens" line is missing.

```text
LoadRunArrivalTest > given a rate, when the ramp ends, then the held sessions leave and as many arrive at once() FAILED
    org.opentest4j.AssertionFailedError at LoadRunArrivalTest.kt:73
```

End a write at the first answer: fewer than 10 waits.

```text
StateWritePhaseTest > given a session that stops acknowledging, when written twice, then the second round says one is missing() FAILED
    org.opentest4j.AssertionFailedError at JUnitSupport.kt:32
StateWritePhaseTest > given ten sessions that read one state, when written once, then the round ends when all have the value() FAILED
    org.opentest4j.AssertionFailedError at JUnitSupport.kt:32
```

A write waits with no limit: the test never ends and `runTest` gives up.

```text
StateWritePhaseTest > given a session that stops acknowledging, when written twice, then the second round says one is missing() FAILED
    kotlinx.coroutines.test.UncompletedCoroutinesError at TestBuilders.kt:353
```

Do not name the missing sessions: "session 3" is not in the problem.

```text
StateWritePhaseTest > given a session that stops acknowledging, when written twice, then the second round says one is missing() FAILED
    org.opentest4j.AssertionFailedError at JUnitSupport.kt:56
```

Do not skip the empty screen: the skip line is missing.

```text
StateWritePhaseTest > given the empty screen, when the state write is due, then it is skipped and says why() FAILED
    org.opentest4j.AssertionFailedError at JUnitSupport.kt:32
```

Write once: one line says every session got the value, not three.

```text
LoadRunHeldTest > given the rows screen, when the run ends, then three writes reached every session held() FAILED
    org.opentest4j.AssertionFailedError at LoadRunHeldTest.kt:50
```

Write the counter during the hold: "hold: 0 frames sent" is missing and the writes do not run.

```text
LoadRunHeldTest > given the rows screen, when the run ends, then three writes reached every session held() FAILED
    org.opentest4j.AssertionFailedError at LoadRunHeldTest.kt:50
LoadRunHeldTest > given idle sessions, when they are held, then no frame is counted() FAILED
    org.opentest4j.AssertionFailedError at LoadRunHeldTest.kt:19
```

Only print the frame count: the status is 0, not 1.

```text
LoadRunHeldTest > given a frame during the hold, when the hold ends, then the run fails() FAILED
    org.opentest4j.AssertionFailedError at LoadRunHeldTest.kt:32
```

Ignore the value of `hold`: the hold stays at the default.

```text
LoadSettingsTest > given a hold in seconds, when settings are read, then the hold lasts that long() FAILED
    org.opentest4j.AssertionFailedError at LoadSettingsTest.kt:31
```

## The two runs on this machine

They only show that the program works. They are no result. The machine has 4 cores and is a cloud container.

`sessions=300 stage=100 rate=10`:

```text
LOAD java 25.0.5.1, processors 4, governor unknown, load average 2.44970703125
LOAD jvm flags: [-XX:+UseG1GC, -XX:+AlwaysPreTouch, -XX:NativeMemoryTracking=summary, -XX:+ExitOnOutOfMemoryError, --enable-native-access=ALL-UNNAMED, -Xms2g, -Xmx2g, -XX:+UnlockDiagnosticVMOptions, -XX:DisableIntrinsic=_base64_encodeBlock,_base64_decodeBlock]
LOAD allocator: MALLOC_ARENA_MAX=unset, MALLOC_TRIM_THRESHOLD_=unset, MALLOC_MMAP_THRESHOLD_=unset, LD_PRELOAD=unset
LOAD available 7748836 KB, swap in use by this process 0 KB
LOAD machine not idle, times not valid
LOAD base: heap used 17917 KB, heap committed 2097152 KB, resident 2330452 KB, JVM native outside the heap 168280 KB, available 7685336 KB
LOAD stage 1: first screen at 10 a second, p50 14 ms, p95 21 ms, p99 25 ms, maximum 29 ms, most waiting at once 1; SC-005 not ruled out (the server's share only); machine not idle, times not valid
LOAD stage 1: arrivals took wall 9916 ms, scene thread 1219 ms, process 5670 ms, garbage collection 0 ms, fake apps 1% of the process, load average 1.90673828125; machine not idle, times not valid
LOAD stage 1: 100 sessions; resident before collection 2374992 KB, read in 2707 ms
LOAD stage 1: heap used 100336 KB, heap committed 2097152 KB, resident 2376368 KB, JVM native outside the heap 171326 KB, swap 0 KB, available 7643944 KB
LOAD stage 1: per session live heap 824 KB, native 459 KB (of which the JVM tracks 30 KB), together 1283 KB (from the base, one-off costs included)
LOAD stage 1: in use after a collection 379552 KB, held by the process 2376368 KB
LOAD stage 1: in use after a collection 1283 KB per session with the one-off costs, budget 2867 KB (reported, not checked)
LOAD stage 1: projected, not measured: 2174 sessions fit with 6500 MB kept free; heap for 2174 sessions: 2079 MB
LOAD stage 2: first screen at 10 a second, p50 12 ms, p95 17 ms, p99 18 ms, maximum 24 ms, most waiting at once 1; SC-005 not ruled out (the server's share only); machine not idle, times not valid
LOAD stage 2: arrivals took wall 9915 ms, scene thread 1159 ms, process 2520 ms, garbage collection 0 ms, fake apps 2% of the process, load average 1.61328125; machine not idle, times not valid
LOAD stage 2: 200 sessions; resident before collection 2405164 KB, read in 3085 ms
LOAD stage 2: heap used 181987 KB, heap committed 2097152 KB, resident 2405624 KB, JVM native outside the heap 167483 KB, swap 0 KB, available 7613508 KB
LOAD stage 2: per session live heap 816 KB, native 292 KB (of which the JVM tracks -38 KB), together 1108 KB (from stage 1)
LOAD stage 2: in use after a collection 490459 KB, held by the process 2405624 KB
LOAD stage 2: in use after a collection 1196 KB per session with the one-off costs, budget 2867 KB (reported, not checked)
LOAD stage 2: projected, not measured: 2466 sessions fit with 6500 MB kept free; heap for 2466 sessions: 2334 MB
LOAD stage 3: first screen at 10 a second, p50 12 ms, p95 17 ms, p99 18 ms, maximum 24 ms, most waiting at once 1; SC-005 not ruled out (the server's share only); machine not idle, times not valid
LOAD stage 3: arrivals took wall 9918 ms, scene thread 1230 ms, process 2140 ms, garbage collection 0 ms, fake apps 2% of the process, load average 1.25537109375; machine not idle, times not valid
LOAD stage 3: 300 sessions; resident before collection 2432588 KB, read in 3356 ms
LOAD stage 3: heap used 263473 KB, heap committed 2097152 KB, resident 2432732 KB, JVM native outside the heap 168799 KB, swap 0 KB, available 7583288 KB
LOAD stage 3: per session live heap 815 KB, native 281 KB (of which the JVM tracks -12 KB), together 1096 KB (from stage 1)
LOAD stage 3: in use after a collection 599053 KB, held by the process 2432732 KB
LOAD stage 3: in use after a collection 1159 KB per session with the one-off costs, budget 2867 KB (reported, not checked)
LOAD stage 3: projected, not measured: 2490 sessions fit with 6500 MB kept free; heap for 2490 sessions: 2354 MB
LOAD hold: 300 sessions for 1m with nothing to do
LOAD hold: 0 frames sent; wall 60000 ms, scene thread 0 ms, process 100 ms, garbage collection 0 ms, fake apps 0% of the process, load average 0.54052734375; machine not idle, times not valid
LOAD new screens: 300 of 300 sessions arrived at once, 138.5 first screens a second, scene thread 6723 us for each new screen; machine not idle, times not valid
LOAD new screens: the arrivals took wall 2167 ms, scene thread 2016 ms, process 3650 ms, garbage collection 112 ms, fake apps 3% of the process, load average 0.54052734375; machine not idle, times not valid
LOAD write 1: 300 of 300 sessions got the new value; first 24 ms, median 166 ms, p95 290 ms, last 301 ms; 995.8 sessions a second; machine not idle, times not valid
LOAD write 1: scene thread 899 us for each session; wall 304 ms, scene thread 269 ms, process 1040 ms, garbage collection 0 ms, fake apps 10% of the process, the clients disturbed the times, load average 0.54052734375; machine not idle, times not valid
LOAD write 2: 300 of 300 sessions got the new value; first 3 ms, median 164 ms, p95 240 ms, last 247 ms; 1213.3 sessions a second; machine not idle, times not valid
LOAD write 2: scene thread 716 us for each session; wall 248 ms, scene thread 214 ms, process 810 ms, garbage collection 29 ms, fake apps 13% of the process, the clients disturbed the times, load average 0.54052734375; machine not idle, times not valid
LOAD write 3: 300 of 300 sessions got the new value; first 1 ms, median 86 ms, p95 156 ms, last 165 ms; 1817.5 sessions a second; machine not idle, times not valid
LOAD write 3: scene thread 547 us for each session; wall 166 ms, scene thread 164 ms, process 570 ms, garbage collection 0 ms, fake apps 19% of the process, the clients disturbed the times, load average 0.54052734375; machine not idle, times not valid
LOAD held 300 of 300 sessions with the rows screen; the ramp did not stop early
LOAD java 25.0.5.1, processors 4, governor unknown, load average 0.54052734375
LOAD jvm flags: [-XX:+UseG1GC, -XX:+AlwaysPreTouch, -XX:NativeMemoryTracking=summary, -XX:+ExitOnOutOfMemoryError, --enable-native-access=ALL-UNNAMED, -Xms2g, -Xmx2g, -XX:+UnlockDiagnosticVMOptions, -XX:DisableIntrinsic=_base64_encodeBlock,_base64_decodeBlock]
LOAD allocator: MALLOC_ARENA_MAX=unset, MALLOC_TRIM_THRESHOLD_=unset, MALLOC_MMAP_THRESHOLD_=unset, LD_PRELOAD=unset
LOAD available 7494844 KB, swap in use by this process 0 KB
LOAD SC-011 not checked: the run asked for fewer than 10000 sessions
LOAD not checked by this run: the ten catalog versions (T103), and the memory budget
```

`sessions=300 stage=100 rate=10 screen=empty`:

```text
LOAD java 25.0.5.1, processors 4, governor unknown, load average 0.73779296875
LOAD jvm flags: [-XX:+UseG1GC, -XX:+AlwaysPreTouch, -XX:NativeMemoryTracking=summary, -XX:+ExitOnOutOfMemoryError, --enable-native-access=ALL-UNNAMED, -Xms2g, -Xmx2g, -XX:+UnlockDiagnosticVMOptions, -XX:DisableIntrinsic=_base64_encodeBlock,_base64_decodeBlock]
LOAD allocator: MALLOC_ARENA_MAX=unset, MALLOC_TRIM_THRESHOLD_=unset, MALLOC_MMAP_THRESHOLD_=unset, LD_PRELOAD=unset
LOAD available 7744492 KB, swap in use by this process 0 KB
LOAD base: heap used 17405 KB, heap committed 2097152 KB, resident 2292156 KB, JVM native outside the heap 164240 KB, available 7709612 KB
LOAD stage 1: first screen at 10 a second, p50 12 ms, p95 17 ms, p99 20 ms, maximum 22 ms, most waiting at once 1; SC-005 not ruled out (the server's share only)
LOAD stage 1: arrivals took wall 9913 ms, scene thread 1026 ms, process 2990 ms, garbage collection 0 ms, fake apps 1% of the process, load average 0.57373046875
LOAD stage 1: 100 sessions; resident before collection 2333424 KB, read in 2244 ms
LOAD stage 1: heap used 23594 KB, heap committed 2097152 KB, resident 2333884 KB, JVM native outside the heap 158474 KB, swap 0 KB, available 7679376 KB
LOAD stage 1: per session live heap 61 KB, native 417 KB (of which the JVM tracks -57 KB), together 478 KB (from the base, one-off costs included)
LOAD stage 1: in use after a collection 260326 KB, held by the process 2333884 KB
LOAD stage 1: in use after a collection 479 KB per session with the one-off costs, budget 2867 KB (reported, not checked)
LOAD stage 1: projected, not measured: 6414 sessions fit with 6500 MB kept free; heap for 6414 sessions: 470 MB
LOAD stage 2: first screen at 10 a second, p50 11 ms, p95 15 ms, p99 20 ms, maximum 22 ms, most waiting at once 1; SC-005 not ruled out (the server's share only)
LOAD stage 2: arrivals took wall 9912 ms, scene thread 985 ms, process 2150 ms, garbage collection 0 ms, fake apps 1% of the process, load average 0.48486328125
LOAD stage 2: 200 sessions; resident before collection 2366476 KB, read in 2286 ms
LOAD stage 2: heap used 29275 KB, heap committed 2097152 KB, resident 2366620 KB, JVM native outside the heap 161931 KB, swap 0 KB, available 7641528 KB
LOAD stage 2: per session live heap 56 KB, native 327 KB (of which the JVM tracks 34 KB), together 383 KB (from stage 1)
LOAD stage 2: in use after a collection 298743 KB, held by the process 2366620 KB
LOAD stage 2: in use after a collection 431 KB per session with the one-off costs, budget 2867 KB (reported, not checked)
LOAD stage 2: projected, not measured: 7960 sessions fit with 6500 MB kept free; heap for 7960 sessions: 533 MB
LOAD stage 3: first screen at 10 a second, p50 11 ms, p95 14 ms, p99 17 ms, maximum 30 ms, most waiting at once 1; SC-005 not ruled out (the server's share only)
LOAD stage 3: arrivals took wall 9913 ms, scene thread 1026 ms, process 1930 ms, garbage collection 0 ms, fake apps 1% of the process, load average 0.5703125
LOAD stage 3: 300 sessions; resident before collection 2393352 KB, read in 2351 ms
LOAD stage 3: heap used 34903 KB, heap committed 2097152 KB, resident 2393656 KB, JVM native outside the heap 161167 KB, swap 0 KB, available 7617016 KB
LOAD stage 3: per session live heap 56 KB, native 298 KB (of which the JVM tracks 13 KB), together 354 KB (from stage 1)
LOAD stage 3: in use after a collection 331407 KB, held by the process 2393656 KB
LOAD stage 3: in use after a collection 396 KB per session with the one-off costs, budget 2867 KB (reported, not checked)
LOAD stage 3: projected, not measured: 8587 sessions fit with 6500 MB kept free; heap for 8587 sessions: 574 MB
LOAD hold: 300 sessions for 1m with nothing to do
LOAD hold: 0 frames sent; wall 60000 ms, scene thread 0 ms, process 100 ms, garbage collection 0 ms, fake apps 0% of the process, load average 0.1904296875
LOAD new screens: 300 of 300 sessions arrived at once, 175.5 first screens a second, scene thread 5488 us for each new screen
LOAD new screens: the arrivals took wall 1711 ms, scene thread 1646 ms, process 2920 ms, garbage collection 0 ms, fake apps 1% of the process, load average 0.1904296875
LOAD state write skipped: the empty screen has no counter
LOAD held 300 of 300 sessions with the empty screen; the ramp did not stop early
LOAD java 25.0.5.1, processors 4, governor unknown, load average 0.1904296875
LOAD jvm flags: [-XX:+UseG1GC, -XX:+AlwaysPreTouch, -XX:NativeMemoryTracking=summary, -XX:+ExitOnOutOfMemoryError, --enable-native-access=ALL-UNNAMED, -Xms2g, -Xmx2g, -XX:+UnlockDiagnosticVMOptions, -XX:DisableIntrinsic=_base64_encodeBlock,_base64_decodeBlock]
LOAD allocator: MALLOC_ARENA_MAX=unset, MALLOC_TRIM_THRESHOLD_=unset, MALLOC_MMAP_THRESHOLD_=unset, LD_PRELOAD=unset
LOAD available 7520816 KB, swap in use by this process 0 KB
LOAD SC-011 not checked: the empty screen has no text of its own session, so a mix-up would not be seen
LOAD not checked by this run: the ten catalog versions (T103), and the memory budget
```

## A fault found and fixed on the way

The hold test failed now and then with 1 frame. A frame was counted after the fake app had answered it, so the last screen of the ramp could be counted inside the hold. A frame is now counted before it is answered, with a test that was red first. After the fix the harness tests passed 6 times in a row.

## Skipped

- Anything on a device, a run with 10,000 sessions, and slices 4 to 6.
- No test holds more than 300 sessions, so the cap of 300 on the burst is not tested.

## Noticed and not changed

- In the run with rows, the fake apps took 10% to 19% of the process time during the writes, and the lines say the clients disturbed the times. The full run may show the same. Then the write times are only an upper view.
- The processor time of the clients is added after the answer. A phase that ends on the last answer can miss that one answer in the clients' share.
- The design names `ArrivalSchedule` and a `Latencies` class. Neither was built. The due time is one expression, and `percentile` extends the existing file, as the brief says.
- A timed phase keeps a few short lists, one entry for each session, and not only one. None keeps a frame or a document.
- The burst waits for each leaving `serve` to end. It does not check on its own that the scene is closed by then.

## Open questions

- Without `rate`, do the hold and the writes run? Choice taken: yes. Only the ramp times and the burst depend on `rate`.
- How many missing sessions to name? Choice taken: the first 20, then "and N more".
- Which count does SC-011 use now that sessions leave and arrive after the ramp? Choice taken: the number held at the end of the ramp. A session that ends later is still a problem.
- What happens after a problem in a timed phase? Choice taken: the later phases are skipped and the run ends with status 1.
