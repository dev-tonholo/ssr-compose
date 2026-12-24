# Review of 382-held-document

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/382/held-document:refs/remotes/origin/feat/382/held-document feat/382/find-changes:refs/remotes/origin/feat/382/find-changes crew/report-382-held-document:refs/remotes/origin/crew/report-382-held-document`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The values your task needs:
   - item brief: `382-held-document.md`
   - work branch: `feat/382/held-document`
   - head: b0863dae053fc61bd99f3ce1f821acd3fb689660
   - base: f814ce6acaf50f0aef1fc8036d661b0d29f8d865 on `feat/382/find-changes`
   - review name: `382-held-document-review`, so your report branch is `crew/report-382-held-document-review`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit. The build plugins and the TestKit home need it too.

The base gets small repairs at the moment: runs of `places` may no longer overlap, a list with no change is no longer copied, and more kinds of random changes. Do not report faults of the base again. The full check of the delivery is done and only `LayoutlibRuntimeUnpackTest` fails (root). Run `:producer:test :producer:detekt` on each commit and spend the rest on the points below.

# Look at these points first

1. Write a throwaway model test: a device that holds a document, applies each patch with `IndexedDocument.patched`, confirms a pending one, declines at random, asks for the whole screen at random, opens again at random. The server side is `HeldDocument` with `ScreenEncoding`. After each step where the device shows something, its document must equal the server's `base`, with the order of the slots. Run at least 10,000 random steps with the documents and changes of `RandomDocuments`. Then break `HeldDocument` in five ways and see the model go red for each.
2. Orders of events that the caller may give: a second `sent` before an answer, `acknowledged` twice, `patchNotApplied` after `shown = true`, after `clear`, after a whole screen, `clear` between `sent` and its answer, a late answer after a new opening. For each say what the class does and whether the design ("How the answers reach `HeldDocument`", "What the producer holds more") wants that.
3. After `patchNotApplied` the sent document keeps the bytes of the patch until the caller calls `sent` again. The design says it gets the length of the whole frame. Can a caller that follows the design meet the wrong number? If yes, it is a finding.
4. The cost on the server of one changed text in 1,000 and in 10,000 rows: the finder, `patched`, the comparison of the two documents, `slotOrders` twice, the encoding, the check for nesting. Give ms for each and the total, next to a whole screen today. SC-021 allows 122 ms of CPU per shown update of 1,000 rows, all work of the update together.
5. Memory: what does one session hold more than today, for 1,000 rows, after an update that was shown, while one waits, and after one was declined? Give KB, measured. The budget of the `rows` screen of the load test is 2,867 KB per session.
6. The exact limits: `documentBytes` reached to the byte, 8 MiB to the byte, twice the screen to the byte, 128 levels exactly.
7. A document over the limits as a whole, while a patch from the base fits: the design's table and rule 16 of `contracts/messages.md` say what must happen. Is it so?
8. The claim in the report on two slots that only swapped their order: is it right, and does the design need another sentence for it?
