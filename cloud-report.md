# #387 part 1: read and run remote clicks

DONE. Branch `feat/387/read-remote-clicks`, base `fb75ea90`, last code commit `dd0199e9`. Not pushed.

## Commits

- `b55bbfd6` feat(producer): send the click of a clickable node as a remote click
- `dd0199e9` feat(producer): run a remote click in a snapshot

Both show `G` for `%G?`, have one line and no trailer. I amended the second one (my own, unpushed) as the tests and texts were finished.

## What I did

- `reader/ClickReading.kt`: `clickAction()` holds the whole rule (has `OnClick`, not `Disabled`). The reader and the finder both use it. `readClick()` builds `Click.Remote` with the ID `c<semantics id>`.
- `reader/ScreenReader.kt`: boxes and texts get the click; the KDoc no longer says clicks are not sent. `Role.toNodeRole()` is internal.
- `action/RemoteClicks.kt`: `findRemoteClick` (checks `offered`, walks placed nodes with an explicit stack) and `runInSnapshot`.
- `action/ActionRun.kt`: the sealed result type.
- Tests: new `ClickReadingTest` and `RemoteClicksTest`; updated `ScreenReaderTest`, `ExampleOneReaderTest`, `withoutIds`.
- Texts: `producer-api.md`, `messages.md` (both lines), `research.md` R10a, `docs/limitations.md`, R20 design (the `ExampleOneReaderTest` sentence).

A scroll node with a click sends no click, since `Scroll` has no field for it. The screen is still sent.

## Where this differs from the brief

- `ActionRun` is in its own file. detekt refused it inside `RemoteClicks.kt` (`MatchingDeclarationName`).
- The conflict test is named "given a state written elsewhere while a click runs, when it ends, then the run fails and names it", to fit the line limit.
- The newest-lambda test uses `semantics { onClick { } }`, not `clickable`. With `clickable` the cached-lambda break stayed green, because its semantics action always forwards to the newest lambda. I saw that green run; its log was overwritten by the rerun.
- `docs/limitations.md` (a click on a node that also scrolls) and the R20 sentence were not in your list. Documentation rule 8 asks for the first. The second had become false.
- Three tests are outside the table: clickable scroll still sent, cancellation thrown again, disabled after it was offered.
- The R10a text is in the second commit, where its test lands.
- About 500 changed lines, against 400 in the brief.

## Red runs

Logs are in `.crew-out/` in the workspace. Every failure below is `org.opentest4j.AssertionFailedError`.

`red1.log`, reader tests before any code (exit 1, `28 tests completed, 6 failed`):

```
ClickReadingTest > given a clickable box with a label and a role, when read, then it has a remote click with both() FAILED  (ClickReadingTest.kt:50)
ClickReadingTest > given two clickable boxes, when read, then their action ids differ() FAILED  (ClickReadingTest.kt:146)
ClickReadingTest > given a clickable text, when read, then the text has a remote click() FAILED  (ClickReadingTest.kt:71)
ClickReadingTest > given a clickable box, when state changes and it is read again, then its action id stays() FAILED  (ClickReadingTest.kt:146)
ExampleOneReaderTest > given R20 example 1 as foundation code, when read, then it gives example 1's nodes() FAILED  (ExampleOneReaderTest.kt:103)
ScreenReaderTest > given a padded clickable box, when read, then it is a box at its click area with its click() FAILED  (ScreenReaderTest.kt:595)
```

`red2.log`, reader without the `Disabled` rule (exit 1, `28 tests completed, 1 failed`):

```
ClickReadingTest > given a disabled clickable box, when read, then it has no click() FAILED  (ClickReadingTest.kt:87)
```

`red3.log`, runner against a stub that finds nothing and returns `Ran` (exit 1, `8 tests completed, 5 failed`): newest lambda, offered click, writes and throws, written elsewhere, cancelled.

`red4.log`, naive runner with no `offered`, placed or `Disabled` check and no snapshot (exit 1, `8 tests completed, 6 failed`): not offered, left the screen, writes and throws, written elsewhere, became disabled, cancelled.

The clickable-scroll test was never red before the code; only its break shows that it guards. The newest-lambda test in its final shape was red under the cache break only.

## Breaks

Each was applied, run and undone. All exit 1.

| Break | Log | Test that failed, assertion |
|---|---|---|
| no click in `readBoxIn` | `break-box.log` | box with label and role: `assertIs<Click.Remote>(box.click)` (also the two ID tests) |
| no click in `readTextIn` | `break-text.log` | clickable text: `assertIs<Click.Remote>(text.click)` |
| ignore `Disabled` | `red2.log` | disabled box: `assertNull(box.click)` |
| constant ID | `break-constant.log` | two boxes: `assertNotEquals(first, second)` |
| ID from a rising counter | `break-counter.log` | ID stays: `assertEquals(before.remoteAction(), after.remoteAction())` |
| refuse a clickable scroll | `break-scroll.log` | clickable scroll: fails in `documentOf` |
| no `apply()` | `break-noapply.log` | offered click: `assertEquals("Tapped 1", text.text)`; also written elsewhere |
| `call()` with no snapshot | `break-nosnapshot.log` | writes and throws: `assertFalse(scene.hasInvalidations())`; also written elsewhere and cancelled |
| no `.check()` | `break-nocheck.log` | written elsewhere: `assertIs<SnapshotApplyConflictException>` |
| keep the first lambda found (map) | `break-cache.log` | newest lambda: `assertEquals(listOf(2), ran)` |
| ignore `offered` | `break-offered.log` | not offered: `assertNull(call)` |
| walk unplaced nodes | `break-unplaced.log` | left the screen: `assertNull(call)` |
| no rethrow of `CancellationException` | `break-nocancel.log` | cancelled: `assertFailsWith<CancellationException>` |

The `RemoteClicksTest` breaks ran before a last cleanup that swapped a local helper for `withRenderedScene`. The tests passed after it; I did not run the breaks again. The disabled-after-offered test has its red run in `red4.log` and no separate break.

## Commands

Run through `.crew/lbuild.sh` on the Linux machine, with `--console=plain`.

| Command | Exit | Log |
|---|---|---|
| `:producer:test :producer:detekt` before commit 1 | 0 | `commit1.log` |
| `:producer:test :producer:detekt`, first try for commit 2 (detekt: 3 findings, fixed) | 1 | `green2.log` |
| `:producer:test :producer:detekt` on the final code | 0 | `green5.log` |
| `build -x functionalTest --continue --configuration-cache` on `dd0199e9` | 0 | `full4.log` |
| `python3 .ai/scripts/check-links.py` | 0 | 292 links, 0 broken |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | |

The producer test results hold 814 tests, 0 failures, 0 errors, 0 skipped. `full4.log` was mostly up to date after the earlier full runs (`full.log` took 3 minutes); the only later changes were two producer files, already tested in `green5`, and docs. One compiler warning, old and unrelated: `compiler-plugin/.../CompileTestSupport.kt:85` uses a deprecated `fromPath`.

## Skipped and not checked

- No phone or emulator run, as told. Nothing in the app changes visibly yet.
- `functionalTest` is excluded by the brief's command.
- A `clickable` modifier that ends up on an app component's own node would send no click, since `Component` has none. I read that in `readComponentIn`; I did not test it.
- A click on a node that leaves the screen while its lambda runs was not looked at. The next brief connects the runner to `Trigger`.

## Noticed, not changed

- The KDoc of `ActionId` in `core` says it names a callback of a placed component. It now also names a click on a server node.
- `tasks.md` (T122, T129) and R20 slice 3 still say the reader leaves the click out. They describe what those tasks do, and T126 stays unticked.
- Two nits: `ActionId(...)` is called without the argument name, as the brief writes it; the `docs/limitations.md` line describes the reader but sits in the runner commit.

## Open questions

- A node with a click that also scrolls sends no click. Is that fine until `Scroll` gets a field, or should an issue be opened? I kept it silent, as the brief says, and wrote the limit down.

## What slowed me down

`timeout` does not exist on macOS (one call, exit 127). My first break script could not undo one break by text replace; I restored that file with `git restore` and fixed the script.
