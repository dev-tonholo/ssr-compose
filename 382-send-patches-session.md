Crew role: worker · Dispatched by: engineering-manager · Item: 382-send-patches-session

# The producer's session sends patches (#382, T143, slice 5, second pull request, first half)

## Goal and why

From here on an update of a screen carries only what changed. `HeldDocument` and `ScreenEncoding` exist and nothing calls them. This task puts them into the session and handles `PatchNotApplied`. The tests with both libraries, the texts and the ADR are a task of their own, after the consumer can apply a patch. Another worker does the consumer now.

## Size and reason

Complex, about 600 changed lines. The session has several things in flight at once: a frame that is still leaving, an answer, a report, a new `OpenScreen`.

## Skills

`build-and-verify` for every build and test, `system-architecture` before you judge a boundary. Follow the rules in `common.md` on tests first, clean code and coroutines. If you have them: `kotlin-coroutines-guidance` and `write-clean-code`.

## Facts and decisions

- Base: commit `b83e9bbe0de1b73dab62ee4f021b909da5963c85` on branch `crew/base-383` (`git fetch origin crew/base-383:refs/remotes/origin/crew/base-383`). Your branch: `feat/382/send-patches`.
- The design is `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`. The owner approved it and said yes to the code on 2026-12-24. Read whole: "Data flow" with "Producer" and "What the producer holds more", "The size rule", "A hostile consumer" and "Slice 5". The design decides. If the code cannot follow it, stop and report.
- `S` is `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session`.
- `S/HeldDocument.kt` has `base`, `sent(screen)`, `acknowledged(shown)`, `patchNotApplied()` (the `ScreenFrame.Sent` to send whole, or null) and `clear()`. `S/ScreenEncoding.kt` has `encode(name, frame, base)`, which gives `EncodedScreen.Patch`, `Whole` or `Refused(reason)`. Change them only when the session shows that something is missing, and say so in the report.
- `Conversation.sendScreen` (`S/Conversation.kt`) builds a `ProducerMessage.Screen`, encodes it and refuses it when it is too large or nested too deeply. `ScreenEncoding` takes all of that over, and `Conversation` no longer does it.
- `Measurements.applied` (`S/Measurements.kt`) decides whether an answer names the revision that waits (`revisionAwaitingAcknowledgement`). `HeldDocument` hears only of such an answer, and also of one that the scene then ignores.
- `PatchNotApplied` is taken only for the unacknowledged frame, and only when that frame was a patch. Then the same document goes out as a whole `Screen` with the same revision, once. It does not go to the scene. The revision still waits for its `ScreenApplied`.
- While `sending` still runs, that whole screen waits in a field next to `latestOpenWhileSending`. A waiting `OpenScreen` or a closed screen drops it. `Measurements.sending` is not called again for it, since the revision and the components are the same.
- `PatchNotApplied` is untrusted: any other revision, a second one, one before any screen, is ignored with no report, in constant time.
- When the whole screen that follows `PatchNotApplied` is over a limit, the screen is refused as every other one that cannot be sent.
- `reject`, `open` and `close` drop the base.
- `LiveScreen`, `ReportApplier`, `FrameNumbering` and `SendWindow` do not change. Finding, checking and encoding run in the session's context and never on the scene thread (ADR 0021).

## Files to change

- `S/Conversation.kt` and `S/Measurements.kt`. `Conversation` is long already. When it would grow by more than about 30 lines, put the sending of screens (encoding, `HeldDocument`, the whole screen that waits) into a class of its own in `S`, with one clear job.
- New `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/ProducerSessionPatchTest.kt`. Use `ScreenClient`, `withClient`, `screenProducer` and `FakeConnection` of `SessionScreenFixtures.kt` there.
- Session tests in `producer/src/test` that expect a `ProducerMessage.Screen` for each update. `ScreenClient.awaitScreen()` in `SessionScreenFixtures.kt` is their one place: let the client hold the last shown document, put a patch on it with `IndexedDocument.patched`, and give a whole `ProducerMessage.Screen`, so that every assertion stays as it is. The confirmed form counts: a document that was sent pending and answered with `shown = true` is held with every component measured and is the base of the next patch. If an assertion must change, name it in the report with the reason.
- `producer/src/loadTest`: `LoadClient.kt` has a branch for `ScreenPatch` that reports a problem ("got a patch, which no producer sends yet"). It must now count a patch as an update and answer it. Read how it uses the content of a `Screen`. When it needs the whole document, use the same way as the tests. Do the same for `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/animation/LoadSession.kt`.

## Example

The phone shows revision 41 and the server changes one text. The session sends `ScreenPatch(revision = 42, base = 41, ...)`. The phone had replaced its screen with a problem, so it answers `PatchNotApplied(42)`. The session sends `Screen(revision = 42, ...)` whole. The phone shows it and answers `ScreenApplied(42, shown = true)`. The next change is a patch from 42. A second `PatchNotApplied(42)` at any point after the first sends nothing.

## Tests, each red first and red again with its break

The table of "Slice 5" in the design has the names and breaks of 1, 10, 11 and 17. Write these four, and:

| Test name | Break that must make it fail |
|---|---|
| `given PatchNotApplied, when received, then the same revision is sent whole, and once` | send it each time it is asked for |
| `given a patch that is still leaving, when PatchNotApplied names it, then the whole screen follows it` | send at once, or drop the message while `sending` runs |
| `given a whole screen that waits for the connection, when OpenScreen arrives, then only the new screen is sent` | keep the waiting screen |
| `given a declined patch, when the server changes, then the next patch starts from the shown revision` | make the declined one the base |
| `given PatchNotApplied for a whole screen or another revision, when received, then nothing is sent` | drop one of the two comparisons, one break each |
| `given a screen opened again, when it is sent, then it is whole` | keep the base in `open` |

Test 17 counts how often the scene renders, not the frames. `ProducerSessionWindowTest` has a close one.

## Commands

- `./gradlew :producer:test --tests '*ProducerSessionPatchTest' --configuration-cache` while you work. A pass is exit 0.
- `./gradlew :producer:check --configuration-cache` before each commit. Look with `./gradlew :producer:tasks --all` for the task that compiles `src/loadTest`, and run it too.
- `./gradlew build -x functionalTest --continue --configuration-cache` once, on the last code commit. `:contract-tests:jvmTest` will have red tests, since the consumer of the base cannot read a patch. List them by name with the first line of each failure. Any other red test is yours, except the known one of a run as root: `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache".
- `python3 .ai/scripts/check-links.py`

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

- The ten tests exist. Give the failed assertion of each, red before the code and red with its break.
- The new test class passes 20 times in a row.
- Two to four commits. Each compiles and passes `:producer:check` alone.
- The report has one table: each session test whose assertion changed, or "none".

## What could go stale

The KDoc of `Conversation`, `Measurements`, `HeldDocument` and `ScreenEncoding`: "Nothing calls them yet" or words about whole screens only. Correct what is wrong now, short.

## Out of scope

`consumer`, `core/src/commonMain`, `contract-tests`, every text in `specs/`, `docs/` and `.ai/`, the ADR, the memory measurement with the load test, `tasks.md`. No event for the server developer.

## When stuck

Two tries on the same problem, then stop and write what you saw into the report.

## Report

As `common.md` says, `crew/report-382-send-patches-session`. Name each choice you made that the design does not settle.
