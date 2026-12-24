# 384-send-switched

DONE. Branch `feat/384/send-switched`, base 4c5e71ee. Nothing pushed.

## Commits

- `590354c8d refactor(consumer): collect the switcher ids while a document is reconciled`
- `5f7d8365b feat(consumer): send the variant the user switched to`

Both are signed (`%G?` is G).

## What changed

- `AppliedDocument.switcherIds`, filled in `indexNodes`, so no extra walk and nothing on the main thread.
- New `PendingSwitches`: holds the one `SwitcherChoices`, an ordered map of waiting choices and a conflated wake-up. It also has `ConsumerSession.switched`.
- `ConsumerSession`: one field `switches`, one loop, `switches.clear()` at the start of `openScreen()`.
- `SessionDocuments`: prunes in `replace` (shown documents) and `confirm`, never in `holdAside`.
- `SsrScreen`: `ScreenReports` carries the choices and the callback, both provided around `DrawnDocument`.
- `contracts/messages.md`: the `Switched` row, the `click` paragraph and the `Switcher` paragraph.

## Commands

| Command (through `lbuild.sh`, from the worktree root) | Exit | Log in `.crew-out/` |
|---|---|---|
| `:consumer:jvmTest --tests '*ConsumerSessionSwitchTest'` on stubs (red) | 1 | `red-session.log` |
| `:consumer:jvmTest --tests '*SsrScreenSwitcherTest'` before the wiring (red) | 1 | `red-screen.log` |
| `:consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :consumer:compileAndroidDeviceTest` on commit 1 alone | 0 | `gate-commit1.log` |
| the same on the content of commit 2 | 0 | `green-consumer.log` |
| `build -x functionalTest --continue --configuration-cache` on 5f7d8365b | 0 | `full-build.log` |
| `python3 .ai/scripts/check-links.py` | 0 | 292 links, 0 broken |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | |
| `git diff --check 4c5e71ee..HEAD` | 0 | |

An earlier run of both gates exited 1 on detekt `MaxLineLength` in `SsrScreenSwitcherTest.kt`. It was fixed and the commit amended. The results above are from 5f7d8365b.

The consumer runs show compiler warnings only in files this work does not touch (`ComposeDeviceValues.kt`, `SsrScreenLiveRoomTest.kt`, `DesktopSsrScreen.kt`). No recomposition count test failed.

## Red output

Session tests on stubs, `13 tests completed, 9 failed`, each with `java.lang.AssertionError` except the 100 switchers one in the first run (a duplicate node id in the test, fixed; the second run failed on the assertion):

```
given a choice, when a confirmed document lacks the switcher, then it is forgotten        :164
given a choice, when the app is introduced again, then the new screen shows its own selected  :99
given a choice, when a shown document no longer has the switcher, then it is forgotten    :151
given a waiting choice, when a problem replaces the screen, then it is still sent         :223
given a shown switcher, when a variant is chosen, then Switched is sent                   :38
given a waiting choice, when a shown document no longer has the switcher, then it is not sent :205
given a waiting choice, when retried in the same conversation, then only the new screen counts :129
given a stuck send, when one switcher changes twice, then the last value is sent after it :50
given a stuck send, when 100 switchers change, then all 100 are sent                      :69
```

The other four passed on the stubs, because they check that something is not sent or not dropped. Each fails under a break below: 04, 05 and 13, 10, and 15.

Screen tests before the wiring, `2 tests completed, 2 failed`: `SsrScreenSwitcherTest.kt:69` and `:92`, both `AssertionError`.

## Breaks

Each was applied, run on the two new test classes, and reversed. `git diff` showed nothing of the break afterwards.

| Break | Failed assertion |
|---|---|
| 01 the loop is not started | `Switched is sent` :38, both stuck send tests, the screen tap test :69 and 3 more |
| 02 keep the first waiting value | `changes twice` :50. It passed at first, because the test chose the same variant first and last. Test fixed, then it failed |
| 03 drop over 32 waiting | `100 switchers` :69 |
| 04 no state check | `screen with a problem` :86 |
| 05 never clear | `introduced again` :99 and :113, `retried` :129 |
| 06 clear only in `onAccepted()` | `retried in the same conversation` :129 |
| 07 never prune | :151, :164, :205 |
| 08 no prune on replace | :151, :205 |
| 09 no prune on confirm | :164 |
| 10 prune on a pending document | `pending document lacks the switcher` :179 |
| 11 choices not provided | screen tests :69 and :92 |
| 12 `LocalSwitched` not provided | screen tap test :69 |
| 13 prune keeps the waiting ones | :113, :129, :205 |
| 14 remove from the map after the send | `changes twice` :50 (run again after the test fix) |
| 15 ids of the selected variants only | `hidden variant ... is kept` :192 |
| 16 a shown revision prunes every choice | screen test `revision selects the old one` :95, `hidden variant ... is kept` |

The second screen test first ignored whether revision 2 had arrived, so it could pass without it. The marker is now part of the assertion, and break 16 proves it.

## Self-review

Checked: the diff against the brief and both messages; `!!`, wildcard and qualified names, em dashes, comments; no new dependency; map writes only on the main thread; no iterator held across a send; a wake-up with an empty map just waits again; cancellation is handled by the existing `launchSending`; the waiting map is bounded by the switchers of the shown document; the public API is unchanged (all new types are internal); texts that said the consumer does not send `Switched`.

Device tests in `consumer/src/androidDeviceTest`: they compile, and a search found no expectation that this change makes false. `DocumentSwitcherTest` draws without choices. None of them was run.

## Behaviour to know

- On a retry, a `Switched` already handed to the sender still leaves, before `OpenScreen`. Only the choices that still wait are dropped. The retry test expects this.
- A retry that the producer answers first skips `openScreen()`, so nothing is cleared. This follows "each `OpenScreen` starts empty". No test covers it.
- The prune runs for every shown document, not only when the document before or after holds a switcher. There is no walk now, and with no choices the call does nothing.

## Could not rule out

- No test can show the map race that running the loop on the main context avoids.
- A tap in the frame after the state leaves `Showing` sets the choice on the device and sends nothing.

## Self-review against reviewer.md section 2 and the rules

Acceptance: each row of the brief's table and the added retry row has a test and a failing break. Scope: the two files for `switcherIds` and the second commit come from the coordinator's messages. Boundaries: consumer only, all new types internal, no wire or core change, no ADR needed. Contract text updated. Size: about 480 changed lines, most of them tests, above the 300 estimate. `ui-compose.md`: no composable parameter takes a new collection, the full build passes, and the visual check (rule 7) was not done. `architecture.md`: no dependency or arranging change. `git.md`: one line Conventional Commits, signed, no trailer.

`security.md`, rule by rule: 1 and 2 transport and encryption unchanged; 3 document checks unchanged, and a document with many switchers costs one set entry each; 4 versions unchanged; 5 the choices belong to one session; 6 action ids unchanged; 7 handshake unchanged; 8 nothing is logged; 9 no secrets; 10 no personal names.

## Skipped

- No device or emulator run.
- `tasks.md`: T127 not ticked.
- `docs/limitations.md`: not changed. Line 186 (the producer ignores `Switched`) is still true.
- `switcherIds` has no reconciler test of its own, to keep the commit free of conflicts with the drawing branch. The hidden variant session test covers it (break 15).

## Open questions, with the choice taken

1. `ConsumerSession` already had 11 functions, so one more public function fails detekt. `switched` is an extension in `PendingSwitches.kt`, and the session exposes `val switches`.
2. The switch loop runs on the main context, not in `decodingContext` as the taps loop does, because the waiting map is not thread safe. Encoding and sending still happen in `decodingContext` through `MessageSender`.
3. `PendingSwitches` holds the session's `SwitcherChoices`, so the session gets one field and both are cleared and pruned together.
4. Joining with the trigger branch: `switches.clear()` is the first line of `openScreen()`. If `taps.clear()` moves to the same place, expect a small text conflict there.
5. Choices are lost on process death (out of scope). No user can hit this until the producer sends switchers, so `limitations.md` may need the entry with T127.

## What slowed me down or went wrong

The session restart cut one run. One gate script did not split its file lists under zsh, so it ran on the whole tree; I ran it again under bash before trusting commit 1. `.crew-out/` is not ignored by git; it was never added.
