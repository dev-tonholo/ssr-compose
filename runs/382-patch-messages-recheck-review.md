# Second look at 382-patch-messages

You are an independent reviewer for the ssr-compose repository. You did not write this delivery. This is a short second look, not a full review.

1. Fetch: `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs feat/382/patch-messages:refs/remotes/origin/feat/382/patch-messages feat/382/document-patch:refs/remotes/origin/feat/382/document-patch crew/report-382-patch-messages-review:refs/remotes/origin/crew/report-382-patch-messages-review`
2. Read the common rules with `git show origin/crew/cloud-briefs:common.md` and your task with `git show origin/crew/cloud-briefs:review-delivery.md`. Follow both, with the changes below.
3. The values your task needs:
   - item brief: `382-patch-messages.md`
   - work branch: `feat/382/patch-messages`
   - head: e99cdf96624fec529b6a81e8f9f3b41f85bb46e1
   - base: 125e0d09eb4e9d54245245b0a9b8fc06ecb51939 on `feat/382/document-patch`
   - review name: `382-patch-messages-recheck-review`, so your report branch is `crew/report-382-patch-messages-recheck-review`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

# What to check

The first review is the file `cloud-report.md` on `crew/report-382-patch-messages-review`. Its four findings were repaired. The first one is repaired in the last commit of the base.

1. Finding 1: build frames whose entries of `lists` have colliding keys, as in the table of the first review: 12,500, 50,000 and 100,000 entries. Do it for one parent with many variants, for one parent with slot names of the same hash, and for many parents with `variant = -961 * parent`. Decode them with `MessageCodec.cbor().decodeProducerMessage`. Give the times next to frames without collisions. A colliding frame may take a few times as long, and must not grow with the square of the entries. Then give the same kinds of keys to `IndexedDocument.patched` on a base that has such slots and variants. Look for any other map or set in `core/.../document` whose keys a sender chooses.
2. Findings 2 and 3: read each changed sentence in `contracts/messages.md`, `data-model.md` and the first lines of `design/R20-sending-only-what-changed.md`. Each must be true on the head. One is known: the design still says that the phone run of slice 1 is not done. It passed today, and the sentence is changed together with the figures.
3. Finding 4: the new test for overlapping splices turns red when `end` in `PatchChecks.kt` is `splice.at.toLong()`.
4. On the head: `./gradlew :core:check :consumer:jvmTest :producer:test :contract-tests:check` once, and `python3 .ai/scripts/check-links.py`. Known failure as root: `LayoutlibRuntimeUnpackTest`. Do not run the full build.

Do not repeat the other points of the first review. The verdict is PASS or CHANGES REQUESTED.
