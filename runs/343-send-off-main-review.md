# Review of 343-send-off-main

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs perf/343/send-off-main:refs/remotes/origin/perf/343/send-off-main crew/report-343-send-off-main:refs/remotes/origin/crew/report-343-send-off-main`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly.
3. The five values your task needs:
   - item brief: `343-send-off-main.md`
   - work branch: `perf/343/send-off-main`
   - head: 419fde6adc5dd3d73d7f5acbcadb0f3f56992378
   - base: fb75ea90 on `main`
   - review name: `343-send-off-main-review`, so your report branch is `crew/report-343-send-off-main-review`

If Maven Central answers with 403 or 429, wait a minute and try again, or use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# Look at these points first

1. The order of the messages is part of the contract (rules 3f, 13 and 14 in `specs/001-consumer-catalog-bridge/contracts/messages.md`). Write a throwaway test that runs a real `ConsumerSession` with `Dispatchers.Default` for decoding, a main dispatcher with one thread and a connection with random waits in `send`, does random things (sizes, acknowledgements, retries, a new room, a device change, a font change, a problem) and compares the order on the wire with the order on `main`. Run it 1,000 times.
2. Can a message be lost, sent twice, or left for good, when the connection fails or cancels a send, when the conversation ends while messages wait, when the user retries at that moment, and when the session is cancelled? The producer waits for each acknowledgement, so a lost one stops the screen.
3. What is touched off the main thread now? Each field that `ReportQueue`, `QueueProgress`, `SessionDocuments` and `HandledFrames` read or write there must be safe.
4. Is the next frame still taken only after the acknowledgement of a frame that was not shown has left, as before?
5. The bench app's counter: can a read lose a frame or see one without its bytes?
6. Is there anything in the difference that the item does not need?
