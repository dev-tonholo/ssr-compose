PASS

Second look at `feat/382/held-document`, head `92b72f10a5bf4d0cddec32ed1dae2a83c9aca994`, base `ea97b65d00d2999579b079a8c2aa5c0b523cbce4`, four commits.

The three findings of the first review are repaired. No critical, major or medium finding, and no new minor one.

## 1. Memory

Nothing reachable from `HeldDocument` holds a byte array, in any state below. A walk over the object graph counted 0 bytes each time. After a shown patch it reaches 1,000 text nodes and 1,000 components, which is one document. While a patch waits it reaches 2,000 of each.

Retained heap per session after collections, 40 sessions, 1,000 rows of one text and one component with one slot, CBOR frame of 264,747 bytes. Each row includes the last read's document, which `FrameNumbering` keeps today. The probe stands in for `FrameNumbering` with the two documents it keeps. Every read makes new nodes and strings. Pending means every tenth component is unmeasured. The setup differs from the first review's, so compare rows, not the two reports.

| State | KB | KB, pending |
|---|---|---|
| Today (last read only) | 446 | |
| A whole screen waits | 702 | 717 |
| It was shown | 702 | 740 |
| A patch waits | 1,434 | 1,450 |
| It was shown | 718 | 754 |
| After 50 patches in a row | 720 | 760 |
| A patch was declined | 1,219 | |

The probe ran twice with results within 4 KB.

Two notes, neither blocks:

- A waiting patch now costs two whole documents with their indexes. Before the repair the waiting copy shared unchanged nodes with the base. This is the price of one document after the answer, and it matches the design's "While an update waits for its answer, the base and the sent document are both there". Slice 5 still has to measure it against the 2,867 KB budget.
- After a pending screen is shown, the unmeasured components exist twice, once in `HeldDocument` and once in `FrameNumbering`. The repair report names this. It was 38 KB with 100 unmeasured components. With all 1,000 unmeasured, a whole screen that was shown cost 1,000 KB against 701 KB while it waited.

No test turns red if `latest` holds the frame again. This is read from the tests, not run.

## 2. Findings 2 and 3

`./gradlew :producer:test --tests '*HeldDocumentTest' --tests '*ScreenEncodingTest' --configuration-cache`, 19 tests, one break at a time, each undone.

| Break in `ScreenEncoding` | Exit | Failed |
|---|---|---|
| `pending = false` in the patch message | 1 | `given a base, when one text changes...`, `ScreenEncodingTest.kt:59` |
| `<` in place of `<=` for `documentBytes` | 1 | `given a patch that fills the document limit exactly...`, `ScreenEncodingTest.kt:202` |
| The patched copy is kept, not the new document | 1 | `given a patch that was sent, when it is shown...`, `HeldDocumentTest.kt:58` |

## 3. Is the base what the device holds

Yes. The first review's test is not on a branch, so a new one was written: 60 seeds of 400 steps, 24,000 steps, with `RandomDocuments`, slots reversed at random, the CBOR codec, and a device that applies the decoded frames. It refuses patches at random, declines aside or by a problem, opens again, answers late or twice, and runs with `documentBytes` of 1 MiB, 64 KiB and 9,000. 7,472 patch frames, 4,382 whole frames, 2,606 confirmations, 1,232 refused patches. After each of 7,753 shown screens the base and the device had the same revision, document, slot order and byte sum, and the base's two maps matched its document. Exit 0. A patch never failed to fit on a device that had the base.

One limit, read in `DocumentDiff.kt` and shown by the same test: when the test also reversed the order of a component's `values`, the base and the device were equal but encoded differently in 689 cases. Equality of maps ignores order, so the patch does not write such a component and the device keeps the old order. Without that reversal there was no difference. Only the order of `slots` is part of the document, and `values` are looked up by name, so nothing goes wrong.

## 4. Each commit alone

`./gradlew :producer:check --configuration-cache`, each commit checked out alone in its own worktree.

| Commit | Exit |
|---|---|
| `3afe687` | 0 |
| `9ce9023` | 0 |
| `6c3c2e7` | 0 |
| `92b72f1` | 0 |

A first round of the four exited 1 before any task, because the init script for the Maven mirror did not cover the plugin repositories. The script is outside the repository.

## The moved texts

No text is wrong. `requireListChanges` refuses a run of `places` that starts before the end of the one before it, which is what `contracts/messages.md` now says below "Sending only what changed" and in rule 18. The notes on what is not built match the code of this base: no producer sends a patch. The `ScreenPatch` branch of `LoadClient` reports a problem, which is right while no producer sends one, and it compiled as part of `:producer:check`.

## The other checks

- `python3 .ai/scripts/check-links.py` on the head: exit 0, 381 links, 0 broken.
- The added Kotlin lines have no `!!`, `@Suppress`, `synchronized`, `java.util.concurrent` or wildcard import. The four commit messages are one line with no trailer.
- The full build was not run, as the brief says. Nothing that needs a device was run.
- All probes and breaks were undone. This branch adds only this file.
