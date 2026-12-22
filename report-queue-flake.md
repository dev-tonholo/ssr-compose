Crew role: worker · Dispatched by: engineering-manager · Item: #35, a producer test that fails now and then

# Goal and why

One producer test fails in about a third of its runs, on `main` too. It costs every delivery a rerun, and nobody knows yet whether the test is wrong or the producer sends a frame it should not send. Find the cause first. Then repair the side that is wrong.

# Size

Medium: the search is the larger part, the change should be small.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you change `LiveScreen` or judge what a frame may hold.

# Base

`main` at `9aaa610acb795737d6fe3f8f685c1998ca2d1c37`. Your branch: `crew/report-queue-flake`.

# Facts

- The test: `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/LiveScreenReportQueueTest.kt`, "given a held scene thread, when unknown-id reports force compaction, then observer fires per call". It sends 31 reports of 10,000 measurements each, all for components the screen does not have, runs the test clock until nothing is left to do, and counts 31 calls of the observer.
- How it fails: Turbine says `Unconsumed events found`, with one more item than the test read. So `screen.frames()` gave a second frame, although no report changed anything the screen shows.
- How often: 29 of 100 runs of the class in one JVM on an older `main`; 4 of 8 runs with the filter `--tests '*FrameNumbering*' --tests '*LiveScreen*' --tests '*ProducerSession*'` and `--rerun`. The class alone in a fresh JVM passed 6 of 6. It passes in most full builds.
- The helper `testLiveScreen` (`producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/testing/`) runs the scene and the snapshot notifier on the test's own scheduler, but takes its frame time from `FrameTimeSource.Monotonic`, which is the real clock, and Compose snapshot state is shared by the whole JVM.
- The producer sends a new frame only when the document it reads differs from the last one, or when a rule of `specs/001-consumer-catalog-bridge/contracts/messages.md` (3b, 3f, 14) asks for it.

# What to do

1. Reproduce it in a loop inside one JVM, with a throwaway test. Print the first and the second frame when it fails, and the exact field in which they differ. If they are equal, find which rule sent the second one.
2. Find where that difference comes from, down to the line. Ideas to check, none of them proven: a write of Compose state by another test's scene that is still open; a real clock in the 31st report, which is over the limit of 30 for each second; a report of a component that is not in the document and still starts a new measuring round; the order of the notifier and the scene on one scheduler.
3. Decide with that proof. If a real producer could send this extra frame to a device, repair the producer, and write a test that fails each time without the repair. If only the test's setup causes it, repair the setup, not the assertion. Do not cancel the unread events, do not add a retry, and do not weaken the check that no other frame arrives, unless a rule of `messages.md` says that the second frame is right. Then the test reads that frame and says why it comes.
4. Look for other tests that use the same setup and have the same weakness. Repair them in a commit of their own when the change is the same one line, and only list them otherwise.

# Proof

- The loop: at least 200 runs of the class in one JVM with 0 failures after the change, and the number of failures in the same loop before it.
- The filter above with `--rerun`, 8 times, 0 failures.
- For a repair in the producer: the red output of the new test, and the break that turns it red again.

Take the loop out before the last commit.

# Commands

- `./gradlew :producer:test --tests '*LiveScreenReportQueueTest' --rerun`
- `./gradlew :producer:check :contract-tests:check` on each commit
- The full check of the common rules, once

If Maven Central answers 429, wait two minutes and run the same command again.

# Done

The cause is named with its line and a printed proof, the loop is clean, each commit builds, and the report says in one sentence whether a real app could ever have seen this extra frame.

# What could go stale

`messages.md` rules 3b, 5a and 14, and the KDoc of what you change. Search for the words of the rule you touch.

# Out of scope

The fonts of a session, the size of a screen, the consumer, the limits themselves (30 messages each second, 10,000 measurements).

# When stuck

If you cannot reproduce it in 300 runs in one JVM, report what you tried and stop. If the cause is in Compose itself, show the source and the smallest case, and report before you work around it.
