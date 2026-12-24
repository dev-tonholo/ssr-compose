Crew role: worker · Dispatched by: engineering-manager · Item: 382-patch-contract

# Both sides together: patches between server and app (#382, T143, slice 5, second pull request, second half)

## Goal and why

The producer sends patches and the consumer applies them. Each side has its own tests. This task proves with both libraries together that the phone ends with the same document as the server, and it brings every text in the repository up to date.

## Size and reason

Complex, about 900 changed lines, most of them tests and texts. A test that passes for the wrong reason would hide a screen that shows old content.

## Skills

`build-and-verify` for every build and test, `system-architecture` before you judge a boundary or a contract. Follow the rules in `common.md` on tests first, clean code and coroutines.

## Facts and decisions

- Base: commit `baa92f3d2` on branch `crew/join-patches` (`git fetch origin crew/join-patches:refs/remotes/origin/crew/join-patches`). Your branch: `feat/382/patch-contract`. The base has a producer session that sends a `ScreenPatch` and answers `PatchNotApplied` with the whole screen, and a consumer that applies a patch.
- The design is `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`. The owner approved it and said yes to the code on 2026-12-24. Read whole: "Data flow", "What the device holds", "Limits", "Slice 5" and "Texts for the contracts". The design decides. If the code cannot follow it, stop and report.
- The tests of `contract-tests` that fail on the base, and why, are in the report `git show origin/crew/report-382-send-patches-session:cloud-report.md`.
- Tests 2, 3, 5, 6, 8, 9 and 16 of the table in "Slice 5" are yours. The paragraph under the table says how tests 3, 8 and 16 are set up. Tests 1, 4, 7, 10 to 15 and 17 exist in `producer`.

## Files to change

- New `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ScreenPatchContractTest.kt`, and a second file when it gets long. Use `ContractSupport.kt` and `RecordingConnection.kt` there.
- Tests that expect a `Screen` for each update: `ChangingScreenContractTest`, `UpdateWindowContractTest`, `ConfirmedShowContractTest`, `DeclinedUpdateContractTest` and others that decode frames. Write one helper that turns the frames of a session back into whole documents, so that their assertions stay as they are. `ScreenClient` in `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/SessionScreenFixtures.kt` does that for the producer: when both need the same code, put it into `core-testing`. If an assertion must change, name it in the report with the reason.
- Texts, word for word from "Texts for the contracts": "Release performance evidence" in `messages.md`, "Session" in `data-model.md`, `docs/limitations.md`, `.ai/skills/system-architecture/SKILL.md`, and the ADR with the next free number and a row in `docs/adr/README.md`. The ADR stays `Proposed`: the owner accepts it with the pull request. Leave each `<...>` of the text open and list them in the report: the engineering manager has the figures.
- The marks "Not built yet (T143)" and "The producer's part is not built yet (T143)" go away in `messages.md`. The first paragraph of the design says what is built: only the phone run of slice 6 is open. Search `T143` and `T144` in `specs/`, `docs/` and `.ai/`.

## Example

The phone shows revision 41 and the server changes one text. The session sends `ScreenPatch(revision = 42, base = 41, ...)`. The phone had replaced its screen with a problem, so it answers `PatchNotApplied(42)`. The session sends `Screen(revision = 42, ...)` whole. The phone shows it and answers `ScreenApplied(42, shown = true)`. The next change is a patch from 42. A second `PatchNotApplied(42)` at any point after the first sends nothing.

## Commands

- `./gradlew :contract-tests:jvmTest --tests '*ScreenPatchContractTest'` while you work. A pass is exit 0.
- `./gradlew :core-testing:check :producer:test :consumer:jvmTest :contract-tests:check` on each commit.
- `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish`, then `./gradlew -p samples/server build`, once on the last commit.
- The full check of `common.md` once, on the last code commit.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

- Tests 2, 3, 5, 6, 8, 9 and 16 have the names of the design. Each is red with the break the table names. Give the failed assertion of each. They come after the code, so the break is their proof.
- Tests 3 and 8 use a report that the rate limit holds back.
- Test 8 runs with fixed seeds and in under 10 seconds.
- At most 1,200 changed lines, texts included. If it gets larger, stop and say where to cut it.

## What could go stale

`quickstart.md` and `README.md` where they say that each update sends the whole screen. `docs/adr/0039-*`: the new ADR amends it, so add the link back that the blueprint `.ai/blueprints/` for a decision record asks for.

## Out of scope

The memory measurement with the load test (the engineering manager runs it), the phone run of slice 6, `tasks.md`, and every file under a `main` or `commonMain` folder. When a test shows a fault in one of them, report it and leave the test red.

## When stuck

If a contract test shows that the two sides hold different documents, do not work around it. Report the seed, the two documents cut down to the part that differs, and which side is wrong by the design.

## Report

As `common.md` says. Name each choice you made that the design does not settle.
