CHANGES REQUESTED

Review of `feat/382/patch-messages` at `b8f72d6d43ca5046826bf06fb8043a3c77d02ed8`, base `73fcb7ee8375d8736f62eff2c09f5846ecc26c83`.

## Findings

### 1. Medium: a crafted `ScreenPatch` keeps the decoder busy for minutes

Where: `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/internal/PatchChecks.kt:15-19`. The lines are on the base. This delivery is what lets a frame reach them.

Case: the repeated-list check uses a `HashSet<Triple<Int, String?, Int?>>`. A sender picks `variant = -961 * parent`, and then every key has the same hash. `Triple` is not `Comparable`, so each insert walks the whole bin and the check is quadratic. The decoder accepts a negative variant. The consumer decodes the frame before it answers `AnswerUnreadable`, and the decode cannot be cancelled. This breaks "the work is bounded by the document plus the frame" in the design, "A hostile producer".

Proof, a probe in `core/src/jvmTest` with `MessageCodec.cbor().decodeProducerMessage` on a desktop JVM (not run on Android):

| Entries | Frame bytes | Colliding | Not colliding |
|---|---|---|---|
| 12,500 | 612,129 | 343 ms | 11 ms |
| 25,000 | 1,224,629 | 2,420 ms | 18 ms |
| 50,000 | 2,449,629 | 26,423 ms | 76 ms |
| 100,000 | 4,968,557 | 130,323 ms | 91 ms |

Fix: use keys whose collisions stay logarithmic, for example one map per parent:

    val lists = HashMap<Int, HashSet<Any>>()
    require(lists.getOrPut(entry.parent) { HashSet() }.add(entry.slot ?: entry.variant ?: Unit))

With that change the 100,000 entry frame decoded in 95 ms and the `core` tests passed. The change was undone. Add a test with colliding entries. It can go into this branch or the base branch.

### 2. Minor: the design now says that nothing of it is built

Where: `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md:5`. It says there is no `ScreenPatch` and no `PatchNotApplied` in the code and that the contracts do not name them. Both are false on this head (`DocumentPatch` was already false on the base). Fix: say what is built and what is not.

### 3. Minor: present tense about code that is not there, with no mark

- `data-model.md`, "DocumentPatch" and the public type list, name `IndexedDocument`, `PatchedDocument` and `PatchDoesNotFitException`. `git grep` finds none of them in any `.kt` file on the head.
- `contracts/messages.md`: the `PatchNotApplied` row, the sentence about a `Screen` after `PatchNotApplied` in the `Screen` row, and the section "Sending only what changed" have no mark. Today no consumer sends `PatchNotApplied` and none applies a patch.

The worker followed the brief, which fixed the words and the marks. Fix: add "Not built yet (T144)." to the row and the section, and (T143) or (T144) where the names are.

### 4. Nit: no frame case for overlapping splices

Rule 18 names splices that overlap. `ScreenPatchMessageTest` has only the case that is out of order. With `end = splice.at.toLong()` only `PatchLimitsTest` from the base fails. The design asks for one case for each thing rule 18 names.

## The points to look at first

1. Every text for `messages.md` and the `data-model.md` parts of this slice is on the head word for word, checked line by line with a script. The only additions are the "Not built yet" marks. Rules 15 to 17 carry marks. Rule 18 describes code that exists. Each thing it names was refused by the decoder, shown by my breaks below. See finding 3 for the text outside rules 15 to 18. The session table rows of the design are not in this slice.
2. No frame made the CBOR decoder throw anything but `MessageDecodingException`: 4,929 frames with one value replaced by a wrong type or a bad item, and 600,000 random mutations and cuts. The JSON codec was not fuzzed.
   - Missing `revision`, `base` or `pending` is unreadable. Missing `nodes` or `lists` is read.
   - `base` larger than `revision` is read. No rule refuses it.
   - A run of 1,000,000 numbers (5,000,086 bytes) is read. 10,000 valid list entries are read. 10,000 entries with nothing to do are unreadable.
   - A repeated map key is read and the last value wins. Other messages use the same decoder.
   - A decoded and an unreadable `ScreenPatch` both end as `AnswerUnreadable` with the connection closed. Probed before and after acceptance for a bad frame and before acceptance for a good one. The delivery's own test covers a good one after acceptance.
   - The one hostile shape that costs more than its size is finding 1.
3. 1,000 `PatchNotApplied` before any screen and 1,000 with a frame out, half of them `Long.MIN_VALUE`, gave no reply and no `ProducerEvent`, and the acknowledgement still brought the next screen. The branch is `Unit`, so the work is the decode of a 31 byte frame. As the first frame it is not ignored: by reading `decodeFirstFrame`, it is refused like any frame that is not an `Introduce`. That is unchanged and not run.
4. `BuiltBytes` follows "The size rule". Exactly 8 MiB and exactly twice the screen are allowed, one byte more is not, and the tests cover both. A first frame of 0 bytes gets the 8 MiB limit (by reading the expression). A whole `Screen` above 8 MiB is within its own limit. The producer's `documentBytes` limit is for slice 5.
5. Example 1 of the design is 169 bytes of CBOR and 230 bytes of JSON. The design's "about 230 bytes" is the JSON size. The frame holds `type`, `revision`, `base`, `pending` and `nodes`. `lists` and the node's defaults are not written. A slot's `"nodes":[]` and a switcher's `[[],[]]` are written, since those fields have no default. The three JSON examples in `messages.md` decode and encode back to the same text (169, 410 and 234 bytes of CBOR). `PatchNotApplied` with revision 42 is 31 bytes.
6. `EveryMessage`, `ProducerWireMessage`, `ConsumerSession`, `Conversation`, `LoadClient` and `DeliveryContract` know the new messages. The other readers I found (`RecordingConnection`, `ConfirmedSizeOrderContractTest`, `ResizedAfterShowContractTest`, `FakeReplayConnection`) have an `else` branch or use `is` checks, so they need no change. `poc/` has its own protocol and does not use these messages.

## The checks of the task

1. Scope: the item brief's lines are done. 15 files, 595 lines added and 1 removed, nothing from "Out of scope".
2. Callers and readers: followed above. Finding 1 is what this turned up.
3. Proofs: throwaway probes in `core`, `consumer` and `producer` tests, all removed.
4. Breaks: 22 of my own, each turned a test red and was undone. Limit of 8 MiB alone, `<` for `<=`, sum in an `Int`, twice the screen alone, each check in `PatchChecks` that rule 18 names, `nodes` not written, `lists` not written, the consumer branch returning `null`, and the producer taking `PatchNotApplied` as `ScreenApplied`. I did not repeat "patch built in `toMessage()`" or the worker's red runs before the code.
5. Each code commit (`1f9cbd0`, `5184f2b`, `a9dc839`) alone ran `./gradlew :core:check :consumer:jvmTest :consumer:detekt :producer:test :producer:detekt :contract-tests:check :producer:compileLoadTestKotlin --continue --configuration-cache`: exit 1 each, and the only failure was `PublicSignatureMarkerTest`, the known fault of the base. The last commit changes only documents.
6. Rules: one line commit messages with no trailer, owner as author and committer. No em dash, `!!`, wildcard import, `synchronized`, `java.util.concurrent` or `@Suppress` in added lines.
7. Documents: findings 2 and 3. The worker's list for `system-architecture` and `docs/limitations.md` is left for later, as the brief says. T143 and T144 stay open.

Other commands on the head: `:producer-text-layoutlib:publish` with its init script, exit 0. `./gradlew -p samples/server build`, exit 0. `python3 .ai/scripts/check-links.py`, exit 0. `python3 .ai/scripts/sync-agents.py --check`, exit 0. The full check was not run again, as the run brief says. All Gradle runs used the Google mirror of Maven Central through an init script outside the repository.

## Security rules

- 1 and 2, encryption: not touched.
- 3, a hostile document never crashes the app: no crash found. Finding 1 is a stall.
- 4, unreadable version or message is refused: holds.
- 5, sessions are separate: no shared state added.
- 6, unknown action ids: not touched.
- 7, handshake values: not touched. `PatchNotApplied` sizes nothing.
- 8, logging: nothing logged.
- 9 and 10, secrets and names: none in the diff.

Skipped: everything that needs a device or an emulator.
