# Review of 382-patch-messages

You are an independent reviewer for the ssr-compose repository. You did not write this delivery.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/382/patch-messages:refs/remotes/origin/feat/382/patch-messages feat/382/document-patch:refs/remotes/origin/feat/382/document-patch`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both exactly, with the changes below.
3. The values your task needs:
   - item brief: `382-patch-messages.md`
   - work branch: `feat/382/patch-messages`
   - head: b8f72d6d43ca5046826bf06fb8043a3c77d02ed8
   - base: 73fcb7ee8375d8736f62eff2c09f5846ecc26c83 on `feat/382/document-patch`
   - review name: `382-patch-messages-review`, so your report branch is `crew/report-382-patch-messages-review`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

The full check of the delivery is done and known: only `LayoutlibRuntimeUnpackTest` (root) and `PublicSignatureMarkerTest` (a fault of the base, being fixed there) fail. Do not run the full check again. Spend the time on the points below.

# Look at these points first

1. Compare each text in `contracts/messages.md` and `data-model.md` with "Texts for the contracts" in `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`, word for word. Then compare each sentence of rules 15 to 18 with the code that exists on the head. A sentence in the present tense about code that is not there needs its "Not built yet" mark.
2. A hostile frame: can a `ScreenPatch` frame make the decoder throw anything but `MessageDecodingException`? Try a frame with every wrong shape rule 18 names, a wrong type for each field, a missing `revision`, a `base` larger than `revision`, a very long `places` run and 10,000 empty lists. What does the consumer do with each of them before and after it was accepted?
3. A hostile `PatchNotApplied`: before the introduction, before any screen, with a revision of `Long.MIN_VALUE`, a thousand in a row. The producer must ignore it in constant time and without a report.
4. `BuiltBytes`: does it follow "The size rule" of the design, at the edges too: exactly 8 MiB, exactly twice the screen, a first frame of 0 bytes?
5. The wire size: encode the example patch of the design with one changed text. Say how many bytes the CBOR frame has, and that empty lists and defaults are not written.
6. Each place in the repository that lists every message, in `samples/` and `poc/` too: does each know the two new ones, or say why not?
