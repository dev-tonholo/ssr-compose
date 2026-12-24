Crew role: worker · Dispatched by: engineering-manager · Item: 382-held-document-repair

# Hold less memory for the document the device shows (#382, repair of slice 5, first pull request)

## Goal and why

A server keeps one `HeldDocument` for each open screen, and a server can have 10,000 of them. A review measured that it keeps more than the design says. This repair brings the memory down to one document and one index per session, and closes two gaps in the tests.

## Size and reason

Small, about 60 changed lines. The reviewer already tried the first fix.

## Skills

`build-and-verify` for every build and test. Follow the rules in `common.md` on tests first and clean code.

## Facts and decisions

- Base: `feat/382/held-document` at `b0863dae053fc61bd99f3ce1f821acd3fb689660`. Your branch: `fix/382/held-document`, from that commit.
- The review: `git show origin/crew/report-382-held-document-review:cloud-report.md`. Read findings 1 to 3 and point 5.
- The design: `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`, section "What the producer holds more". After `shown = true` the session holds the document it sent last and the maps of its index, and no second document.
- Files: `HeldDocument.kt` and `ScreenEncoding.kt` in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/`, and `HeldDocumentTest.kt` and `ScreenEncodingTest.kt` in the test folder of the same package.

The four points:

1. `HeldDocument.latest` keeps the whole `EncodedScreen.Sendable`, and with it `frame: ByteArray`, until the device answers. Nothing reads those bytes again. Keep only what is read later: the `HeldScreen`, `pending`, and whether it left as a patch. That also replaces the separate `isLatestPatch`.
2. `ScreenEncoding.encoded` keeps the result of `base.patched(...)` as the document of the new `HeldScreen`. Its unchanged nodes are the old objects, while `FrameNumbering` holds the new document with new ones. So a session holds two whole documents after each patch, about 305 KB more on a screen of 1,000 rows. `checked` already proves that both are equal, slot order included. So index the new document, `IndexedDocument.of(document = frame.document)`, only when a patch is really sent, and let the patched copy go.
3. No test reads `pending` of the patch message. With `pending = false` written into `ProducerMessage.ScreenPatch`, every test stays green.
4. No test is on the exact border of `documentBytes` for a patch: with `<` in place of `<=` every test stays green.

## Files to change

Only the four files above.

## Tests

| Test | Break that must make it fail |
|---|---|
| `given a patch that was sent, when it is shown, then the base holds the new document itself` in `HeldDocumentTest`, with `assertSame` on the document of the frame that was not pending | keep the patched copy |
| the test `given a base, when one text changes, then a patch from it is encoded`, now with a pending frame, and the assertion that `message.pending` is true | write `pending = false` |
| `given a patch that fills the document limit exactly, when sent, then it stays a patch`, and one byte less for the limit gives the whole screen | `<` in place of `<=` |

Point 1 is a change of structure with no behaviour to test. Do not write a test that reads private fields or measures the heap. Say in the report that the existing tests stay green.

## Example

A screen of 1,000 rows is shown as revision 41. The producer sends a patch for revision 42 with `pending = false`, and the device shows it. `held.base.indexed.document` is then the same object as the `document` of the `ScreenFrame.Sent` with revision 42.

## Commands

- `./gradlew :producer:test --tests '*HeldDocumentTest' --tests '*ScreenEncodingTest' --configuration-cache` while you work
- `./gradlew :producer:test :producer:detekt --configuration-cache` on each commit
- No full check. The engineering manager runs it on the joined branch.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

- One commit for each point, or one for 1 and one for 2 with the tests of 3 and 4 in a third. Each builds and passes alone.
- Each test was seen red with its break. Give the failed assertion.
- Every existing test passes without a change of what it asserts, apart from the added assertion.

## What could go stale

The KDoc of `HeldDocument` and `HeldScreen`. Read both, change them only when a sentence is wrong.

## Out of scope

`Conversation.kt`, `Measurements.kt`, `FrameNumbering.kt`, `core`, `consumer`, every text in `specs/` and `docs/`.

## When stuck

Two tries on the same problem, then stop and write what you saw into the report. If a test shows that the new document and the patched one differ in something that `checked` does not compare, stop and report it: that would be a fault of the check.

## Report

As `common.md` says, `crew/report-382-held-document-repair`. Verdict: DONE, PARTLY DONE or BLOCKED.
