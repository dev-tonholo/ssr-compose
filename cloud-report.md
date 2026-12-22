PASS

# Review 2 of the patch design (#345)

Branch `docs/345/patch-design`, head `4703826466d20f43058b4ac164122b3cafc1e850`, base `9aaa610acb795737d6fe3f8f685c1998ca2d1c37`. The seven approved choices are not judged again. Below, `R20` is `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`.

No critical, major or medium finding. All first round findings are closed. The six findings below are minor. Three of them are test rows that a builder cannot turn red as written.

## Findings

### 1. Minor: slice 2 test 5 stays green under its break unless a node moves

`R20:508`. The break is "take the removed ids before moved nodes are put back". The row says only "given a component that left". With no moved component in the patch, the set taken early and the set taken late are the same. Slice 2 test 1 compares indexes, and no slice 1 row checks `leftIds`. A moved component in the left ids loses its state. By reading. Fix: `given a component that moved and one that left, when assembled, then only the one that left is in the left ids`.

### 2. Minor: slice 5 test 2 does not fail in the ordinary confirmed flow

`R20:577`. The break is "take the document as it was sent", and the row says the device would then answer `PatchNotApplied` or show `measured = false`. After a confirmed report, the next document has `measured = true` (probe below). Against a base with `measured = false`, the component differs, so the patch writes it. It fits, and both sides end with equal documents. The only visible difference is one node too many in `nodes`. Test 8 names the same break and depends on what its random reports leave unmeasured. Test 3 catches the fault only if the component is still unmeasured in the next document. Fix: in test 2, assert that the patch holds no node for the confirmed component, and drop the sentence about what the device would answer.

### 3. Minor: slice 5 test 7 cannot fail through a real session

`R20:582`. The break is "keep the base". A second `OpenScreen` builds a new scene with new ids: the root id was 1 in the first scene and 6 in the second (probe below). A patch cannot replace the root (`R20` document rules), and every node under it is new, so the producer sends a whole `Screen` with or without the base. By reading, with the ids by probe. Fix: make it a `HeldDocumentTest` that hands `HeldDocument` a document with the same ids after `OpenScreen`.

### 4. Minor: no row needs the producer to apply the 8 MiB half of the size rule

`R20:341`, `R20:585`. A producer that checks only "the sum is at most `documentBytes`" passes slice 5 tests 10 to 12, because they use a small `documentBytes`. The two checks differ only when a server raises `documentBytes` over 8 MiB. Such a producer then sends a patch that the device refuses for its size. One `PatchNotApplied` and a whole `Screen` repair it, so nothing stops. No row on either side covers "or twice that `Screen`" either (`R20:73`): `total <= 8 MiB` passes everything listed. By reading. Fix: one slice 5 test with `documentBytes` over 8 MiB, and one `BuiltBytes` test with a `screen` over 4 MiB.

### 5. Minor: no row covers the `pendingChanges` part of the left ids rule

`R20:222`, `R20:539`. Slice 3 tests 5, 10 and 11 each have one declined screen. A builder who takes the patch's own ids and the ids of the document aside, and leaves out `pendingChanges`, passes all three. With two declined screens in a row, a component that only the first one had is then never forgotten. Proof: the probe below, 0 failures with one declined screen and 4,507 of 20,000 with two. Fix: give test 11 two declined screens, where only the first has the component, with the break "leave out `pendingChanges`".

### 6. Minor: a patch that crosses a retry is not always ignored

`R20:268` says its `PatchNotApplied` is ignored. `ConsumerSession.answerRetries` (`ConsumerSession.kt:296` to `299`) publishes `Connecting`, waits for the loading layout, and only then sends `OpenScreen`. A patch that arrives in that wait is answered at once, so `PatchNotApplied` leaves before `OpenScreen`. The producer then sends the whole screen of the old opening. The device shows it and, by line 299, never sends `OpenScreen`. This is what a whole `Screen` that crosses a retry does today, so it does no new harm, and nothing stops. `R20:234` already states the condition. By reading. Fix: "is ignored when `OpenScreen` came first. Else the whole screen answers the retry."

## The six points

### 1. The first round's findings

| First round | Now | Data flow, limits, tests, contract texts |
|---|---|---|
| 1, declined changes | Closed | Consumer section names `holdAside` and `replace`, adds the left ids rule, tests 5, 10, 11. No contract text needs it. Finding 5 above is the one test gap. |
| 2, size rule on the device | Closed | One rule under "The size rule", consumer steps 1, 3, 6, producer steps 5, 6, tests 13 to 15 and slice 5 test 12, invariant 10, rules 16 and 17, the file lists. |
| 3, table row | Closed | The row, the rule and rule 16 agree. |
| 4, four lines | Closed | Memory, security rules 3, 5 and 7, the walks with slice 2 test 6, the fixture. |
| 5, refusals | Closed | The list of what does not fit matches rule 17. The "Decoder" rows match rule 18. A document Compose cannot measure is said once, in rule 17 and in test 16. |
| 6, waiting message | Closed | The table, rule 17, test 12. |
| 7, nits | Closed | `tasks.md`, the figures, `key(...)`. |

`spec.md`, `research.md`, `measurements.md` and T143 to T145 agree with `R20`.

### 2. The size rule

No order of events was found in which a correct producer sends a patch that the device refuses for its size, or in which patches grow a document past `max(8 MiB, 2 × its whole Screen)`. By reading, with `SessionDocuments` and `ConsumerSession` on `main`.

| Order | Why both sides count the same |
|---|---|
| Declined pending patch, then a patch | The bytes sit on the document. Both start from the shown document and its bytes. |
| Declined whole `Screen`, then a patch | The same. The small frame aside changes no sum. |
| `PatchNotApplied` while the connection still sends | The refused frame counts nowhere. Both take the length of the resent `Screen`. |
| A patch crosses with a retry | The device has no document. Either `OpenScreen` clears the base, or the resent `Screen` gives both its length (finding 6). |
| Confirmed pending document | `confirm` copies the bytes, and the producer keeps them with the confirmed form. |
| A problem, then a patch | The device has no document, answers, and the whole `Screen` starts both again. |

For a hostile producer: every new value of a patched document is in the patch frame, a node that moves is sent whole, the confirmed form is not larger, and only a whole `Screen` lowers or raises `screen`. The size of that whole `Screen` has no limit on the device, as today (rule 8, T088).

### 3. The waiting `PatchNotApplied`

No way was found to lose it so that the screen stops for ever. `clearKeepingAcknowledgement`, `dropWaiting` and the revision setter of `ReportQueue` are the paths that could, and the table keeps the message in them. `holdAside`, `replace` and `clear` drop it only after a frame or a retry. The window is full until the message arrives, so no frame comes before it. `ScreenUnavailable` can, and then the producer has closed the screen. A retry that drops it sends `OpenScreen`, unless another message arrived first, and the only one possible then is `ScreenUnavailable`. No way was found for it to do harm later: revisions are unique in a session, and the producer ignores any revision but the unacknowledged patch. Finding 6 is the one case where the text and the code differ. A builder must also add it to the wait at the top of `sendPaced`, and slice 3 test 2 catches that.

### 4. The left component ids rule

It holds. A throwaway test in `consumer` ran the real `DocumentReconciler` and `DocumentChanges.plus` on random component sets, with a whole document in place of each patch and a copy of the hold and show steps of `SessionDocuments`. It checked that the left ids of each shown state are all ids held since the last show, without those of the new document. 20,000 seeds, 4 shows each.

| Most declined in a row | Full rule | Without `pendingChanges` | Without the document aside | Without the subtraction |
|---|---|---|---|---|
| 1 | 0 | 0 | 9,762 | 12,932 |
| 2 | 0 | 4,507 | 13,493 | 16,798 |
| 3 | 0 | 8,236 | 15,486 | 18,318 |
| 4 | 0 | 10,694 | 16,533 | 18,953 |

The numbers are seeds that failed. The test mixes patches and whole screens, held aside and shown.

A patch after a declined screen also drops that screen's `changedComponentIds`. By reading, no size is lost by this: the shown tree did not change, and `MeasureCollector.show` queues the asked and unsettled ids anyway.

### 5. The breaks of slices 2, 3 and 5

By reading. None of these tests exists yet, so none was run.

| Slice | Not red as written | Red |
|---|---|---|
| 2 | 5 (finding 1) | 1, 2, 3, 4, 6 |
| 3 | none | 1 to 16. The breaks of 14 and 15 describe a session sum. In a design with bytes per document, the same fault is "take the bytes of the document aside", which also turns both red. |
| 5 | 2 (finding 2), 7 (finding 3) | 1, 4, 5, 6, 9 to 14 |

Slice 5 tests 3 and 8 are red only if a component stays unmeasured after its `shown = true`. Their rows should say how the test gets there, for example with a report that the rate limit holds back.

### 6. The size of slices 3 and 5

These are estimates from the size of the tests on `main`, which take 17 to 34 lines each in the session tests.

Slice 3 is likely 1,100 to 1,400 lines: about 320 of code, 450 for 15 session tests, 140 for the cases of test 9, 120 for `ScreenPatchMessageTest`, and 120 for helpers and contract texts. It has no margin. Cut it in two:

- 3a: `BuiltBytes`, the two messages, the wire form, `ScreenPatchMessageTest`, test 9, the producer's ignore branch and the contract texts. `ConsumerSession` treats `ScreenPatch` as unreadable until 3b, since its `when` must name it.
- 3b: the consumer's session, `ReportQueue` and tests 1 to 8 and 10 to 16.

Slice 5 is likely 1,000 to 1,400 lines: about 280 of code, 650 for 14 tests (6 of them in `contract-tests`), 150 for the helper and the old tests that expect a `Screen`, and 90 of documents. Cut it in two:

- 5a: `HeldDocument`, `ScreenEncoding` and their unit tests (tests 4, 12, 13 and 14, and 7 as in finding 3). Nothing calls them yet.
- 5b: `Conversation`, `Measurements`, the session and contract tests and the documents. Patches are sent from here on.

## Probes

Both were throwaway and are not committed.

- `consumer`, the left ids test above: passed (`failures=0` for the full rule in all four rows).
- `producer`, `LiveScreen` with one text and one app component: first frame `pending=true measured=false`, then a report and `applied(shown = true)`, then a text change gives `pending=false measured=true`. A second `LiveScreen` of the same content, built after the first, had root id 6 against 1.

## Commands

| Command | Exit code |
|---|---|
| `./gradlew :consumer:jvmTest --tests '*ZzLeftIdsProbeTest' :producer:test --tests '*ZzPatchBaseProbeTest' --no-configuration-cache`, several tries | 1. The first tries stopped on HTTP 429 from Maven Central. In the last one the consumer test ran and passed, and the producer probe failed on its own mistake, a text with no font family. |
| `./gradlew :producer:test --tests '*ZzPatchBaseProbeTest' --no-configuration-cache`, after that fix | 0 |
| `python3 .ai/scripts/check-links.py`, on each of the four commits | 0, 286 links, 0 broken |
| `python3 .ai/scripts/sync-agents.py --check`, on each of the four commits | 0 |
| `git diff --check HEAD~1`, on each of the four commits | 0 |
| Throwaway script on the head: links and anchors of the five changed files, the JSON blocks of `R20`, em dashes | 0. 164 links, 2 reported in `measurements.md` for `#replay-bundle`, which is an HTML anchor that exists and is on the base too. 5 of 5 blocks parse. No em dash in `R20`. |

## The other checks

- The four commits have one line subjects with no trailer, and author and committer are the repository owner.
- Only the design file, `research.md`, `spec.md`, `tasks.md` and `measurements.md` changed.
- Security rules: rules 3, 5 and 7 are named in `R20` and hold in the design. Rule 4 is kept, since an old build ends the conversation at a patch. Rules 1, 2, 6, 8, 9 and 10 are not touched by these documents.
- Skipped: the full Gradle check and detekt, since only documents changed. Nothing ran on a phone.
