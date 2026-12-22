# Report: repair of the patch design (#345)

Result: every finding is repaired. The base is `9f2259bbd163b5f79c184cf0776270643a0ba621`. The work branch is `crew/345-design-repair`, and its last commit is `e8f11a0`. `D` below is `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`. None of the seven owner choices changed.

No Gradle command ran and no probe was written. Every statement about today's code is by reading `main` at `9aaa610a`.

## Commits

| Commit | What it holds |
|---|---|
| `b809f3f` | Fixup of `70696623`: changes of a declined document, the waiting `PatchNotApplied` |
| `c989ae5` | Fixup of `70696623`: the size rule |
| `78c893f` | Fixup of `70696623`: what does not fit, what is unreadable, a document Compose cannot measure |
| `31fe9bb` | Fixup of `70696623`: the lines from the working paper, the nits, builder questions |
| `34bffbf` | Fixup of `9f2259bb`: T143 and T144 |
| `e1384fa` | `docs(spec): say what changes in the SC-020 checkpoint run` |
| `e8f11a0` | Fixup of `70696623`: gaps found in the last read |

## Findings

| Finding | What changed | Place |
|---|---|---|
| 1 | Both `holdAside` and `replace` are named, and neither may add `pendingChanges` for a patch. Tests 5 (not pending) and 10 (pending), each with its own break. A third case came up, see below the table: test 11. | `D`, "Consumer"; slice 3 |
| 2 | The rule is written once, in "The size rule" under "Limits". The step is in both data flows (consumer steps 1, 3 and 6, producer steps 5 and 6). `SessionState.kt`, `PendingDocument.kt` and the new `BuiltBytes.kt` are in the files of slice 3. Slice 3 tests 13 to 15, slice 5 test 12, invariant 10, contract rule 16. | `D` |
| 3 | The row names the last whole `Screen` the base was built from and every patch since, this one included | `D`, "When the whole screen is sent" |
| 4, memory | Slice 2 reports what `parentsById` adds | `D`, slice 2 |
| 4, security | Rules 3, 5 and 7, one line. Rule 7 speaks of handshake values, so the text says that the same care holds for `PatchNotApplied`. | `D`, "A hostile consumer" |
| 4, walks | The sentence, and slice 2 test 6 with a child list that counts its reads | `D`, "The device's indexes"; slice 2 |
| 4, fixture | The replay fixture patches `683103dd` and moves to the new base first | `D`, slice 6 |
| 5 | One list of what does not fit, equal to rule 17. The "Decoder" rows of "Limits" are equal to rule 18. A document Compose cannot measure ends the conversation as unreadable, said in one place, with slice 3 test 16. | `D`, "The device's indexes", "Limits", rules 17 and 18 |
| 6 | A table of each case, slice 3 test 12, and a sentence in rule 17 | `D`, "While `PatchNotApplied` waits" |
| 7 | How each patch figure counts the `type` field. T143 names the skill file and the contract texts, T144 the contract texts and the new files. The new phone case uses `key(...)`. | `D`, "Measured on a desktop", slice 6; `tasks.md` |
| 8 | The ticker above the rows changes each second | `measurements.md`, "SC-020 release checkpoint" |

The third case of finding 1: when the changes of a declined document are simply dropped, a component that only the declined document had is never forgotten. Its last sent size stays in `StateLedComponents`, and its id can stay in `UnsettledComponents`. The text now gives a rule for the left ids that covers both cases.

One difference from the words of finding 4: the sentence about the walks names a third visit of every node. `checkMeasurable` checks all nodes again when the density changed. That is so today and does not come from a patch, but the sentence would be false without it. A changed list or scroll also has all of its own children visited, for example by `ScrollIndex.of`.

## Design decision: the size rule

The bytes belong to a document, not to the session. On the device they are in `SessionState.Showing` and `PendingDocument`, on the producer in `HeldDocument`. Nothing resets them. They come and go with their document.

The review suggested a sum that each whole `Screen` resets. That fails when a small whole `Screen` is declined: the sum is small again while the shown document is large. A hostile producer could then grow the document past the limit, step by step.

The device can know the length today: `ConsumerSession.Conversation.receive` (`ConsumerSession.kt:220`) gets the frame as a `ByteArray`. `decodeProducerMessageOrNull` (`ConsumerSession.kt:338`) gives back only the message, so the length is lost there.

Worked cases. The whole `Screen` of revision 1 is S1 bytes, and Pn is the frame of patch n.

| Step | Device: shown | Device: aside | Producer: base | Producer: sent |
|---|---|---|---|---|
| `Screen` 1 shown and acknowledged | S1 | none | S1 | none |
| Patch 2 from 1, not pending, shown | S1+P2 | none | S1+P2 | none |
| Patch 3 from 2, pending, on its way or measured | S1+P2 | S1+P2+P3 | S1+P2 | S1+P2+P3 |
| 3 is confirmed, `shown = true` | S1+P2+P3 | none | S1+P2+P3 | none |
| Or 3 is declined, `shown = false` | S1+P2 | S1+P2+P3, no longer used | S1+P2 | none |
| Patch 4 from 2 after the declined 3 | S1+P2 | S1+P2+P4 | S1+P2 | S1+P2+P4 |
| A whole `Screen` 5 instead, declined | S1+P2 | S5, no longer used | S1+P2 | none |
| Patch 6 from 2 after the declined 5, shown | S1+P2+P6 | none | S1+P2+P6 | none |
| A problem on the device | none | none | S1+P2+P6 | none |
| Patch 7, answered with `PatchNotApplied` | none | none | none | S7, the length of the whole frame |
| `Screen` 7 shown | S7 | none | S7 | none |
| `OpenScreen` | none | none | none | none |
| The first `Screen` 8 after it, shown | S8 | none | S8 | none |

The sums are equal wherever both sides hold the same document. The producer's condition is the device's condition plus `documentBytes`, so the device never refuses a patch of a correct producer for its size.

## Design decision: a waiting `PatchNotApplied`

`ReportQueue.clear` drops the measurements and the acknowledgement. `clearKeepingAcknowledgement` keeps the acknowledgement and what it waits behind. `dropWaiting` drops only measurements. `SessionDocuments.replaceWithProblem` uses the second one, and `replace` and `holdAside` use the first.

| Case | Device: waiting message | Producer: window |
|---|---|---|
| Patch 42 refused, a report is being sent | `PatchNotApplied(42)` | Full, waits for 42 |
| Then the shown screen mismatches | Stays, and leaves next | Full, then `Screen` 42 goes out and clears the problem |
| Then `ScreenUnavailable` arrives | Stays, and leaves next | The screen is closed, the message is ignored |
| Then the user retries | Dropped | `OpenScreen` starts an empty window |
| Then the conversation ends | Dropped | The session is over |
| Then a new document is shown or held aside | Dropped | It was sent after the message or after a new `OpenScreen` |

The mismatch is the case that could stop the screen for ever. Slice 3 test 12 covers it.

## Repaired after reading as the builder

- Slice 3: the `IllegalArgumentException` of a `DocumentPatch` built in `toMessage` would leave the codec, because `decodeFrame` catches before it. The text says so.
- Slice 3: the break of test 4 did not turn it red. `HandledFrames.await` returns at once for a revision that is not expected. The break now names both changes it needs.
- Slice 3: the breaks of tests 7 and 8 did not name a change that fails the test. They do now.
- Slice 3 and 5: which contract text lands in which slice, with the mark "Not built yet (T143)" that the contract uses elsewhere.
- Slice 3: a patch does not call `fontsChanged`, because no frame has a font version before T128.
- Slice 5: how an answer reaches `HeldDocument`, and where the whole `Screen` waits while the connection still sends. Tests 13 and 14 for two rows of "When the whole screen is sent" that had none.
- Contract: a patch with nothing in it is valid, runs of `places` are put in the order they come, a list with both `slot` and `variant` is unreadable, and rule 2 holds for patches too.
- "Written" in the half rule now has a meaning: in `nodes` or inside an `insert`, not only in `places`.
- Slice 2: what the new assembly takes and gives, and that the order of `askedIds` has no meaning.

## Commands

| Command | Exit code |
|---|---|
| `python3 .ai/scripts/check-links.py` | 0, 286 links, 0 broken |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| Throwaway script: links and anchors of the three changed files, outside code blocks | 0, 90 links, 0 broken |
| The same script: JSON blocks of `D` with the cut numbers left out | 0, all 5 parse |
| `git diff --check 9f2259bb..HEAD` | 0 |
| `git rebase -i --autosquash` on `9aaa610a`, in a throwaway worktree | 0, the result equals the work branch |

`git diff 9f2259bb..HEAD --stat` shows only `D`, `tasks.md` and `measurements.md`: 143 lines added, 42 removed. That is more than the 60 to 120 of the brief, because of the two tables and the builder questions. No test was delivered, so there is no red output and no break that ran.

## Skipped

- Gradle, detekt and module tests: only Markdown changed.
- A throwaway test for the statements about the code: they follow from a few lines each, named above.
- Everything on a phone.
- `research.md`: its entry still agrees. SC-020 and T145 agree too.

## Noticed and not changed

- `.ai/rules/security.md` rule 7 names only handshake values. Rule 6 names only action ids. No rule names other messages of a consumer as untrusted.

## Open questions, with the choice taken

- May a run of `places` overlap another? The working paper does not say. Choice: yes, and the later run counts, since that needs no new check.
- Slice 5 has 14 tests now and was already expected to be near 1,200 lines. Choice: kept as one slice. If it grows too large, `HeldDocument` and its test can go first, as code that nothing calls yet.
