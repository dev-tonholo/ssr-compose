Crew role: worker · Dispatched by: engineering-manager · Item: 382-patch-messages

# The two messages of a patch (#382 and #383, T143 and T144, slice 3, first pull request)

## Goal and why

The producer will send only what changed, in a `ScreenPatch`, and the phone answers `PatchNotApplied` when it cannot use one. This task adds both messages to `core`, the count of bytes a document was built from, and the contract texts. Until the next task, the consumer treats a `ScreenPatch` as unreadable and the producer ignores a `PatchNotApplied`.

## Size and reason

Medium. Small types, but they are the wire contract, and the texts have to match the code.

## Skills

`build-and-verify` for every build and test, `system-architecture` before you judge a boundary or a contract. Follow the rules in `common.md` on tests first, clean code and coroutines.

## Facts and decisions

- Base: commit 73fcb7ee8375d8736f62eff2c09f5846ecc26c83 on branch `feat/382/document-patch`. Your branch: `feat/382/patch-messages`. That base already has `DocumentPatch`, `ChildListPatch`, `Splice` and `Places` with their checks in `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/DocumentPatch.kt`. `IndexedDocument` and `PatchDoesNotFitException` are written by somebody else at this moment. Do not write them.
- The design is `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`. The owner approved it and said yes to the code on 2026-12-24. Read whole: "The two messages", "Limits" with "The size rule", "Slice 3" and "Texts for the contracts". The design decides. If the code cannot follow it, stop and report.
- Since the design was written, the wire became CBOR only (ADR 0042). `JsonMessageCodec` is only a debugging form now. The design's first note under "Slice 3" names it. Today the same trap is in `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/internal/VersionedMessageCodec.kt`: `decodeProducerMessage` calls `toMessage()` outside the `catch` of `CborWireFormat.decode`. So build the `DocumentPatch` in the constructor of the wire form, where an `IllegalArgumentException` becomes a `MessageDecodingException`. Test 9 must run through `MessageCodec.cbor()`.
- `ProducerMessage.ScreenPatch(revision, base, pending, content: DocumentPatch)`. On the wire `nodes` and `lists` are at the same level as `revision`, as in `ProducerWireMessage`. Empty lists are left out on the wire, as other defaults are.
- `ConsumerMessage.PatchNotApplied(revision)`.
- `BuiltBytes(screen: Long, patches: Long = 0)` in `core`, package `message`, as the design gives it: `total`, `isWithinLimit` (at most 8 MiB, or twice `screen` when that is more) and `plusPatch(frameBytes: Int)`.
- All public types carry `@InternalSsrComposeApi`.
- `ConsumerSession` (`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSession.kt:239`) takes a `ScreenPatch` as unreadable for now, also before acceptance, through the same way as another message it cannot use. `Conversation.receive` in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Conversation.kt` gets one branch that ignores `PatchNotApplied`.
- Other places that list every message must know the two new ones: search for `EveryMessage` in `core/src/commonTest`, `DeliveryContract.kt` in `samples/server/src/test`, and every `when` over `ProducerMessage` or `ConsumerMessage` in the repository, `samples/` too, which is a build of its own.

## Files to change

- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/`: new `BuiltBytes.kt`; `ProducerMessage.kt`, `ConsumerMessage.kt`, `internal/ProducerWireMessage.kt`.
- `ConsumerSession.kt` and `Conversation.kt`, one branch each.
- Tests: `core/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/message/ScreenPatchMessageTest.kt` and `BuiltBytesTest.kt`, and one session test each for the consumer and the producer branch.
- Texts, word for word from "Texts for the contracts": `specs/001-consumer-catalog-bridge/contracts/messages.md` (all but "Release performance evidence") and in `data-model.md` the section "DocumentPatch" and the list of public types. The row `ScreenPatch` and the rules 15 and 16 end with "Not built yet (T143).", and rule 17 ends with "The producer's part is not built yet (T143).". Rule 17's consumer part is not built either until the next task, so write "Not built yet (T144)." there and name it in the report. Where the design's text shows JSON, follow what `messages.md` does today for its other examples.

## Example

```kotlin
ProducerMessage.ScreenPatch(
    revision = 42,
    base = 41,
    pending = false,
    content = DocumentPatch(nodes = listOf(text1014)),
)
```

goes out as one CBOR map with `type` handled as for `Screen`, and `revision`, `base`, `pending`, `nodes`. Read back it equals the message. The same frame with a child inside a node of `nodes` throws `MessageDecodingException`. `BuiltBytes(screen = 5 MiB).plusPatch(4 MiB)` is within the limit, since 9 MiB is less than twice 5. `BuiltBytes(screen = 1 MiB, patches = 7 MiB).plusPatch(1)` is not.

## Commands

- `./gradlew :core:check` while you work. A pass is exit 0.
- `./gradlew :core:check :consumer:jvmTest :consumer:detekt :producer:test :producer:detekt :contract-tests:check` on each commit that changes code.
- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, then `./gradlew -p samples/server build`, once on the last commit.
- The full check of `common.md` once, on the last code commit.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

- `ScreenPatchMessageTest`: both messages read back equal through CBOR; one case for each thing that rule 18 calls unreadable, each with its own break; a frame nested deeper than 128 levels is refused.
- `BuiltBytesTest`: a `Screen` of 5 MiB with patches of 4 MiB is allowed, and the test turns red when the limit is 8 MiB alone. No sum overflows with the largest `Int` as a frame length.
- A `ScreenPatch` that reaches today's consumer ends the conversation as an unreadable answer. A `PatchNotApplied` that reaches the producer changes nothing.
- Each test was seen red before the code, and red again with a break. Give the failed assertion of each in the report.
- `python3 .ai/scripts/check-links.py` exits 0. At most 1,200 changed lines.

## What could go stale

`specs/001-consumer-catalog-bridge/contracts/messages.md` lists the messages in two tables. `docs/` and `.ai/skills/system-architecture/SKILL.md` name `Screen` and `ScreenApplied`: read each place and report what the patch will change there, but leave those files alone. T143 and T144 stay open.

## Out of scope

`IndexedDocument`, applying a patch, `SessionDocuments`, `ReportQueue`, `SessionState`, `HeldDocument`, sending a patch, `docs/limitations.md`, the skill and the ADR.

## When stuck

Two tries on the same problem, then stop and write what you saw into the report.

## Report

As `common.md` says, `crew/report-382-patch-messages`.
