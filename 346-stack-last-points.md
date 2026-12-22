Crew role: worker · Dispatched by: engineering-manager · Item: #346, the pull requests #518 and #519, the last points before the merge

# Goal and why

The code of the stack passed its second review. What is left are two texts that promise more than the code gives, and a device test that can only pass on a phone with a whole density. The owner merges the stack after this.

# Size

Small: one test, four documents and one skill. Under 60 changed lines.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you touch rule 3f.

# Base

Branch `crew/346-stack-bots`, at the commit your prompt names. It holds the stack and `fixup!` commits that are not folded. Your branch: `crew/346-stack-last-points`, from that commit.

Each repair is a commit with the message `fixup! <the full subject of the commit it repairs>`. This is the one exception to the Conventional Commit rule. Do not fold them. The commits you repair:

| Subject | Pull request |
|---|---|
| fix(consumer): drop the sizes of a held document measured before a state write | #517 |
| perf(consumer): measure and decide on a pending document when it arrives | #518 |
| test(consumer): measure a held document on a device while its parent is hidden | #519 |

A sentence is repaired in the commit that wrote it. Find that commit with `git log -S"<words of the sentence>" 9aaa610a..HEAD -- <file>`.

# What to do

1. `consumer/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/consumer/HiddenHostDeviceTest.kt`: `grownCard()` expects exactly 100 by 60 dp. Compose rounds a size to whole pixels, and the report turns those pixels into dp again. At a density of 2.625 a right measurement is 100.19 by 60.19 dp, and both tests fail. Convert both expected sizes with the density of the rule, as `wholePixels` in `ConfirmedShowDeviceTest.kt` of the same folder does. When both tests need the same function, put it once in the shared test folder `testing`, and use it in both.
2. The wait for effects is a chance, not a promise. The consumer gives the thread away eight times. An effect that hands its value to another thread can finish after that, even with one handoff. On Android the same holds for a value that goes through `Dispatchers.Main`: effects run on `AndroidUiDispatcher`, which empties its own queue in one message of the main thread, and `Dispatchers.Main` posts a new message behind it. `Dispatchers.Main.immediate` does not. This was read in the bytecode and shown with a test dispatcher on the desktop, not on a phone, so say so where you give the reason.
   - `contracts/messages.md`, rule 3f. Old: `It then lets the effects those app components started run, each up to its first wait, or up to a fixed number of handoffs from coroutine to coroutine.` New: `It then gives the effects those app components started a chance to run. On their own thread each gets to its first wait, or through a fixed number of handoffs from coroutine to coroutine. Work that an effect hands to another thread can finish later.`
   - `design/R20-measuring-on-arrival.md`: after the sentences about the eight `yield()` calls and what takes how many handoffs, say that only handoffs on the dispatcher of the effects count, with the two cases above.
   - `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md` and `.ai/skills/system-architecture/SKILL.md`: the sentences that say "up to seven handoffs from coroutine to coroutine" get `on the same thread`. After the skill changes, run `python3 .ai/scripts/sync-agents.py`.
   - `docs/limitations.md`, "App components that change their own size". Old: `have waited for something, such as a frame, a delay or a network answer, or have passed the value through more than seven coroutines in a row`. New: `have waited for something, such as a frame, a delay, a network answer or work on another thread, or have handed the value from coroutine to coroutine more than seven times`.
3. Which writes count. Rule 3f says that the consumer saw no app component write Compose state. In truth every write in the app counts, apart from the consumer's own, since the consumer cannot tell whose state it is.
   - Rule 3f. Old: `and the consumer saw no app component write Compose state since the measurement began.` New: `and the consumer saw no write of Compose state that can come from one of them since the measurement began.` The sub-point that starts `A size measured off screen before the consumer saw a component write Compose state` gets the same meaning: `before the consumer saw such a write`.
   - `design/R20-measuring-on-arrival.md`, where it lists what hears the writes: `Every write in the app counts, apart from the consumer's own, because the consumer cannot tell which component a state belongs to. So a list or a clock elsewhere in the app that writes state in that moment makes the document wait one frame, and its sizes are measured once more. The sizes stay right.`
   - ADR 0039, the sentence with `no component was seen writing Compose state meanwhile`: make it agree.
4. Read rule 3f once from start to end after your changes, and the design note too. Each fact stands there once. If two sentences say the same, keep the clearer one.

# Proof

For point 1: `./gradlew :consumer:compileAndroidDeviceTest`, and a small throwaway desktop check that shows what `wholePixels` gives for 100 and 60 dp at the densities 2.625 and 3. Nothing runs on a phone here. Say so.

# Commands

- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`
- `./gradlew :consumer:compileAndroidDeviceTest :consumer:detekt --configuration-cache`
- In a throwaway worktree: `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash f5af05a9fcd2b8c50247b6551729b00bd8afce7f`. It must apply, and its last tree must equal your head. List the added plus removed lines of the commits of each pull request: #511 the first two, #517 the next three, #518 the next one, #519 the rest. Each pull request must stay at 1,200 or less.
- On each folded commit that your repairs changed: `./gradlew :consumer:jvmTest :consumer:detekt :contract-tests:jvmTest --configuration-cache --continue`

If Maven Central answers 429, wait two minutes and run the same command again. The full check of the common rules is not needed when only the device test and documents changed.

# Done

The texts agree with each other and with the code, the device test compiles and takes its expected sizes from the density, and the folded stack has the tree of your head.

# What could go stale

`git grep -nE "seven handoffs|first wait|write Compose state|writing Compose state" -- docs specs .ai consumer` must show no sentence with the old meaning.

# Out of scope

The code of the consumer, the number of turns, the other tests, a change of what counts as a write. Another run studies that last one.

# When stuck

If #518 goes over 1,200 lines, shorten your own sentences first. If it is still over, report which lines could move to #519 and do not move them.
