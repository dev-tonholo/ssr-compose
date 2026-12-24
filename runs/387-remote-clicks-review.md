# Review of 387-remote-clicks

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/387/remote-clicks:refs/remotes/origin/feat/387/remote-clicks`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The values your task needs:
   - item briefs: `387-read-remote-clicks.md`, `387-session-trigger.md`, `387-draw-remote-click.md`, `387-send-trigger.md`, `387-contract-test.md` and `387-ordered-inputs.md`
   - work branch: `feat/387/remote-clicks`
   - head: 32d54e647e01c141f0db31f0d2c770e3c769bef1
   - base: 637c34cb2f035e095db37d259a7d966f84a6444f, the head of pull request 557
   - review name: `387-remote-clicks-review`, so your report branch is `crew/report-387-remote-clicks-review`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. The build plugins and the TestKit home need it too.

There is no worker's report for the whole branch. Each part but the last two was reviewed alone, and the faults found are repaired. Do not look for the same small points again. Look at how the parts work together, at the last two commits, and at what a user of the library sees.

The delivery: a server screen has a node with `Modifier.clickable { ... }`. The app draws it, sends a `Trigger` on a tap, and the lambda runs on the server.

# Look at these points first

1. The order of taps and device changes: `ScreenInputQueue.kt` and its use in `LiveScreen.kt`. Write a model test with random taps, device changes, viewports, measurement reports and acknowledgements from the session side while the scene thread works and sometimes waits for an answer. Nothing may be lost except what the rules drop, a tap sees exactly the device that arrived before it, and no input waits for ever. Look at the end of `awaitWork`: is there a moment when an input arrives and nobody wakes up?
2. A tap or a setup that arrives while the lambda of an earlier tap runs, while the screen closes, while another screen opens, and after the scene stopped with an error.
3. `takes` and `offers` from two threads: the queue has no lock and uses a `MutableStateFlow` and a conflated channel. Show with a stress test that a full queue of 100 taps, a drop and a take at the same time never lose a setup or run a tap twice.
4. Measurement reports and acknowledgements that are taken in the same pass are now applied after the taps of that pass. Before, they were applied first. Which rule in `specs/001-consumer-catalog-bridge/contracts/messages.md` or in an ADR says something about it? Can a tap now act on a layout that is older than the report before it, and does that matter?
5. No test holds that a device change makes earlier measurement reports stale before later reports are applied. Write one that fails when the reports are applied before the setups, or say why the order cannot matter.
6. A lambda that throws, that blocks for long, that opens another screen, that writes state read by the node it sits on, and that runs when the node is gone. What do the app, the server's log and the other screens see?
7. On the consumer: a tap on a node under another clickable node, a tap while the next screen is being shown, two quick taps, a tap with a keyboard or a screen reader, and a node that also scrolls. For each say what is sent.
8. An app built before this change, and one that sends a `Trigger` for an action that was never offered, a thousand times. Memory and time must stay bounded.
9. Documents: `messages.md` rules 5 and 5b, `producer-api.md`, `docs/limitations.md`, `quickstart.md` and `tasks.md` agree with the code and with each other.
10. The history. The commits go to `main` as they are, in three pull requests of at most 1,200 changed lines: the producer up to the queue, the producer that runs clicks, and the consumer with the contract test. The commit "queue a trigger for the scene thread" adds functions that the commit "run taps and device changes in the order they arrive" removes again. Say if any commit does not make sense to a reader who sees it alone.

Known and not findings: `LayoutlibRuntimeUnpackTest` fails as root. A tap on an old frame can run the action of another row when the rows have no `key(...)`, and this is documented. A device change that the limit of 30 messages per second holds back takes its place in the order when it is applied.
