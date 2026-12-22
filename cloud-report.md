# Run report: #223, what animating screens do to other screens

## Result

No frame budget looks needed up to about 64 animating screens of this size in one process. The first screen stayed under 1 second in every case, up to A = 512. The quiet screen's 95th percentile passed 100 ms once at A = 64, and in most cases from A = 128. These are times from a shared 4 core machine, so read the shape and not the exact values.

The suspicion about unchanged frames is proven. A screen whose effect asks for frames without changing the document renders about 60 times per second, and the acknowledgement rule never holds it back.

## What I did

- Branch `test/223/animating-screens` from `32636dd5`. Last code commit: `d90e25d`.
- `6a2cbf6 test(producer): check that unchanged frames of a running effect send nothing`
- `d90e25d test(producer): measure what animating screens do to other screens`
- Nothing in `producer/src/main` changed.

The measurement is `AnimatingScreensScaleTest` in `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/animation/`. It runs real producer sessions on the real scene thread with a real clock. It fails only when a run is broken.

Properties for the dedicated server, each passed with `-P`: `animationCounts`, `animationRows`, `animationAckMillis` (comma lists for the first and third), `animationWarmupSeconds`, `animationSeconds`, `animationRuns`. Defaults: A = 0,1,2,4,8,16,32,64; 50 rows; acknowledgement 0,10,50 ms; 3 s warm up; 20 s per case; 2 runs. The default matrix takes about 25 minutes.

```
./gradlew :producer:scaleTest --tests '*AnimatingScreensScaleTest'
```

## How it measures

- A screen is a scrolling column with one title and 50 rows of two texts, so every row is in the document (101 texts).
- A `text` screen changes its title on every frame. Only one line changes. A screen that changes every row costs more, so its limits are lower.
- An `unchanged` screen has the same effect and changes nothing.
- The quiet screen's state is written every 200 ms. The time runs from the write to the arrival of the first document that shows that write or a later one.
- A new session opens every second. The time runs from connect to the arrival of its first screen. The session is then closed.
- Every client acknowledges a document the given delay after it arrives. Documents travel in memory, so no time here includes a network.
- Renders are counted by the frame callbacks of each animating screen's effect. The longest gap is the longest time any one animating screen went without a frame.
- Scene busy is the wall time of the tasks on the scene thread, measured by a wrapper around its dispatcher. It includes time the thread was preempted.
- `unchanged` cases use only the first delay (0 ms), since they send nothing after their first document. A = 0 is shown as `none`.
- The clients decode every document in the same process, on the same 4 cores.

## Tables

### A from 0 to 64 (default run)

| run | kind | A | ack ms | renders/s per screen mean/min/max | longest gap ms | documents/s | write to document ms med/p95/max (n) | first screen ms med/p95/max (n) | scene busy % | gc % |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | none | 0 | 0 | - | - | 0.0 | 1/2/7 (100) | 9/10/10 (20) | 2 | 0 |
| 1 | none | 0 | 10 | - | - | 0.0 | 1/3/7 (100) | 9/11/21 (20) | 2 | 0 |
| 1 | none | 0 | 50 | - | - | 0.0 | 1/3/11 (100) | 9/12/16 (20) | 2 | 0 |
| 1 | text | 1 | 0 | 58.3/58.3/58.3 | 27 | 58.3 | 1/3/10 (100) | 9/11/13 (20) | 7 | 0 |
| 1 | text | 1 | 10 | 58.6/58.6/58.6 | 26 | 58.6 | 1/4/11 (100) | 9/10/11 (20) | 7 | 0 |
| 1 | text | 1 | 50 | 19.2/19.2/19.2 | 60 | 19.2 | 1/4/9 (100) | 9/12/13 (20) | 4 | 0 |
| 1 | unchanged | 1 | 0 | 60.2/60.2/60.2 | 24 | 0.0 | 1/5/7 (100) | 8/11/12 (20) | 4 | 0 |
| 1 | text | 2 | 0 | 59.5/59.4/59.5 | 25 | 118.9 | 0/4/10 (100) | 8/10/10 (20) | 8 | 0 |
| 1 | text | 2 | 10 | 58.6/58.6/58.6 | 30 | 117.2 | 1/4/9 (100) | 9/10/16 (20) | 11 | 0 |
| 1 | text | 2 | 50 | 19.2/19.2/19.2 | 59 | 38.4 | 1/2/9 (100) | 9/12/12 (20) | 5 | 0 |
| 1 | unchanged | 2 | 0 | 59.6/59.6/59.6 | 27 | 0.0 | 1/5/12 (100) | 10/11/12 (20) | 7 | 0 |
| 1 | text | 4 | 0 | 58.5/58.5/58.5 | 29 | 234.1 | 1/3/8 (100) | 8/12/13 (20) | 19 | 0 |
| 1 | text | 4 | 10 | 58.7/58.7/58.7 | 30 | 234.9 | 1/3/9 (100) | 9/12/14 (20) | 19 | 0 |
| 1 | text | 4 | 50 | 19.2/19.2/19.2 | 63 | 76.8 | 1/3/8 (100) | 9/11/11 (20) | 8 | 0 |
| 1 | unchanged | 4 | 0 | 59.8/59.8/59.8 | 30 | 0.0 | 1/4/10 (100) | 9/13/14 (20) | 11 | 0 |
| 1 | text | 8 | 0 | 58.9/58.9/58.9 | 32 | 471.3 | 1/8/16 (100) | 10/12/15 (20) | 36 | 1 |
| 1 | text | 8 | 10 | 58.9/58.8/58.9 | 32 | 470.9 | 1/10/14 (100) | 10/12/12 (20) | 37 | 1 |
| 1 | text | 8 | 50 | 19.2/19.2/19.2 | 62 | 154.0 | 1/6/9 (100) | 9/13/14 (20) | 13 | 0 |
| 1 | unchanged | 8 | 0 | 59.2/59.2/59.3 | 32 | 0.0 | 1/9/15 (100) | 10/13/13 (20) | 24 | 0 |
| 1 | text | 16 | 0 | 56.7/56.7/56.7 | 68 | 907.3 | 2/18/37 (100) | 11/18/27 (20) | 79 | 2 |
| 1 | text | 16 | 10 | 57.7/57.7/57.7 | 60 | 923.0 | 2/14/23 (100) | 10/14/16 (20) | 77 | 2 |
| 1 | text | 16 | 50 | 19.2/19.1/19.2 | 77 | 306.7 | 1/9/26 (100) | 11/16/17 (20) | 28 | 1 |
| 1 | unchanged | 16 | 0 | 59.6/59.6/59.6 | 32 | 0.0 | 1/7/17 (100) | 10/12/15 (20) | 41 | 0 |
| 1 | text | 32 | 0 | 40.8/40.7/40.8 | 62 | 1303.9 | 13/36/44 (100) | 17/28/29 (20) | 99 | 3 |
| 1 | text | 32 | 10 | 43.1/43.0/43.1 | 56 | 1378.7 | 11/30/50 (100) | 17/30/38 (20) | 99 | 3 |
| 1 | text | 32 | 50 | 19.3/19.2/19.3 | 79 | 616.3 | 1/10/18 (100) | 9/17/18 (20) | 55 | 1 |
| 1 | unchanged | 32 | 0 | 54.4/54.3/54.4 | 73 | 0.0 | 3/27/63 (100) | 12/28/44 (20) | 84 | 1 |
| 1 | text | 64 | 0 | 15.6/15.6/15.6 | 154 | 999.1 | 72/109/169 (100) | 56/67/116 (20) | 99 | 3 |
| 1 | text | 64 | 10 | 19.5/19.4/19.5 | 106 | 1246.6 | 54/93/122 (100) | 42/57/58 (20) | 99 | 3 |
| 1 | text | 64 | 50 | 16.7/16.6/16.7 | 147 | 1067.9 | 14/93/112 (100) | 15/65/65 (20) | 98 | 3 |
| 1 | unchanged | 64 | 0 | 45.0/45.0/45.1 | 66 | 0.0 | 12/46/54 (100) | 22/32/41 (20) | 99 | 1 |
| 2 | none | 0 | 0 | - | - | 0.0 | 1/2/10 (100) | 8/10/11 (20) | 1 | 0 |
| 2 | none | 0 | 10 | - | - | 0.0 | 1/2/10 (100) | 9/16/20 (20) | 2 | 0 |
| 2 | none | 0 | 50 | - | - | 0.0 | 1/3/9 (100) | 8/11/11 (20) | 1 | 0 |
| 2 | text | 1 | 0 | 58.1/58.1/58.1 | 28 | 58.1 | 1/4/10 (100) | 9/13/14 (20) | 7 | 0 |
| 2 | text | 1 | 10 | 58.3/58.3/58.3 | 25 | 58.2 | 1/4/7 (100) | 8/11/13 (20) | 7 | 0 |
| 2 | text | 1 | 50 | 19.1/19.1/19.1 | 58 | 19.1 | 1/3/7 (100) | 8/10/11 (20) | 4 | 0 |
| 2 | unchanged | 1 | 0 | 59.3/59.3/59.3 | 25 | 0.0 | 1/3/7 (100) | 9/14/16 (20) | 5 | 0 |
| 2 | text | 2 | 0 | 58.0/58.0/58.0 | 39 | 116.0 | 1/4/22 (100) | 10/14/21 (20) | 12 | 0 |
| 2 | text | 2 | 10 | 59.1/59.0/59.1 | 24 | 118.1 | 0/5/8 (100) | 7/9/11 (20) | 10 | 0 |
| 2 | text | 2 | 50 | 19.1/19.1/19.1 | 66 | 38.3 | 1/4/10 (100) | 10/14/16 (20) | 5 | 0 |
| 2 | unchanged | 2 | 0 | 59.2/59.2/59.2 | 27 | 0.0 | 1/3/11 (100) | 9/13/14 (20) | 8 | 0 |
| 2 | text | 4 | 0 | 58.4/58.4/58.4 | 31 | 233.6 | 1/5/11 (100) | 9/13/15 (20) | 21 | 0 |
| 2 | text | 4 | 10 | 59.3/59.2/59.3 | 31 | 237.0 | 0/3/14 (100) | 8/11/23 (20) | 17 | 0 |
| 2 | text | 4 | 50 | 19.2/19.2/19.2 | 59 | 77.0 | 1/4/7 (100) | 7/9/9 (20) | 7 | 0 |
| 2 | unchanged | 4 | 0 | 59.6/59.6/59.6 | 27 | 0.0 | 1/2/7 (100) | 8/11/11 (20) | 12 | 0 |
| 2 | text | 8 | 0 | 58.8/58.8/58.8 | 32 | 470.5 | 1/8/16 (100) | 8/12/14 (20) | 37 | 1 |
| 2 | text | 8 | 10 | 59.0/59.0/59.0 | 34 | 472.3 | 1/8/11 (100) | 8/10/11 (20) | 36 | 1 |
| 2 | text | 8 | 50 | 19.2/19.2/19.2 | 60 | 154.0 | 1/3/9 (100) | 8/13/13 (20) | 14 | 0 |
| 2 | unchanged | 8 | 0 | 59.6/59.6/59.6 | 32 | 0.0 | 1/4/12 (100) | 7/14/16 (20) | 22 | 0 |
| 2 | text | 16 | 0 | 58.1/58.1/58.1 | 38 | 929.9 | 1/11/22 (100) | 9/16/16 (20) | 71 | 2 |
| 2 | text | 16 | 10 | 56.7/56.6/56.7 | 47 | 907.0 | 2/13/32 (100) | 10/16/19 (20) | 76 | 2 |
| 2 | text | 16 | 50 | 19.3/19.2/19.3 | 63 | 308.5 | 1/7/12 (100) | 9/12/13 (20) | 25 | 1 |
| 2 | unchanged | 16 | 0 | 59.6/59.5/59.6 | 32 | 0.0 | 1/8/13 (100) | 10/12/12 (20) | 40 | 1 |
| 2 | text | 32 | 0 | 43.4/43.4/43.4 | 63 | 1388.8 | 12/28/44 (100) | 15/20/28 (20) | 99 | 3 |
| 2 | text | 32 | 10 | 44.5/44.5/44.5 | 50 | 1423.3 | 9/27/32 (100) | 16/20/20 (20) | 99 | 3 |
| 2 | text | 32 | 50 | 19.3/19.2/19.3 | 75 | 617.4 | 1/13/23 (100) | 9/15/21 (20) | 53 | 1 |
| 2 | unchanged | 32 | 0 | 59.1/59.1/59.1 | 42 | 0.0 | 1/12/21 (100) | 9/13/19 (20) | 73 | 1 |
| 2 | text | 64 | 0 | 22.0/21.9/22.0 | 93 | 1406.1 | 45/65/91 (100) | 36/53/57 (20) | 99 | 3 |
| 2 | text | 64 | 10 | 20.6/20.5/20.6 | 89 | 1317.9 | 50/79/96 (100) | 39/52/54 (20) | 99 | 3 |
| 2 | text | 64 | 50 | 18.2/18.2/18.2 | 106 | 1164.8 | 4/26/62 (100) | 11/26/32 (20) | 97 | 2 |
| 2 | unchanged | 64 | 0 | 46.6/46.6/46.6 | 79 | 0.0 | 13/33/43 (100) | 15/25/28 (20) | 99 | 1 |

### A = 128 and 256

Same command with `-PanimationCounts=128,256`.

| run | kind | A | ack ms | renders/s per screen mean/min/max | longest gap ms | documents/s | write to document ms med/p95/max (n) | first screen ms med/p95/max (n) | scene busy % | gc % |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | text | 128 | 0 | 8.7/8.7/8.7 | 197 | 1118.9 | 96/205/265 (100) | 105/158/161 (20) | 99 | 3 |
| 1 | text | 128 | 10 | 9.4/9.3/9.4 | 197 | 1199.8 | 92/241/264 (100) | 97/148/165 (20) | 99 | 4 |
| 1 | text | 128 | 50 | 9.2/9.2/9.2 | 235 | 1181.7 | 88/198/332 (100) | 92/148/148 (20) | 99 | 4 |
| 1 | unchanged | 128 | 0 | 24.1/24.1/24.1 | 128 | 0.0 | 47/106/179 (100) | 36/60/62 (20) | 100 | 1 |
| 1 | text | 256 | 0 | 4.6/4.5/4.6 | 352 | 1166.8 | 104/240/322 (100) | 197/265/303 (20) | 100 | 6 |
| 1 | text | 256 | 10 | 4.1/4.1/4.1 | 345 | 1058.6 | 139/258/378 (100) | 222/299/327 (20) | 100 | 6 |
| 1 | text | 256 | 50 | 4.0/3.9/4.0 | 398 | 1014.1 | 120/267/369 (100) | 244/331/353 (20) | 99 | 6 |
| 1 | unchanged | 256 | 0 | 10.7/10.7/10.7 | 170 | 0.0 | 107/209/257 (100) | 95/122/132 (20) | 100 | 2 |
| 2 | text | 128 | 0 | 10.1/10.0/10.1 | 164 | 1287.5 | 100/173/211 (100) | 92/112/139 (20) | 99 | 3 |
| 2 | text | 128 | 10 | 9.7/9.6/9.7 | 153 | 1238.9 | 101/182/224 (100) | 95/123/124 (20) | 99 | 5 |
| 2 | text | 128 | 50 | 8.2/8.2/8.2 | 227 | 1053.2 | 77/258/309 (100) | 124/181/190 (20) | 99 | 4 |
| 2 | unchanged | 128 | 0 | 24.8/24.7/24.8 | 101 | 0.0 | 48/87/124 (100) | 30/44/47 (20) | 100 | 1 |
| 2 | text | 256 | 0 | 4.1/4.1/4.1 | 373 | 1053.5 | 131/251/375 (100) | 244/286/299 (20) | 99 | 7 |
| 2 | text | 256 | 10 | 3.9/3.9/3.9 | 401 | 999.3 | 152/272/365 (100) | 240/347/354 (20) | 100 | 6 |
| 2 | text | 256 | 50 | 3.8/3.8/3.8 | 399 | 978.0 | 130/272/515 (100) | 235/329/374 (20) | 99 | 6 |
| 2 | unchanged | 256 | 0 | 11.6/11.5/11.6 | 180 | 0.0 | 110/207/277 (100) | 86/123/147 (20) | 100 | 2 |

### A = 512

Same command with `-PanimationCounts=512 -PanimationAckMillis=0`. The test JVM kept Gradle's default heap, and the `text` cases spent 31% of the time in garbage collection. Treat these two rows as less reliable.

| run | kind | A | ack ms | renders/s per screen mean/min/max | longest gap ms | documents/s | write to document ms med/p95/max (n) | first screen ms med/p95/max (n) | scene busy % | gc % |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | text | 512 | 0 | 1.5/1.5/1.5 | 871 | 787.3 | 331/677/1073 (92) | 551/743/790 (20) | 99 | 31 |
| 1 | unchanged | 512 | 0 | 6.8/6.7/6.8 | 215 | 0.0 | 71/283/319 (100) | 139/151/163 (20) | 100 | 8 |
| 2 | text | 512 | 0 | 1.7/1.7/1.8 | 780 | 885.2 | 263/627/831 (90) | 459/530/722 (20) | 100 | 31 |
| 2 | unchanged | 512 | 0 | 7.9/7.9/7.9 | 162 | 0.0 | 57/239/247 (100) | 113/130/132 (20) | 100 | 8 |

## Answers

### 1. From how many animating screens on are the limits passed?

I read "passes 100 ms" on the 95th percentile.

| kind | quiet screen, median over 100 ms | quiet screen, p95 over 100 ms | first screen over 1 s |
|---|---|---|---|
| text | about 256 (77 to 101 at 128, 104 to 152 at 256) | 128 (173 to 258). At 64 one of six runs: 109 | not reached at 512 (maximum 790) |
| unchanged | 256 (107 and 110) | between 64 and 256 (46 and 33 at 64, 106 and 87 at 128, 209 and 207 at 256) | not reached at 512 (maximum 163) |

By the maximum, the `text` kind passed 100 ms at A = 64 in three of six runs (169, 122, 112).

### 2. Does the wait grow with A, and is the order fair?

It grows, but only after the scene thread is full. Below that the quiet screen's median is 0 to 2 ms. Full means about A = 20 to 30 for `text` with 0 or 10 ms, about A = 60 with 50 ms, and about A = 40 to 60 for `unchanged`. After that, renders per second of each animating screen fall as 1/A, and the waits grow roughly in proportion to A.

The order is fair. In every case the slowest and the fastest animating screen got almost the same number of frames (at most 0.2 renders/s apart). The longest gap between two frames of one screen was at most about 4 times its mean period, and under 0.9 s even at A = 512. No screen was left out. A written screen and a new session wait in the same queue as the animations, with no priority.

At saturation one `text` render with its read took about 0.7 to 1 ms here (about 1,000 to 1,400 documents per second). One `unchanged` render took about 0.35 ms.

### 3. Does the acknowledgement rule already limit the first kind enough?

Not at 10 ms. The rate is the same as at 0 ms (about 59 renders/s), because the 16 ms frame pause and the wait for the acknowledgement run at the same time.

At 50 ms it helps a lot below saturation: 19 renders/s instead of 59, and 28% busy instead of 71 to 79% at A = 16, 55% instead of 99% at A = 32. It moves saturation up by about three times. Once the thread is full (A = 64 and more), the delay makes little difference.

It does nothing for the `unchanged` kind.

A real acknowledgement takes the round trip plus the device's time to apply the document. So on real networks of 10 to 50 ms the limit is at least as strong as measured at these delays.

## Possible fixes

Paths start at `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`. Line numbers are at `32636dd5`. The expected gains below were not measured.

1. Slow down a screen whose frames change nothing. In `internal/LiveScreen.kt`, `sendChanges` (lines 182 to 187) would tell `awaitWork` (line 226) that `frameToSend` returned null, and the pause at line 233 would grow after several such frames. The constant goes next to line 43, and the `framePause` parameter (lines 63 and 77) takes a duration. A state write must still wake the screen at once. Cost: an effect that counts frames runs slower, and its first visible change can be late by one long pause. It saves the whole cost of the `unchanged` kind above the new rate (about 2.5% of the thread per such screen today).
2. A lower frame rate for animating screens. `internal/LiveScreen.kt` line 43, or per screen at lines 77 and 233. At 33 ms the load of each screen would roughly halve. Cost: choppier animation for every server, also when the thread is idle. A rate that drops only when the thread is busy avoids that and needs a load signal from `internal/scene/SceneThread.kt`.
3. A cap for the whole process. A shared limiter for frames that no state write asked for, created once, passed in at `internal/session/ScreenOpening.kt` lines 29 to 45 and awaited at `internal/LiveScreen.kt` line 233. A setting for it would go in `ProducerLimits.kt` (public API, so its own piece of work and an ADR). Cost: new shared state, and every animation slows when the cap is reached. It keeps the other screens' waits bounded at any A.
4. Fair sharing. Not needed between animating screens, since the measured order is already fair. A variant that would help is priority for first screens and written screens over animation frames: a dispatcher with two queues at `internal/scene/SceneThread.kt` lines 14 to 17, with `internal/LiveScreen.kt` lines 233 to 237 marking which is which. Cost: a new dispatcher, and a rule so that animations are not starved.
5. More producer processes, as ADR 0021 already says. No code.

### Which one the numbers support

No budget now. If the target is up to about 64 animating screens of this size per process, today's producer meets both limits or comes very close. If one change is made, I would make fix 1: it removes work that sends nothing and that the acknowledgement rule never limits. It would not move the limit for the `text` kind. A cap or a priority is worth it only if far more than 64 animating screens per process is a target. Run the test on the dedicated server before deciding.

## The normal test

`given a screen whose effect asks for frames without changing it, when it renders, then nothing more is sent` in `LiveScreenWindowTest`. It uses the real window of one frame. After one acknowledgement the effect keeps getting frames and no further document follows. It does not assert the rate, so fix 1 would not break it.

It passed when first run, since it describes what happens today. So it has no red run before the code. Its red runs come from breaking the code, each undone with the reverse edit:

- In `LiveScreen.awaitWork`, `if (window.hasRoom && (readOwed || hasOtherWork())) return` changed to `if (window.hasRoom && readOwed) return`. Failure: `AssertionFailedError: the effect got 1 frames`, at `assertTrue(actual = frames > 1, ...)`.
- In `FrameNumbering`, `if (repeatsLast && !needsCorrection ...)` changed to `if (repeatsLast && needsCorrection ...)`. Failure: `TurbineAssertionError: Expected no events but found Item(Sent(revision=2, ...))`, at `expectNoEvents()`.

For the scale test, the first break above with `-PanimationCounts=4` made it fail with `IllegalStateException at CaseRun.kt:106` (`No animating screen got a frame`).

## Commands and exit codes

`LANG` and `LC_ALL` were `C.UTF-8` for every Gradle command.

| command | exit |
|---|---|
| `./gradlew :producer:test --tests '*LiveScreenWindowTest'` | 0 |
| the same with the first break (run twice) | 1 |
| the same with the second break (run twice) | 1 |
| `./gradlew :producer:test :producer:detekt` before each of the two commits | 0 |
| short `scaleTest` trial, first try (my build script used syntax that Gradle scripts do not take, fixed) | 1 |
| short `scaleTest` trial, second try | 0 |
| short `scaleTest` with the first break | 1 |
| `scaleTest`, default matrix | 0 |
| `scaleTest`, A = 128,256 | 0 |
| `scaleTest`, A = 512 | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `d90e25d` | 1 |
| `./gradlew :contract-tests:jvmTest --tests '*ConfirmedShowContractTest' --rerun`, five times | 0 each |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The full check had two failures:

- `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". Expected, since the run is root.
- `ConfirmedShowContractTest`, "given a home tick with unchanged size, when confirmed, then producer sends one Screen". Not expected. The assertion at line 37 of the stack found `ScreenSent` and `MeasuredReceived` but no `AppliedReceived`. It passed in all five reruns. The diff touches nothing this test builds from, so I take it as a timing flake under load.

## Skipped

- Device and emulator steps. There is none, and nothing rendered on a consumer changed.
- A second full check after the flake. The failed class was rerun instead.

## Noticed and not changed

- `ConfirmedShowContractTest` seems flaky: it asserts right after `runCurrent()` that the producer side already received the acknowledgement. I did not look further.
- `LiveScreenFrameTest` already asserts one frame per 16 ms for an effect that asks for frames without changing anything, with a window that never fills. A slow-down fix would have to change that test.
- `scaleTest` without `--tests` also runs the 300 screen memory test.
- The scale test cannot set the test JVM's heap. For A of 512 or more on the server, a larger heap is worth adding.

## Open questions

- Is the 100 ms limit meant for the median, the 95th percentile or the maximum? I used the 95th percentile and give all three.
- A up to 64 did not reach the limits. I added 128, 256 and 512 with the same test instead of guessing.
- The brief does not say whether new sessions stay open. I close each after its first screen, so the load stays the same through a case.
- The brief does not say how much of a `text` screen changes per frame. I change one line.
