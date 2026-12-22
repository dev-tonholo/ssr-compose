Crew role: worker · Dispatched by: engineering-manager · Item: #372, pull request #498, four points of a review bot and a build of each commit

# Goal and why

The benchmark app and its script are almost ready to merge. A review bot left four small points. Two of them change a figure or lose a result, one is a missing note, and one is answered with a reason and no change. The commits were also changed after their last build, so each one must be built.

# Size

Small, under 60 changed lines, plus four builds.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `test/372/benchmark-peaks`, commit `29cd3c2b` (`git fetch origin test/372/benchmark-peaks`), four commits on `925cd124`: `1c172394` record the native and process memory peaks in the benchmark app, `1cff4591` time the first screen from the start of the connection, `14754298` keep the screen on during a benchmark run, `29cd3c2b` pass a network delay on and print the new figures in the matrix. Your branch: `crew/498-last-points`.

Each repair is a commit with the message `fixup! <the full subject of the commit it repairs>` (`git commit --fixup=<sha>`), and is not folded.

# What to do

1. `samples/app/src/bench/kotlin/dev/tonholo/ssrcompose/samples/app/harness/TickLatencies.kt`, repairs the commit that wrote these lines (`git log -L` tells which, probably `1c172394`). A tick that was drawn before `reset()` and is drawn again after it is no new tick. When each tick is kept, `onDrawn` stores it again, with a latency that holds the time since the phase before, and counts it. When ticks are only counted, it does not. Make both the same: a tick equal to the latest one is neither stored nor counted. Test first in `TickLatenciesTest`, for both modes: given a tick drawn before the reset, when it is drawn again after it, then it is not counted and has no latency.
2. `samples/scripts/run-update-matrix.sh`, header, the line that starts `# SC-018:`. The server has no `rows-16` screen yet, so that command waits for a first draw that never comes. Add a comment line after it: `# The server does not register rows-16 yet, so add that screen before this run.` Repairs `29cd3c2b`.
3. The same file, last line of `run_still_phase`. When the small file with the server's CPU time cannot be written, the function fails and `run_once` deletes the still record that was already copied. Make the write optional: on failure it prints `Could not save the server CPU of <label>` to stderr and the function succeeds. Repairs `29cd3c2b`.
4. No change for the first swipe in `scripted_swipes`. It must end while the phase is `scroll`, on purpose: a phase that is over before the first swipe ends has no scrolling in it, and its row is dropped. Check that this is what the code does, and say it in the report.

# Commands

- `bash -n samples/scripts/run-update-matrix.sh` and `shellcheck samples/scripts/run-update-matrix.sh`, if shellcheck is there
- `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench`, on each of the four commits with its repairs folded in, in a throwaway worktree (`GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 925cd124`). Say which test task runs `TickLatenciesTest` and that it ran.
- `git range-diff 925cd124..29cd3c2b 925cd124..<folded head>`

If Maven Central answers 429, wait two minutes and run the same command again. The full check of the common rules is not needed: nothing outside `samples/` changes.

# Done

Both tests of point 1 were red first, the four folded commits build, and the added plus removed lines of the pull request stay under 1,200 (they are 1,122).

# What could go stale

`samples/README.md` or another text that describes the tick figures: `git grep -n "latencies" samples docs specs -- '*.md'`.

# Out of scope

A run on a phone, the phases of the script, the memory figures.

# When stuck

If `assembleCurrentBench` cannot run on this machine, say why, and run the rest.
