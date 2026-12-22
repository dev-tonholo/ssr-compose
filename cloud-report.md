PASS

Reviewed `test/372/probe-screens`, commit `936727fa`, on base `32636dd5`. No critical, major or medium finding.

## Findings

Both are minor and do not block.

1. `samples/server/src/main/kotlin/dev/tonholo/ssrcompose/samples/server/HomeScreenV1.kt:59` (used by `ProbeScreens.kt:175`), older than this commit: a `-16` screen does not tick at exactly 16 ms. The loop waits 16 ms after the previous tick and then needs the one scene thread, which also renders. With a slow or silent client the measured period was 16.3 to 16.7 ms. With a client that confirms at once it was 17.7 to 18.9 ms on the 100-row and home screens, and 22.2 to 25.0 ms on the 1,000-row screens. Nothing queues. Fix, if wanted: none in this commit. A measurement should not assume 62.5 changes per second, and should not count missed updates from the name.
2. `samples/server/src/test/kotlin/dev/tonholo/ssrcompose/samples/server/ProbeScreensTest.kt:224`: the name test repeats a list from the source, which `.ai/rules/testing.md` rule 10 says not to do. It fails when a name is removed, but it does not show that a screen can be opened by that name. Fix: drop it, or open each name through the producer.

## Points

1. Old screens: for all 10 old names I wrote the encoded `Screen` message on open, and after one tick for the 8 ticking ones, with a fixed tick value, on base and on head. All 18 files are byte-identical (`diff -r` found no difference).
2. New shape: it shares `SingleRowScreen` with `single-row`, with 100 as the row count. The tests show 100 components in 202 nodes, and two updates where only the text of row 1 changes. Breaking the row count or making row 2 change fails them.
3. 16 ms: see finding 1 and the table below. Nothing queues for a slow client. One frame waits for its confirmation, later ticks only overwrite the state, and the next frame carries the newest value. A silent client got 1 frame in 5 s, and one more, fresh, after a late confirmation, then nothing.
4. Tests: each of the three failed for the reason in its name, see the breaks below.
5. Reach: the sample app opens only `home`, `server-only` and `delivery`. The new names are reached only by a client that asks for them, as the old probe screens are. The server listens on `127.0.0.1` unless the host variable says otherwise.
6. Code and commit: one line Conventional Commit, no trailer, no line over 120 characters, and detekt ran in the sample build and passed. The only rule note is finding 2.

## Timing

A temporary test, not committed: real dispatchers, in-memory connection, one session, 3 s warm up, then 5 s measured, on a 4-core cloud machine. "Confirm" is the delay before the client confirms a frame. "Age" is the time from the tick value in the frame to its arrival, median.

| Screen | Confirm | Tick period ms | Frames per s | Age ms |
|---|---|---|---|---|
| home-16 | at once | 18.2 | 55.0 | 19 |
| home-16 | 500 ms | 16.7 | 2.0 | 16 |
| home-16 | never | 16.5 | 1 frame | 18 |
| single-row-of-100rows-16 | at once | 17.7 | 56.4 | 19 |
| single-row-of-100rows-16 | 500 ms | 16.4 | 2.0 | 12 |
| single-row-of-100rows-16 | never | 16.3 | 1 frame | 19 |
| single-row-16 | at once | 22.2 | 44.2 | 29 |
| single-row-16 | 500 ms | 16.4 | 2.0 | 19 |
| single-row-16 | never | 16.4 | 1 frame | 26 |
| rows-16 | at once | 23.1 | 42.7 | 30 |
| rows-16 | 500 ms | 16.6 | 2.0 | 30 |
| rows-16 | never | 16.4 | 1 frame | 27 |

An earlier run of the same test gave periods up to 18.9 ms on the 100-row screen and 25.0 ms on `single-row-16` when confirming at once.

## Breaks

Each was made in `ProbeScreens.kt`, run with `--tests '*ProbeScreensTest'` (exit 1), then undone with the reverse edit. `git status` was clean after each.

| Break | Failed test | Assertion |
|---|---|---|
| small row count 101 | holds 100 components in 202 nodes | `expected:<100> but was:<101>` |
| row 2 also shows the count | only the text of row 1 changes, and the old single row update test | documents differ (`ScreenDocument` not equal), and `Expected value to be true` in the old test |
| `rows-16` removed from the list | the small and 16 ms screens are there | `expected:<[]> but was:<[rows-16]>` |

## Commands

All with `LANG=C.UTF-8 LC_ALL=C.UTF-8`.

| Command | Where | Exit |
|---|---|---|
| `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` | base | 0 |
| `./gradlew -p samples/server build --continue` | base | 0 |
| `./gradlew -p samples/server build --continue` | head | 0 |
| `./gradlew -p samples/server test --tests '*ProbeScreensTest.dumpOldScreens'` (temporary test) | base and head | 0 and 0 |
| `./gradlew -p samples/server test --tests '*ProbeScreensTest'`, three breaks | head | 1, 1, 1 |
| `./gradlew -p samples/server test --tests '*TimingScratchTest'` (temporary test) | head | 0 |
| `./gradlew -p samples/server build` | head, clean tree | 0 |

The timing test failed to compile twice before it ran (a wrong import and method name, then a compiler plugin error on a local function in the scratch file). Neither touched the reviewed code.

## Skipped

- The full root check and the two `.ai/scripts` checks: the brief says the full check is not needed, and nothing was changed.
- Anything on a device: there is none.
- The benchmark app, the measurement script and library code: out of scope.

## Noticed and not changed

- The sample server shares one scene thread between all sessions. A second open `-16` screen would slow the ticks and frames of the first, so measure with one session.

## Open questions

None.
