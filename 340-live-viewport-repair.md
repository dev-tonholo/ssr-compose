Crew role: worker · Dispatched by: engineering-manager · Item: #340 (live viewport, slice 2), the minor findings of the review

# Goal and why

The review passed. It left one real, very unlikely fault (the server can end with the old room after a retry), one test harness that can fail or hang a build, and two sentences of a document that are not exact. Repair the four before the pull request, because a hanging build costs more later.

# Size

Small: about 60 lines. The care is in the harness, where a wrong fix hides failures.

# Skills

`build-and-verify` before the first Gradle command, `superpowers:systematic-debugging` for the harness, `rafaeltonholo-skills:kotlin-coroutines-guidance` if it is there.

# Base

Branch `crew/340-live-viewport-2`, head `fc32f67c3bb011b5e85db4a1f079eea354982fc2`. Four commits on top of `f6dd0145b34ac908badcb614fd9ec5dd64b14887`, which holds other pull requests that are not on `main` yet. Your work branch: `crew/340-live-viewport-repair`, made from it. Do not push to the base branch. Do not rebase on `main`, and do not change a commit below `f6dd0145`.

# Read first

The review: `git fetch origin crew/report-340-live-viewport-review`, then `git show FETCH_HEAD:cloud-report.md`. The findings "Minor 1", "Minor 2", "Nit 1" and "Nit 2".

# What to do

1. `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSession.kt`, `onAccepted`. The reports are encoded in `withContext(context = decodingContext)`. A `ViewportChanged` is taken from the queue, which records its room as told, and then leaves the main thread. A retry in that moment sends its `OpenScreen` first, and the old room arrives after it. Encode a `ViewportChanged` where it was taken, on the main thread, and send it at once. It is a few bytes. The other reports stay on the decoding context, because they can be large.
   Test, in the class that holds the other viewport session tests: `HeldDispatcher` as the decoding context, room 200, a mismatch, room 500, a retry, then release. The review saw `OpenScreen(400x800)`, `ScreenApplied(1, true)`, `OpenScreen(300x500)`, `ViewportChanged(300x200)`. After the repair no `ViewportChanged` with the old room follows the second `OpenScreen`.
   Check that nothing between `viewport.take()` and `connection.send` suspends now, and say so in the report with the lines.
2. `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/ViewportScreenUnderTest.kt`, `runControlledScene`. When the scene ends while the session still has work on `Dispatchers.Default`, that thread reads `Dispatchers.Main` while the test thread is in `resetMain()`, and `TestMainDispatcher` throws "Dispatchers.Main is used concurrently with setting it". The `setMain` call also sits outside the `try`, so a throw there can leave the test dispatcher in place and the next test that uses the real main thread waits for ever.
   Find the smallest change that takes the cause away. Two ideas from the review: one main dispatcher for the whole test JVM that forwards to the current one, or waiting for the session's work before `resetMain`. Choose after you read how `Dispatchers.Main` is used by the other tests of the module (`runScene`, `git grep -n "Dispatchers.Main" consumer/src`). Do not catch or ignore the exception, do not add a sleep, and do not make a test pass when its session failed.
   Proof: a test or a probe that shows the fault before the change. The review got it in run 29 of 40 with "break 3" of the first worker, so build a direct one instead: hold a worker of `Dispatchers.Default` that resumes into `Dispatchers.Main` while another thread sets and resets it in a loop. Show it fails before, and does not after. Keep it as a test only when it is fast and never fails by chance.
3. `docs/limitations.md`, "Viewport": "An open screen whose space becomes empty sends nothing until it has space again." A room that settled before the space became empty, and waited behind another message, still leaves. Say it exactly in plain words, in one or two sentences.
4. `docs/limitations.md`, "Fixed consumer batching" says that measurement reports go out at up to 20 messages per second. The 20 now include `ViewportChanged`. Say so.

# Commits

- Item 2 is a new commit, the first of the branch, before `be9ff660`: `test(consumer): keep the test main dispatcher safe from late session work`. Change the title if your fix is something else.
- Items 1, 3 and 4 are folded into `feat(consumer): send the new room of an open screen once it settles`, or into the commit of the branch that brought the sentence.
- The other commits keep their titles and order. Each commit builds and passes the gate below alone. One line messages, no trailer, author and committer as `common.md` says.

# Commands

On each commit: `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest --continue`.

On the head:
- `./gradlew :consumer:jvmTest --tests '*Viewport*' --tests '*LiveRoom*' --rerun`, 20 times, 0 failures and 0 hangs.
- The whole `:consumer:jvmTest --rerun` 5 times, because the harness is shared.
- `python3 .ai/scripts/check-links.py`.

# Done

- The test of item 1 red before the repair, with the order of the messages, and red again when the encode goes back to the decoding context.
- The proof of item 2 red before and green after.
- The two sentences, quoted in the report.

# What could go stale

`git grep -n "decodingContext" consumer/src/commonMain` for KDoc that says where reports are encoded. `git grep -n "20 messages" docs specs consumer/src` for other texts of the limit.

# Out of scope

The producer, `core`, `tasks.md`, device checks, `f6dd0145` and what is below it, and the cases that the review marks as not probed.

# When stuck

If item 2 has no small fix, stop at what you know, do the other three, and describe the choices in the report.

# Report

`crew/report-340-live-viewport-repair`, file `cloud-report.md`, as `common.md` says: the new head, the commits, one part per item with its proof, commands with exit codes, and anything you noticed and left alone.
