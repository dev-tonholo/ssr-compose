Crew role: worker · Dispatched by: engineering-manager · Item: 382-held-document

# What the server keeps to send only what changed (#382, T143, slice 5, first pull request)

## Goal and why

The producer will send a `ScreenPatch` in place of a whole `Screen`. For that a session must know what the phone shows, and must decide for each frame: a patch, or the whole screen. This task adds the two classes that do it. Nothing calls them yet; the next task puts them into the session.

## Size and reason

Medium. Two small classes, but a wrong base means a wrong picture on the phone.

## Skills

`build-and-verify` for every build and test, `system-architecture` before you judge a boundary. Follow the rules in `common.md` on tests first, clean code and coroutines.

## Facts and decisions

- Base: commit f814ce6acaf50f0aef1fc8036d661b0d29f8d865 on branch `feat/382/find-changes`. Your branch: `feat/382/held-document`. The base has `DocumentPatch`, `IndexedDocument` and `PatchDoesNotFitException` in `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/`, `BuiltBytes`, `ProducerMessage.ScreenPatch` and `ConsumerMessage.PatchNotApplied` in `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/`, and `changesBetween(base, next): DocumentPatch?` in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/DocumentDiff.kt`.
- The design is `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`. The owner approved it and said yes to the code on 2026-12-24. Read whole: "Data flow", "Producer" with "What the producer holds more", "When the whole screen is sent", "The size rule" and "Slice 5". The design decides. If the code cannot follow it, stop and report.
- `HeldDocument` keeps the base (revision, `IndexedDocument`, `BuiltBytes`, font version) and the document sent last (the same, plus `pending` and whether it left as a patch). It has no lock: one session uses it, from the session's context.
- It answers these events: a frame was sent; it was acknowledged with `shown = true`; it was acknowledged with `shown = false`; the device could not use the patch; the screen was opened again, closed or refused.
  - `shown = true`: the sent document becomes the base, in its confirmed form when it was pending. The confirmed form is one more `patched` with a `nodes` entry with `measured = true` and empty slots for each component that was not measured. The old base goes away.
  - `shown = false`: the base stays. The bytes of the sent document go away with it.
  - The patch did not fit: there is no base, and the sent document counts as whole from now on, so a second answer of this kind changes nothing. Give the caller what it needs to send the same revision whole: document, revision, pending, font version.
  - Opened again, closed or refused: there is no base and no sent document.
- `ScreenEncoding` takes the new frame and the base and gives one of three: a patch frame, a whole frame, or a refusal with a reason. Each of the first two carries its bytes and its `BuiltBytes`. The six reasons to send whole are the table "When the whole screen is sent".
- Today's refusals stay as they are, in `Conversation.refusalFor`: over `documentBytes`, and nested deeper than `MAX_NESTING_DEPTH`. They hold for the whole frame only. A patch frame that breaks one of them leads to the whole screen and not to a refusal.
- The check before sending: put the patch on the base with `IndexedDocument.patched` and compare the result with the new document, and the names of the slots in order for each component. Not equal, or `PatchDoesNotFitException`: send whole. Catch only that exception.
- The finder is a constructor parameter with `::changesBetween` as its default, so that test 13 can give a wrong one.
- The `IndexedDocument` of the patched result is what the sent document keeps. Do not index the new document a second time.
- `BuiltBytes`: a whole frame starts with its length. A patch is the base's bytes plus its frame. A patch may go only when `isWithinLimit` holds and the total is at most `documentBytes`.
- Input is large: 10,000 rows is a real screen.
- Two slots that only swapped their order: today nothing is sent for that, and it stays so. `changesBetween` gives a patch with the component in `nodes` for it, so the session never asks `ScreenEncoding` for a document that `FrameNumbering` calls equal. Check that this is true and say where in the report.
- `PlainPatch.kt` in the producer's tests goes away now. Its one function `withPatch` is replaced by `IndexedDocument.patched` in `DocumentDiffTest`. It accepts entries that the design refuses, so the tests get stricter.
- The phone gate of slice 1 passed on 2026-12-24: one changed text on 1,000 rows is decoded and applied in 10.9 ms at the 95th percentile on the Moto G6, and the limit was 30 ms. That leaves the design's 20 ms for the indexes of the device.
- The history of the base will be cleaned later without a change of its files. Put your commits on the base as it is and do not rewrite or repair the commits below yours.

## Files to change

- New: `HeldDocument.kt` and `ScreenEncoding.kt` in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/`.
- Deleted: `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/testing/PlainPatch.kt`, with its use in `DocumentDiffTest.kt`.
- New: `HeldDocumentTest.kt` and `ScreenEncodingTest.kt` in `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/`.
- `refusalFor` may move out of `Conversation.kt` into `ScreenEncoding.kt`, with `Conversation` calling it there. Nothing else of `Conversation` changes.

## Example

The base is revision 41, whole, 300,000 bytes. Revision 42 changes one text: a patch of 230 bytes goes out with `BuiltBytes(screen = 300_000, patches = 230)`. The answer is `shown = false`. Revision 43 changes the same text again: the patch starts from 41, and its bytes are 300,000 plus its own frame, without the 230. The answer is `shown = true`, so 43 is the base.

## Commands

- `./gradlew :producer:test --tests '*HeldDocumentTest' --tests '*ScreenEncodingTest'` while you work. A pass is exit 0.
- `./gradlew :producer:test :producer:detekt` on each commit.
- The full check of `common.md` once, on the last code commit.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

- Tests 4, 7 and 12 to 15 of the table in "Slice 5", with the names of the design. Each was seen red before the code and red again with the break the table names. Give the failed assertion of each.
- One test for each of the six rows of "When the whole screen is sent" that those tests do not cover.
- One test that a second "patch did not fit" for the same revision gives nothing to send.
- One test that the confirmed form of a pending document equals the document with every component measured, with a component inside a slot of another one.
- At most 1,200 changed lines.

## What could go stale

Nothing names these classes yet. Leave `tasks.md` and the contract texts as they are.

## Out of scope

Calling the two classes from `Conversation` or `Measurements`, the texts, the load test, and every file of `core`, `core-testing` and `consumer`.

## When stuck

If `core` lacks something the design says it has, stop and report the signature you need. Do not add it.

## Report

As `common.md` says. Name each choice you made that the design does not settle.
