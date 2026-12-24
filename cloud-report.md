# 384: the producer sends LocalSwitcher (producer half of T127)

Result: DONE. Branch `feat/384/producer-switcher`, base `dd0199e9`, not pushed.

## Commits

- `e8533719` feat(producer): send a local switcher with every variant laid out
- `29f59e94` feat(producer): send a switchTo click as a local click (with the texts)

Both are signed (`%G?` is G). Size against the base: 11 files, 594 insertions, 17 deletions. If a changed line counts twice, that is 611, over the 600 cap; counted as added lines it is under. To get there I removed KDoc from internal declarations and merged some tests.

## What changed

- `producer/.../LocalSwitcher.kt`: `LocalSwitcher` and `LocalSwitcherScope.switchTo`.
- `producer/.../internal/switcher/SwitcherSemantics.kt`: the semantics properties and the layout that places every variant at 0, 0 and takes the size of the selected one.
- `producer/.../internal/reader/SwitcherReading.kt`: the `Switcher` node, the two refusals and the token to node id map built before reading.
- `ScreenReader.kt`, `ClickReading.kt`, `NotSendableReason.kt`.
- `SwitcherReaderTest.kt` (16 tests).
- Texts: `contracts/producer-api.md`, `contracts/messages.md`, `design/R20-server-rendered-content.md`, `docs/limitations.md`. The last one is not in the brief; documentation rule 8 asks for it. Another worker may edit the same file. T127 is not ticked.

## Red runs

Logs are in `.crew-out/` of the workspace. The console gives the exception type and line only.

First commit, `red1.log`, against a skeleton that only composed one variant in a Box:

```
SwitcherReaderTest > given a switcher with a click, semantics or a scroll, when read, then the screen is not sendable() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:177
SwitcherReaderTest > given the last variant selected, when the screen drops it, then the new last one is selected() FAILED
    java.lang.IllegalStateException at SwitcherReaderTest.kt:228
SwitcherReaderTest > given an app component in the hidden variant, when read, then the screen is not sendable() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:143
SwitcherReaderTest > given a larger second variant, when read, then the largest size is its size() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:250
SwitcherReaderTest > given a node offset past its variant, when read, then the largest size holds it() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:250
SwitcherReaderTest > given 1 or 17 variants, or an initial one out of range, when composed, then it throws() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:188
SwitcherReaderTest > given a switcher with a background, when read, then the screen is not sendable() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:155
SwitcherReaderTest > given a live screen, when select is called, then it shows that variant and the content below moves() FAILED
    java.lang.IllegalStateException at SwitcherReaderTest.kt:205
SwitcherReaderTest > given two variants of different size, when read, then both are sent and the box is the selected one's() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:250
SwitcherReaderTest > given a padded switcher, when read, then its box leaves the padding out and its nodes start at its corner() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:250
SwitcherReaderTest > given initial 1, when read, then selected is 1 and the box is the second variant's() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:250
11 tests completed, 11 failed
```

Second commit, `red2.log`, with `switchTo` doing nothing:

```
SwitcherReaderTest > given a switchTo box read before its switcher, when read, then it carries that switcher's id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:252
SwitcherReaderTest > given switchTo and clickable on one node, when read, then the click is local() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:270
SwitcherReaderTest > given a switchTo to a variant out of range, when composed, then it throws() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:348
SwitcherReaderTest > given a switchTo box and a switchTo text, when read, then each has a local click with this switcher's id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:206
SwitcherReaderTest > given a nested switcher, when a click inside names the outer one, then it carries the outer id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:229
19 tests completed, 5 failed
```

Three tests of the second commit passed at once against that skeleton, since "no click" was already true: the disabled node and the two cases of switchers the document does not hold. Their red evidence is the breaks `ignore-disabled`, `ids-unplaced` and `ids-every-slot` below.

A later case (an old scope after `variants` shrank), `red3.log`:

```
SwitcherReaderTest > given a variant the screen drops, when read, then no selection or switchTo click names it() FAILED
    java.lang.IllegalArgumentException at SwitcherReaderTest.kt:353
16 tests completed, 1 failed
```

## Breaks

Each was applied alone, the class was run, and the edit was undone. The first run of the script was stopped by a time limit in the middle of a break; I restored that line by hand, and `git diff` and the gates after it were clean.

Run on the content of the first version of commit 2 (`eeea3895`, since amended). Line numbers belong to that file.

```
## no-local: exit 1
SwitcherReaderTest > given a switchTo box read before its switcher, when read, then it carries that switcher's id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:273
SwitcherReaderTest > given switchTo and clickable on one node, when read, then the click is local() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:289
SwitcherReaderTest > given a switchTo box and a switchTo text, when read, then each has a local click with this switcher's id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:237
SwitcherReaderTest > given a nested switcher, when a click inside names the outer one, then it carries the outer id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:256
16 tests completed, 4 failed
## nearest: exit 1
SwitcherReaderTest > given a switchTo box read before its switcher, when read, then it carries that switcher's id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:273
SwitcherReaderTest > given a nested switcher, when a click inside names the outer one, then it carries the outer id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:256
16 tests completed, 2 failed
## prefer-remote: exit 1
SwitcherReaderTest > given a switchTo box read before its switcher, when read, then it carries that switcher's id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:273
SwitcherReaderTest > given switchTo and clickable on one node, when read, then the click is local() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:289
SwitcherReaderTest > given a switchTo box and a switchTo text, when read, then each has a local click with this switcher's id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:237
SwitcherReaderTest > given a nested switcher, when a click inside names the outer one, then it carries the outer id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:256
SwitcherReaderTest > given switchTo boxes for switchers the document does not hold, when read, then they have no click() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:322
16 tests completed, 5 failed
## ignore-disabled: exit 1
SwitcherReaderTest > given a disabled switchTo node, when read, then it has no click() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:301
16 tests completed, 1 failed
## no-target-require: exit 0
## ids-as-read: exit 1
SwitcherReaderTest > given a switchTo box read before its switcher, when read, then it carries that switcher's id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:273
SwitcherReaderTest > given switchTo boxes for switchers the document does not hold, when read, then they have no click() FAILED
    java.lang.IllegalArgumentException at SwitcherReaderTest.kt:312
16 tests completed, 2 failed
## ids-unplaced: exit 1
SwitcherReaderTest > given switchTo boxes for switchers the document does not hold, when read, then they have no click() FAILED
    java.lang.IllegalArgumentException at SwitcherReaderTest.kt:312
16 tests completed, 1 failed
## ids-every-slot: exit 1
SwitcherReaderTest > given switchTo boxes for switchers the document does not hold, when read, then they have no click() FAILED
    java.lang.IllegalArgumentException at SwitcherReaderTest.kt:312
16 tests completed, 1 failed
## only-selected: exit 1
SwitcherReaderTest > given a switchTo box read before its switcher, when read, then it carries that switcher's id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:265
SwitcherReaderTest > given the last variant selected, when the screen drops it, then the new last one is selected() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:341
SwitcherReaderTest > given an app component in the hidden variant, when read, then the screen is not sendable() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:136
SwitcherReaderTest > given a larger second variant, when read, then the largest size is its size() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:331
SwitcherReaderTest > given a node offset past its variant, when read, then the largest size holds it() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:331
SwitcherReaderTest > given switchTo and clickable on one node, when read, then the click is local() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:331
SwitcherReaderTest > given a live screen, when select is called, then it shows that variant and the content below moves() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:341
SwitcherReaderTest > given a switchTo box and a switchTo text, when read, then each has a local click with this switcher's id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:331
SwitcherReaderTest > given a nested switcher, when a click inside names the outer one, then it carries the outer id() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:331
SwitcherReaderTest > given a disabled switchTo node, when read, then it has no click() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:331
SwitcherReaderTest > given two variants of different size, when read, then both are sent and the box is the selected one's() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:331
SwitcherReaderTest > given switchTo boxes for switchers the document does not hold, when read, then they have no click() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:312
SwitcherReaderTest > given a padded switcher, when read, then its box leaves the padding out and its nodes start at its corner() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:114
SwitcherReaderTest > given initial 1, when read, then selected is 1 and the box is the second variant's() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:100
16 tests completed, 14 failed
## selected-size: exit 1
SwitcherReaderTest > given a larger second variant, when read, then the largest size is its size() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:331
SwitcherReaderTest > given a node offset past its variant, when read, then the largest size holds it() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:331
SwitcherReaderTest > given two variants of different size, when read, then both are sent and the box is the selected one's() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:331
16 tests completed, 3 failed
## no-nodes: exit 1
SwitcherReaderTest > given a node offset past its variant, when read, then the largest size holds it() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:331
16 tests completed, 1 failed
## start-zero: exit 1
SwitcherReaderTest > given initial 1, when read, then selected is 1 and the box is the second variant's() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:105
16 tests completed, 1 failed
## component-selected-only: exit 1
SwitcherReaderTest > given an app component in the hidden variant, when read, then the screen is not sendable() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:336
16 tests completed, 1 failed
## ignore-decoration: exit 1
SwitcherReaderTest > given a switcher with a background, click, semantics or scroll, when read, then it is not sendable() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:336
16 tests completed, 1 failed
## ignore-rest: exit 1
SwitcherReaderTest > given a switcher with a background, click, semantics or scroll, when read, then it is not sendable() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:336
16 tests completed, 1 failed
## no-require: exit 1
SwitcherReaderTest > given 1 or 17 variants, or a variant out of range, when composed, then it throws() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:172
16 tests completed, 1 failed
## read-once: exit 1
SwitcherReaderTest > given a live screen, when select is called, then it shows that variant and the content below moves() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:197
16 tests completed, 1 failed
## no-clamp: exit 1
SwitcherReaderTest > given the last variant selected, when the screen drops it, then the new last one is selected() FAILED
    java.lang.IndexOutOfBoundsException at SwitcherReaderTest.kt:213
16 tests completed, 1 failed
## padding-order: exit 1
SwitcherReaderTest > given a padded switcher, when read, then its box leaves the padding out and its nodes start at its corner() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:119
16 tests completed, 1 failed
```

`no-target-require` passed there (exit 0): the test read the screen, so the document's own check threw instead. The test now only composes and renders. Rerun after that (`breaks4.txt`):

```
## no-target-require: exit 1
SwitcherReaderTest > given 1 or 17 variants, or a variant out of range, when composed, then it throws() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:173
16 tests completed, 1 failed
## no-require: exit 1
SwitcherReaderTest > given 1 or 17 variants, or a variant out of range, when composed, then it throws() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:173
16 tests completed, 1 failed
```

On the final content (`breaks5.txt`). `component-direct-only` looks only at direct children, so it proves "at any depth":

```
## component-direct-only: exit 1
SwitcherReaderTest > given an app component in the hidden variant, when read, then the screen is not sendable() FAILED
    org.opentest4j.AssertionFailedError at SwitcherReaderTest.kt:348
16 tests completed, 1 failed
## no-clamp: exit 1
SwitcherReaderTest > given a variant the screen drops, when read, then no selection or switchTo click names it() FAILED
    java.lang.IndexOutOfBoundsException at SwitcherReaderTest.kt:223
16 tests completed, 1 failed
```

Table rows to breaks: only-selected, selected-size, no-nodes, start-zero, no-local and prefer-remote (emit no local click, prefer remote), nearest, ignore-disabled, component-selected-only, ignore-decoration, no-require and no-target-require, read-once. Extra: ignore-rest, padding-order, no-clamp, ids-as-read, ids-unplaced, ids-every-slot, component-direct-only.

## Commands

All Gradle runs went through `.crew/lbuild.sh` with `--console=plain`.

| Command | Exit | Log |
|---|---|---|
| `:producer:test --tests "*SwitcherReaderTest"` (red) | 1 | `red1.log`, `red2.log`, `red3.log` |
| `:producer:test :producer:detekt :contract-tests:check`, before commit 1 | 0 | `commit1.log` |
| the same, on the final commit 2 | 0 | `green4.log` |
| `build -x functionalTest --continue --configuration-cache`, on `29f59e94` | 0 | `full.log` |
| `python3 .ai/scripts/check-links.py` | 0 | 292 links, 0 broken |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | none |

One detekt run failed during work (line length and a condition that was too complex); both were fixed before commit 1. One warning seen, old and not mine: `SourceFile.fromPath` is deprecated, in `compiler-plugin` test support. It showed in the first full run; the last run had those tasks up to date and `full.log` has no warning.

## Choices and open questions

- A `switchTo` used outside its switcher's content still sends a `Local` click when the document holds that switcher. The brief says a switcher can be read before or after the clicks that name it, so I kept it. A test pins it.
- One case the brief does not name: a scope kept from before `variants` shrank could name a variant that no longer exists, and `readScreen` then threw. The token is now new for each `variants` value, so that old scope sends no click. This also holds when `variants` grows.
- If `variants` shrinks below the selected one, the last variant is selected. Without this the layout threw. `initial` out of the new range still throws.
- The live screen test uses an open test scene (`openTestScene`), not a `LiveScreen`: `LiveScreen` gives no semantics roots and it is out of scope. It checks `hasInvalidations()`, which is what wakes a live screen. The test name still says "live screen".
- The background test also covers click, disabled click, semantics and scroll, in one test. The `switchTo` range cases are in the same test as the 1 and 17 variants.
- The range 2 to 16 is now written in `producer` too, because the one in `core` is private and `core/` is out of scope.
- `select` does not check its argument. The later brief that handles `Switched` must check it against `variants`; a negative value would throw in layout.

## Self-review

Checked against section 2 of `reviewer.md`: each row of the brief's table has a test and a break; scope (only `producer/` and the named texts, plus `limitations.md`); module boundaries (no change in `core/` or `consumer/`); public types (`contract-tests:check` passed); names and structure of tests (`// Act & Assert` has a precedent in two other test files); no comments in code but API docs; one line commits; no em dash and no line over 120 in changed files; `NotSendableReason` has no `when` or mapping that needed the new entries; `findRemoteClick` has no caller at this base and only takes offered ids.

## Not covered

- Nothing ran on a phone or emulator. QA applies to the library target only.
- Not tested: right to left layout of variants of different width, two `switchTo` on one node (one of them wins), and how long the extra walk for ids takes on a very large screen. It is one pass over the tree per read.

## What slowed me down

The background time limit stopped the first break script in the middle of an edit. The 600 line cap needed a rewrite of the tests after they were done.
