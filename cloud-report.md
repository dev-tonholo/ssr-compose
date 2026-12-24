CHANGES REQUESTED

Review of `docs/372/acceptance-results`, head `a5c50c27fd6fedef875f2813acd85416fdd68dc8`, base `725bf09b2`. The sample screen and its test are sound. One medium finding is in the record.

Paths below are under `specs/001-consumer-catalog-bridge/`.

## Findings

### Medium: SC-018 is marked met, but the record does not support all of it

`measurements.md:1548`, `measurements.md:1575` to `1583`, `contracts/messages.md:136`, `tasks.md:153`.

SC-018 begins: "When the server changes a screen faster than the device can draw it, up to one change every 16 ms, the app shows the newest state it can and never runs out of memory or hangs."

1. `measurements.md:1583` says `row-on-top-16` was not shown within 125 s, in three openings of three. That is a 1,000-row screen changing every 16 ms. The row reads "yes" because the ten minute run used another screen. The first sentence of SC-018 is not limited to that screen. A user of this screen sees only the loading state.
2. SC-018 also asks that "at most one update waits on the device at any time". The Limit and Result cells leave this out. `measurements.md:1579` argues it from the protocol. No peak was recorded, and T145 asks for it ("Record crashes or hangs, peak pending updates (at most one)").

Proof: the words of `spec.md` (SC-018) and of `tasks.md` (T145) against the lines above. I did not run the screen on a device or on the host.

Fix: mark SC-018 as met for the ten minute and home screen runs only, or as not met. Name the `row-on-top-16` case in the row. Say that the pending count was not recorded and rests on rule 14. Change `messages.md` and T145 to match. No new run is needed.

### Minor

1. `design/R20-sending-only-what-changed.md:665`: "It ran again on the revision that met SC-017 and SC-019" is marked "Done". SC-019 was measured on `6e1eb651` (`measurements.md:1554`), and SC-020 on `6075206d`. The send and acknowledge paths changed between them. Fix: say that SC-019 was not run again on that revision.
2. `design/R20-sending-only-what-changed.md:668` says "the owner said yes on 2026-12-24". `measurements.md:1573` says "once the owner agrees". The two differ. I found no record of the yes in the comments of #372 or #383, so I could not check it.
3. `measurements.md:1546`: the SC-017 row gives only the once a second case. The longest frame "13.3 ms" is from that case. At 16 ms (`measurements.md:1531`) the longest was 16.2 ms, the median 7.8 ms, and one of three runs 8.12 ms, over the limit. The verdict follows from the counting rule of the checkpoint, but the row does not show how small the margin is.
4. `measurements.md:1567` and `1572`: a change of `row-on-top-1000` gives two documents, and both are counted. So 134.9 ms and 156.8 ms are per document, not per added row. SC-020 asks to report "an update that adds a row on top". Fix: say the figures are per document, or give the time per added row.
5. `measurements.md:1554`: the code is named as `6075206d`. That commit is on the branch of #555, not on `main`, and it has no `RowOnTopScreen.kt`, so the server of the row on top runs was built from other code. The app code of `6075206d` differs from `725bf09b2` only by an annotation, a KDoc line and tests. Fix: name the server revision too.
6. `measurements.md:1561` to `1563`: the design row says the run counted the confirmed form, but this section does not say so.
7. `measurements.md:1554` onward: T145 asks for the commands. The section gives none, and the log patch and the R8 change are not in the repository.
8. T145 also asks to record the results in `research.md`. It was not changed. `research.md:719` and `design/R20-sending-only-what-changed.md:11`, `428` to `438` still give 225.7 ms, the JSON frame size and a worked out 257 ms for `rows-1000`, which now measures 132.4 ms. The design says at line 671 to read Figures again before slice 1.

## Numbers compared

- SC-017 7.68, 10.27, 13.3: same in `measurements.md` checkpoint, the new table and the design. See minor 3 for 16 ms.
- SC-018 10.1 MB: 163,068 minus 152,684 is 10,384 kB, which matches in units of 1,024. 9.2 to 9.4 matches 276, 280 and 282 in 30 s. 2.8 matches 171, 165 and 170 in 60 s.
- SC-019 47.2 to 49.2: same in the SC-019 section, the table and the design.
- SC-020 118.4, 148.6, 116.2, 145.5: same in both tables and the design. "about 95 ms" in `messages.md` matches 94.7. 80% matches 94.7 of 118.4 (73% to 78% on the other rows). 249 KB (CBOR) and the older 355 KB (JSON) differ by codec, see minor 8.
- SC-021 21 to 26 ms: matches 1,230 to 1,570 ms over about 60 updates. 122 ms is the number in `spec.md`.

## The checks

1. Scope: the sample screen, the record and the start condition are done. No library file changed. Missing parts of T145 are in minor 7 and 8. `messages.md` and `tasks.md` also changed, which fits the task.
2. What the change makes wrong: `ProbeShape` gained one value and its only `when` handles it. `CounterRow` went from private to internal. The new screen names are unique (test).
3. Proofs: see the finding and the numbers above. SC-021's second half is in `LiveScreenWindowTest` (first two tests), which I read and did not run. No release exists (`gh api .../releases` gives 0), and #349 is closed.
4. The new screen keeps `key(...)` around each row. Its test failed, at `ProbeScreensTest.kt:215`, under each of four breaks, each undone after: top row missing (`ComparisonFailure`), last row not dropped, `key` removed, and a middle row dropped instead of the last (`AssertionError` for the last three).
5. Commits: the second commit changes only documents, so the build of the head covers the code of the first. The first was not checked out alone.
6. Rules: one line commit messages, no trailer, author and committer are the same. No added line in `samples` is over 120 characters. detekt ran in the sample build.
7. Documents: see minor 8. `check-links.py` and `sync-agents.py --check` pass.

## Commands

- `python3 .ai/scripts/check-links.py`: exit 0, 292 links, 0 broken.
- `python3 .ai/scripts/sync-agents.py --check`: exit 0.
- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`: exit 1, dependencies not resolved.
- The same with `-I <mirror init script outside the repository>` for Maven Central: exit 0.
- `./gradlew -I <mirror> -p samples/server build`: exit 0. `ProbeScreensTest` ran 16 tests with 0 failures.
- `./gradlew -I <mirror> -p samples/server test --tests '*ProbeScreensTest'`, once per break: exit 1 each time.

## Skipped

The full check, as the brief says. Every phone run. No new run is asked for.
