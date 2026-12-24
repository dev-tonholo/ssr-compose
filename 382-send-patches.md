Crew role: worker · Dispatched by: engineering-manager · Item: 382-send-patches

# The server sends patches (#382, T143, slice 5, second pull request)

## Goal and why

From here on an update of a screen carries only what changed. `HeldDocument` and `ScreenEncoding` exist; this task puts them into the session, handles `PatchNotApplied`, and proves with both libraries together that the phone ends with the same document as the server.

## Size and reason

Complex. The session has several things in flight at once: a frame that is still leaving, an answer, a report, a new `OpenScreen`.

## Skills

`build-and-verify` for every build and test, `system-architecture` before you judge a boundary or a contract. Follow the rules in `common.md` on tests first, clean code and coroutines.

## Facts and decisions

- Base: commit BASE_COMMIT. Your branch: `feat/382/send-patches`. The base has `HeldDocument` and `ScreenEncoding` in the producer, and a consumer that applies a `ScreenPatch` and answers `PatchNotApplied`.
- The design is `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`. The owner approved it and said yes to the code on 2026-12-24. Read whole: "Data flow", "What the device holds", "Limits", "Slice 5" and "Texts for the contracts". The design decides. If the code cannot follow it, stop and report.
- `Conversation.sendScreen` (`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Conversation.kt`) builds a `ProducerMessage.Screen`, encodes it and refuses it when it is too large or nested too deeply. `ScreenEncoding` takes that over.
- `Measurements.applied` decides whether an answer names the revision that waits (`revisionAwaitingAcknowledgement`). `HeldDocument` hears only of such an answer, and also of one that the scene then ignores.
- `PatchNotApplied` is taken only for the unacknowledged frame, and only when that frame was a patch. Then the same document goes out as a whole `Screen` with the same revision, once. It does not go to the scene. The revision still waits for its `ScreenApplied`.
- While `sending` still runs, the whole screen waits in a field next to `latestOpenWhileSending`. A waiting `OpenScreen` or a closed screen drops it. `Measurements.sending` is not called again for it.
- `PatchNotApplied` is untrusted: any other revision, a second one, one before any screen, is ignored with no report, in constant time.
- `reject`, `open` and `close` drop the base.
- `LiveScreen`, `ReportApplier`, `FrameNumbering` and `SendWindow` do not change. Finding, checking and encoding run in the session's context and never on the scene thread.

## Files to change

- `Conversation.kt` and `Measurements.kt`.
- Tests: new `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/ProducerSessionPatchTest.kt` and `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ScreenPatchContractTest.kt`.
- Tests that expect a `Screen` for each update: `UpdateWindowContractTest`, `ConfirmedShowContractTest`, `DeclinedUpdateContractTest` and the session tests that decode frames. Write one helper that turns the frames of a session back into whole documents, so that their assertions stay as they are. If an assertion must change, name it in the report with the reason.
- Texts, word for word from "Texts for the contracts": "Release performance evidence" in `messages.md`, "Session" in `data-model.md`, `docs/limitations.md`, `.ai/skills/system-architecture/SKILL.md`, and the ADR with the next free number and a row in `docs/adr/README.md`. The ADR stays `Proposed`: the owner accepts it with the pull request. Leave each `<...>` of the text open and list them in the report: the engineering manager has the figures.
- The marks "Not built yet (T143)" go away in `messages.md`. Search `T143` in `specs/`, `docs/` and `.ai/`.

## Example

The phone shows revision 41 and the server changes one text. The session sends `ScreenPatch(revision = 42, base = 41, ...)`. The phone had replaced its screen with a problem, so it answers `PatchNotApplied(42)`. The session sends `Screen(revision = 42, ...)` whole. The phone shows it and answers `ScreenApplied(42, shown = true)`. The next change is a patch from 42. A second `PatchNotApplied(42)` at any point after the first sends nothing.

## Commands

- `./gradlew :producer:test --tests '*ProducerSessionPatchTest'` and `./gradlew :contract-tests:jvmTest --tests '*ScreenPatchContractTest'` while you work. A pass is exit 0.
- `./gradlew :core:check :producer:test :producer:detekt :consumer:jvmTest :contract-tests:check` on each commit.
- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, then `./gradlew -p samples/server build`, once on the last commit.
- The full check of `common.md` once, on the last code commit.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

- Tests 1 to 3, 5, 6, 8 to 11, 16 and 17 of the table in "Slice 5", with the names of the design and in the module the design names. Each was seen red before the code and red again with the break the table names. Give the failed assertion of each.
- Tests 3 and 8 use a report that the rate limit holds back. Test 17 counts how often the scene renders, not the frames.
- Test 8 runs with fixed seeds and in under 10 seconds.
- One more test: `PatchNotApplied` while the patch is still leaving. The whole screen goes after it, and an `OpenScreen` that arrives in between drops it.
- At most 1,200 changed lines, texts included. If it gets larger, stop and say where to cut it.

## What could go stale

`quickstart.md` and `README.md` where they say that each update sends the whole screen. `docs/adr/0039-*`: the new ADR amends it, so add the link back that the blueprint `.ai/blueprints/` for a decision record asks for.

## Out of scope

The memory measurement with the load test (the engineering manager runs it), the phone run of slice 6, `tasks.md`, and every file of `core/src/commonMain` and `consumer/src/commonMain`.

## When stuck

If a contract test shows that the two sides hold different documents, do not work around it. Report the seed, the two documents cut down to the part that differs, and which side is wrong by the design.

## Report

As `common.md` says. Name each choice you made that the design does not settle.
