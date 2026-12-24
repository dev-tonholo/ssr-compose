CHANGES REQUESTED

Review of `feat/382/held-document`, head `b0863dae053fc61bd99f3ce1f821acd3fb689660`, base `f814ce6acaf50f0aef1fc8036d661b0d29f8d865`.

One medium finding. The logic of what is sent and what becomes the base held in every probe.

## Findings

### 1. Medium: a sent frame stays in memory until the device answers

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/HeldDocument.kt:13` and `:18`.

`latest` is the whole `EncodedScreen.Sendable`, so it keeps `frame: ByteArray`. Nothing reads those bytes again. The brief and the design say what is held: the document, its bytes count, `pending` and whether it left as a patch. Today the frame is free once `send` returns.

Case: a 1,000 row screen is sent whole (first screen of an opening, a resize, a resend). Until the answer comes, the session holds about 342 KB more than after it was shown. At 10,000 rows the frame is 3,516,621 bytes. A device that never answers keeps it for the life of the session.

Proof, retained heap per session, 40 sessions of 1,000 rows:

| State | As delivered | With the fix |
|---|---|---|
| Whole screen waiting, no base | 906.9 KB | 564.6 KB |
| Whole screen shown | 565.1 KB | 566.8 KB |

Fix: keep a small private holder of `screen`, `pending` and the patch mark in `latest`. I tried it: `HeldDocumentTest` and the model test below stay green (exit 0). It was undone and is not on any branch.

### 2. Minor: no test reads `pending` of the patch message

`ScreenEncoding.kt:95`. With `pending = false` written into `ProducerMessage.ScreenPatch`, all of `HeldDocumentTest` and `ScreenEncodingTest` pass (exit 0). On a real device this would skip the confirmation, while the producer still confirms its base. Fix: in `given a base, when one text changes, then a patch from it is encoded`, send a pending frame and assert `message.pending`.

### 3. Nit: the exact `documentBytes` boundary of a patch has no test

`ScreenEncoding.kt:105`. `<=` changed to `<` leaves both test classes green. The code is right: a total equal to `documentBytes` gives a patch.

## The points to look at

### 1. Model test

A throwaway test ran a device next to `HeldDocument` and `ScreenEncoding`: `patched`, confirm when pending, decline aside or by a problem, refuse a patch at random, a problem after an answer, open again, repeated and late answers, and `documentBytes` of 1 MiB, 64 KiB and 9,000. Documents and changes came from `RandomDocuments`. 60 seeds of 400 steps, 24,000 steps: 15,408 patch frames, 10,801 whole frames, 9,484 confirmations, 2,679 refused patches, 1,487 openings, 470 refusals. Exit 0.

After each step where the device showed a document and the server had a base, revision, encoded document (so slot order too) and `BuiltBytes` were equal. It was compared 20,586 times.

| Break in `HeldDocument` | Exit | First red |
|---|---|---|
| A declined screen becomes the base | 1 | seed 0, step 28: revision 28, base 29 |
| No confirmed form | 1 | seed 0, step 0: documents differ |
| `clear()` keeps the base | 1 | seed 0, step 23: a patch after open |
| A refused patch keeps the base | 1 | seed 0, step 5: the resent frame is a patch |
| Every screen is confirmed, also one not pending | 1 | seed 0, step 2: documents differ |

The third and fourth do not break the equality of the documents, since the device then refuses the patch. The model catches them only because it also asserts that those frames are whole.

### 2. Orders of events

| Order | What the class does | Wanted by the design |
|---|---|---|
| A second `sent` before an answer | The newer one replaces the first. The base stays until an answer | Yes. The resend after a refused patch is this case. Rule 14 allows no other |
| `acknowledged` twice | The second does nothing | Yes |
| `patchNotApplied` after `shown = true` or `false` | Null, nothing changes | Yes |
| `patchNotApplied` after `clear` | Null | Yes |
| `patchNotApplied` after a whole screen | Null | Yes, the sent frame must be a patch |
| `clear` between `sent` and its answer | The answer does nothing, no base | Yes |
| A late answer after a new opening and a new `sent` | It is taken as the answer to the new screen | Yes. The class takes no revision. `Measurements` must filter, and today `openingScreen` clears the awaited revision |

### 3. The bytes after `patchNotApplied`

Not a finding. The one way to read the patch's number is `shown = true` for the refused revision before the whole screen is passed to `sent`. In the probe the base then had 1,258 + 203 bytes, and the whole frame was 1,257. A correct device never acknowledges a patch it refused (rule 17). Only a faulty one can, while the resend waits behind a running send. The number is then larger than the device's, never smaller, so the producer only sends whole earlier. The design sentence "with the length of the whole frame as its bytes" is not done literally, as the worker's report says.

### 4. Cost on the server, one changed text

Median ms after warmup, 4 cores, one thread, CPU time of that thread (wall time was about the same). Each row is a text and a component. Garbage collector threads are not counted.

| Step | 1,000 rows | 10,000 rows |
|---|---|---|
| Find the changes | 0.198 | 2.691 |
| `patched` | 0.070 | 0.895 |
| Compare the two documents | 0.039 | 0.492 |
| `slotOrders` twice | 0.058 | 0.679 |
| Encode the patch | 0.006 | 0.004 |
| Nesting check | 0.001 | 0.001 |
| Whole `encode()` call for a patch | 0.445 | 4.737 |
| Today: encode and check a whole screen | 1.407 | 19.968 |
| New whole screen, which now also indexes | 1.494 | 21.105 |
| Confirmed form on `acknowledged`, when pending | 0.087 | 0.823 |

The patch was 231 and 232 bytes, the whole screen 350,127 and 3,516,621. This is far inside the 122 ms of SC-021.

### 5. Memory per session

Retained heap after collections, 40 sessions of 1,000 rows. Each includes the last frame's document, which `FrameNumbering` keeps today. Every new read makes new nodes, styles and strings, as the reader does. No scene is included.

| State | KB | More than today |
|---|---|---|
| Today | 305 | |
| After a whole screen was shown | 565 | 260 |
| After a patch was shown | 870 | 565 |
| After five patches were shown | 871 | 566 |
| While a patch waits | 1,037 | 732 |
| After a patch was declined | 872 | 567 |
| While a whole screen waits, no base | 907 (565 with finding 1 fixed) | 602 |

Not a finding of this delivery, but the next pull request and the owner should know. After a shown patch the session holds two documents in the steady state, not one. The likely reason: the base is the patched result, whose unchanged nodes are older objects, while `FrameNumbering` holds the newest read. The brief asked for the patched result to be kept. The design's "What the producer holds more" counts a second document only while an update waits or was declined. 565 KB is a fifth of the 2,867 KB budget, at 1,000 rows.

After `shown = false` the sent document is dropped, so only the base is added. The design text says both stay. The code holds less.

### 6. Exact limits

All exact.

- `documentBytes`: a patch total equal to it is a patch, one byte less is whole. A whole screen of that size is sent, one byte less refuses.
- 8 MiB: a total of 8,388,608 is a patch, one more is whole.
- Twice the screen (5 MiB screen): equal is a patch, one more is whole.
- 128 levels: 286 documents with chains of boxes and seven kinds of leaf around the limit. Patch frames went up to 128 levels. No patch or whole frame went over, and no document of 128 levels or less was refused. 191 bases at or near the limit were confirmed with no exception, and a small change to one at 127 or 128 was a patch.

### 7. A document over the limits while its patch fits

It cannot happen, so the table and rule 16 hold. In the model every patched document, written as a `Screen`, was at most `BuiltBytes.total` and at most 128 levels, and the total was at most `documentBytes`. A document too deep as a whole makes `patched` refuse the patch, so the whole screen is tried and then refused (95 of the 286 above). The limit of 10,000 components and slots is checked on the read, outside these classes.

### 8. Two slots that only swapped their order

The worker is right, and the brief's "never asks" holds only in part. The two documents are equal by `==`. `FrameNumbering.toSentFrame` also sends an equal one when `pending` or the font version differs, after a correction, or for an unnumbered input (read, not run). `ScreenEncoding` then gives a patch with the component in `nodes`, slots in the new order (run). The design needs no new sentence: its row "Two slots change places" already covers both cases. No code may rely on "never equal", and none does: an equal document with equal order gives an empty patch.

## The checks

1. Every line of the brief is done. Tests 4, 7 and 12 to 15 carry the names of the design, the six reasons to send whole each have a test, and `PlainPatch.kt` is gone. Nothing outside the scope changed.
2. `Conversation` only lost `refusalFor`, which moved unchanged. The new classes have no caller yet. The next one must call `clear()` on a refused or stopped screen and pass on only answers that name the awaited revision.
3. Finding 1 was proved by measurement, findings 2 and 3 by a break that stayed green.
4. 24 breaks in the two new files, run against `HeldDocumentTest` and `ScreenEncodingTest`. 22 turned at least one test red, for the reason in its name. The two that did not are findings 2 and 3. One test compares with `first.screen.builtBytes`, which the code made, but another test fails when the whole screen's count is wrong.
5. `./gradlew :producer:test :producer:detekt --no-build-cache` on `3e57153`, `ece05a2`, `b5948cb` and `b0863da`, each checked out alone: exit 0, 0, 0, 0.
6. No `!!`, `@Suppress`, `synchronized` or `java.util.concurrent` added. The four commit messages are one line with no trailer.
7. Nothing names these classes, so no document became wrong. `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`: exit 0.

## Skipped and notes

- The full check was not run again, as the run's instructions said. It was reported with only `LayoutlibRuntimeUnpackTest` failing, as root.
- Gradle used the Google mirror of Maven Central through an init script outside the repository. A first try with a wrong script exited 1 before any task.
- Nothing that needs a device was run.
- All probes and breaks were undone. This branch adds only this file.
