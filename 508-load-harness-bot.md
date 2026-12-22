Crew role: worker · Dispatched by: engineering-manager · Item: #386 (T129, load test), pull request #508, three comments of the review bot

# Goal and why

The load test is the only proof that one server holds 10,000 open screens (SC-011). The review bot found three places in its first part where a number or a check is looser than it says. I read all three against the code and they are right. Repair them, each with a test that fails today.

# Size

Small: about 60 lines in four files of `producer/src/loadTest` and their tests. No library code changes.

# Skills

`build-and-verify` before the first Gradle command, `superpowers:test-driven-development` if it is there.

# Base

Branch `test/386/load-harness`, head `1b11442801e0c455c12d5df4b2cf046426bf2133`: three commits on top of `main` at `8cc24efb`. Your work branch: `crew/508-load-harness-bot`, made from it. Do not push to `test/386/load-harness` or `test/386/load-run`.

All paths below are under `producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/`.

# What to do

1. `MemoryStages.kt`, `projection`. The heap that the process already uses at the base is added when the heap size is computed (`withHeadroom(heapKb = base.heapUsedKb + heapSessions * slope.heapKb)`), and it is not taken away when the number of sessions is computed. So the suggested run eats into the reserve. Take it away with the same headroom:

   ```kotlin
   val baseKb = base.residentKb - base.heapCommittedKb + withHeadroom(heapKb = base.heapUsedKb)
   val forSessionsKb = hostAvailableKb + base.residentKb - reserveKb - baseKb
   ```

   In `MemoryStagesTest`, the test "given measured stages, when projected" has base heap 100,000 KB, cost per session 850 KB of heap and 1,000 KB native, and 2,000,000 KB left for sessions before this change. After it, 2,000,000 - 117,647 = 1,882,353 KB are left, so 941 sessions fit at 2,000 KB each, and the heap for them is (100,000 + 941 x 850) / 0.85 / 1024, rounded up. Work the number out yourself and write it in the test. Add a test, or an assertion in that one, that the suggested run fits: heap in KB, plus the native memory of the base, plus the native cost of the sessions, is not more than what the host had less the reserve. The heap is rounded up to a whole MB, so allow for at most 1 MB there and say so in the name of the value.
2. `StopRule.kt`, `wouldOverfillHeap`. Before the first stage `stages.latest` is null and the rule says there is room, also when the heap is past 85% already. Use the base reading until there is a stage. Before the first stage the cost of one session is not known, so only the base counts then. Do not call `slope()` without a stage, it throws. Test: base 260,000 KB live, heap 300,000 KB, no stage yet, the machine has room, no swap: the reason is `StopReason.Heap`. Add the other side too: base 100,000 KB on the same heap gives no reason.
   The bot also asks for a limit on the size of the first stage. Do not add one: the stage size is an argument of the person who runs it, and a heap that runs out ends the JVM with an error.
3. `LoadClient.kt`, `wrongRow`. Each row after the first has two texts of its own session, `Row 7 of screen 3` and `Value 28`. The client checks only the first kind. Check both. Keep the counter text of the first row (`Count 0`) out of the check, because it is shared by all sessions and changes. Put the expected texts beside the screen in `LoadScreens.kt`, so that the screen and the check use the same functions, for example `valueText(row, number)` and `ownTexts(number)`. Text of the problem: "got a text that is not its own: '...'" and "got 98 texts of its own, not 99".
   Test: take a real screen of session 3 as the test "given a screen with another session's number" does, replace one `Value` text with the one of another session, send it to a client of session 3, and see the problem that names that text. Decode and encode with `MessageCodec` as the client does. If changing one text in the document needs more than a small helper, build a small `ProducerMessage.Screen` by hand instead.
   The empty screen has no text of its own: `ownTexts` is empty for it, and any text but the counter is a stranger.

# Commits

Keep the three commits and their titles, in the same order. Fold repair 3 into `test(producer): add the fake app of the load test`, and repairs 1 and 2 into `test(producer): read the memory of the load test in stages`. A test goes with the code it covers. Each commit builds and passes `:producer:check` alone. One line messages, no trailer, author and committer as `common.md` says.

# Proof

- Each new or changed test red before the repair, with its message.
- Each new test red again under its own break: leave the base heap in the budget, return no reason before the first stage, and check only the `Row` texts.
- `./gradlew :producer:loadHarnessTest --rerun` 10 times on the head, 0 failures.
- `./gradlew :producer:check` on each of the three commits, one by one.
- `git merge-tree --write-tree crew/508-load-harness-bot origin/test/386/load-run`: name the files that conflict, if any. The second part of the load test sits on this branch and I will move it. Do not move it yourself.

# Commands

Those above, and `python3 .ai/scripts/check-links.py`. The full `./gradlew build` is not needed, no code outside this source set changes.

# What could go stale

`grep -rn "wrongRow\|ROW_TEXT_START\|projection(" producer/src` shows every caller. `LoadRun.kt` exists only on `test/386/load-run`, and it calls `projection` with the same arguments, so do not change its signature.

# Out of scope

Everything on `test/386/load-run`, answering the bot, documents.

# When stuck

Write what you know in the report, with the exact error, and push it.

# Report

`crew/report-508-load-harness-bot`, file `cloud-report.md`, as `common.md` says: the new head, the commits, one line per repair with its test, the red messages, commands with exit codes, the conflicts of the merge check and anything you noticed and left alone.
