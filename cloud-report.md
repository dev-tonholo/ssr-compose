PASS

# Review: us1-producer-reading-tests

Branch `test/35/read-screen`, head `8818624007cda9c597e010b0cfc1ad196f9b87ea`, base `32636dd5`, five commits, three new test files. No critical, major or medium finding. I changed nothing. Every break and probe was undone, and `git status` was clean before this report.

## Findings

### Minor: the font scale test passes because a float error rounds the helpful way

`producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/ProducerSessionDeviceTest.kt:33` (size) and `:41` (assertion).

On paper the values are whole pixels at density 5: 101 px of font, 202 px of line. The engine does not get 202 directly. It takes `32 / dpToSp(101 / 5) * 101` in 32 bit floats and rounds the result up (`LineHeightStyleSpan.kt`, `ceil`). `dpToSp` gives 16.000002 instead of 16, so the line is 201.99997 px and `ceil` gives 202. An error in the other direction would give 203, and the test would be off by 0.2 dp with a tolerance of 0.01. `TextLineHeight` documents this 1 px.

Proof: the same test on unchanged main code with 22 sp (expected 2 x 24.8 = 49.6 dp, line 44 sp) fails with 49.800003. There the exact line is 248 px and the float one is 248.00003, so `ceil` gives 249.

The test is deterministic and correct today, so this does not block. A change that only reorders the float arithmetic of the curve could break it. I tried two such rewrites of `dpToSp` in a float model and both still gave 202.

Suggested fix: use a text size that is a point of the curve, so the round trip is exact. With 24 sp, line height 48 sp and `EMULATOR_CURVE_TEXT_SIZE_DP = 26.4f`, I ran the test: exit 0 on unchanged code, and with the linear curve it fails with expected 52.8, actual 62.4.

### Nit: some new tests repeat what tests on main already hold

With each reading broken, the full suite shows these tests on `main` failing too:

- Weight: `ScreenReaderTest` "given a padded text in the bundled Roboto" and `ExampleOneReaderTest`, so the new bold test (`TextStyleReadingTest.kt:73`) adds no new protection.
- Heading: `ScreenReaderTest` "given a padded box marked as a heading".
- Text description: two tests of `LiveScreenWakeTest` (they are about waking, not about this reading).
- Box semantics: the heading box test of `ScreenReaderTest`.

Also, the centered and the end aligned tests fail under the same one break, and the mapping itself is held by `TextAlignReadingTest`. The item brief asked for each of these cases, so I suggest no change. Rule 10 of `testing.md` would allow dropping the bold test.

### Nit: the font scale test name is a little wider than its assertion

`ProducerSessionDeviceTest.kt:41`. It asserts the height a second line adds, which is the line height times `curve(16) / 16`. It does not compare the text's size as such. A clearer name would be "then each line is taller as the curve of its size says".

## The points to look at first

1. My own number: the line height is 32 sp, the font 16 sp, and ADR 0023 says that above font scale 1.05 the line height follows the factor of the font size. The curve gives 16 sp as 20.2 dp (between 14 to 18.8 and 18 to 21.6). So one line advance is 32 x 20.2 / 16 = 40.4 dp. This matches the test. With a linear 1.3 it is 32 x 1.3 = 41.6 dp, so the test would fail. I ran the worker's linear curve break: expected 40.4, actual 41.600002. A rule that converts the line height on its own (`curve(32)` = 35.2) also fails it: actual 35.2. A linear factor in `TextScaling.scaledOn` alone fails it too, but because the reader refuses the screen, not on the number.
2. Tolerance: see the minor finding. The right to left test is safe: 2057, 150 and 250 px give 381.4 and 331.4 dp, and the tolerance only covers float subtraction.
3. Names: each one matches its assertions, with the nit above. Comparing the whole `NodeSemantics` also asserts that nothing else is announced, which is behavior a screen reader user sees. A change that keeps the behavior does not break it. A new field with a null default would not either.
4. Repeats: see the first nit.
5. Per commit: all five pass, table below. The session test exists only in the last commit.

## The check list

1. Brief: all five cases are there. Only test files changed. `ScreenReaderTest` and the scroll tests are untouched. One commit per topic.
2. Main code is unchanged, so no caller is affected.
3. Each suspicion has a probe: the 22 sp run above and the breaks below.
4. Each new test fails for the reason in its name under at least one break. None copies a list or constant from the main code.
5. Commits: see the table.
6. Rules: no `!!`, no wildcard import, no `java.util.concurrent`, no `@Suppress`, no comment besides the three test sections, no line over 120. Commit messages are one line with no trailer, with one author and committer.
7. Documents: nothing is made wrong by adding tests.

## Commands

All Gradle commands ran with `LANG=C.UTF-8 LC_ALL=C.UTF-8` and `--configuration-cache`.

| Command | Exit code |
|---|---|
| `./gradlew :producer:check` on `8818624` | 0 |
| `./gradlew :producer:detekt :producer:test --tests` for the new classes on `10b3d90` (3 tests) | 0 |
| the same on `26340a8` (5 tests) | 0 |
| the same on `9ef11ee` (7 tests) | 0 |
| the same on `5421ccf` (10 tests) | 0 |
| the same on `8818624` (12 tests) | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Breaks

Full `./gradlew :producer:test --continue`, 601 tests in the `test` task, one break at a time.

| Break | Exit code | Failing tests |
|---|---|---|
| alignment always `Start` | 1 | the three alignment tests |
| direction always `Ltr` in the reader | 1 | the left aligned right to left test |
| italic always false | 1 | the italic test |
| weight always `Normal` | 1 | the bold test and two tests on main |
| role always null | 1 | box role (`List is empty`), text role |
| description dropped | 1 | box and text description, two `LiveScreenWakeTest` |
| heading always false | 1 | text heading, one `ScreenReaderTest` |
| box semantics not copied | 1 | box role, box description, one `ScreenReaderTest` |
| text semantics null | 1 | the three text semantics tests, two `LiveScreenWakeTest` |
| scene direction always `Ltr` | 1 | the right to left session test, `SceneSetupTest` |
| engine line height always the converted px | 1 | the font scale test (35.2) and two tests on main |
| linear factor in `TextScaling.scaledOn` | 1 | the font scale test and three tests on main |
| band condition of `layoutLineHeight` always true | 0 | none |

With `--tests '*ProducerSessionDeviceTest'`, the linear curve in `ScreenOpening.kt` gave exit 1.

## Noticed, not from this delivery

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/text/TextScaling.kt:95`: with the condition of `layoutLineHeight` replaced by one that is always true, all 601 tests still pass. I did not look into whether that line still has an effect now that the text engine measures server text. It may deserve an item.

## Skipped

- The full `./gradlew build`, because only tests changed, as the brief says.
- Anything that needs a device.

## Open questions

None.
