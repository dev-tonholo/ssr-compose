# Run report: 382-send-patches-session

## Result

The producer's session sends patches and handles `PatchNotApplied`. The work is on `feat/382/send-patches`. The last code commit is `069a158`.

Commits, from base `b83e9bb`:

1. `60a0a4f` test(producer): read a patch as a whole screen in the test clients
2. `5649dc0` feat(producer): send patches from the session
3. `069a158` feat(producer): send the screen whole when a patch is not applied

A new class, `ScreenOutbox`, holds the sending of screens: `ScreenEncoding`, `HeldDocument`, the whole screen that waits, and the matching of answers through `Measurements`. `Conversation` is at the detekt limit of 11 functions, so it could not take more.

## Commands

Every Gradle command ran with `--init-script` for an init script outside the repository that adds the Google mirror of Maven Central. Without it the build failed to resolve plugins (exit 1).

| Command | Exit |
|---|---|
| `./gradlew :producer:check --configuration-cache` before commit 1 | 0 |
| the same before commit 2 (first two tries: detekt `TooManyFunctions`, then `MaxLineLength`) | 1, 1, 0 |
| the same before commit 3 | 0 |
| `./gradlew :producer:test --tests '*ProducerSessionPatchTest' --rerun`, 20 times | 0, 20 times |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `069a158` | 1 |
| `./gradlew :contract-tests:jvmTest --rerun --no-build-cache`, with `ScreenOutbox` changed to always send whole, then undone | 0, 26 tests, 0 failed |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

`:producer:check` runs `loadHarnessTest`, which compiles `src/loadTest`, so no other task was needed.

## The full build

It failed in two tasks only. `:producer-text-layoutlib:test` has the one known failure of a run as root, `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". `:contract-tests:jvmTest` has 8 red tests of 26. The consumer of the base cannot read a patch. All 26 pass when the producer sends whole screens. The first line of every one of the 8 is `UncompletedCoroutinesError: After waiting for 1m, the test body did not run to completion`.

| Class | Test |
|---|---|
| `ChangingScreenContractTest` | given a shown screen, when a component enters while another always changes, then it is shown |
| `ChangingScreenContractTest` | given a shown screen, when a component changes once while another always changes, then it is shown |
| `ConfirmedShowContractTest` | given a slot component that grows from an effect, when its value changes, then content below is under it |
| `ConfirmedSizeOrderContractTest` | given a confirming size still waiting, when a newer one is measured, then it follows the acknowledgement |
| `DeclinedUpdateContractTest` | given a ticker that changes size on every update, when the consumer declines, then one correction is shown |
| `DeclinedUpdateContractTest` | given a declined pending frame, when the correction is shown, then the prepared form is not the shown one |
| `UpdateWindowContractTest` | given a report held on a shown frame, when it is handled, then the acknowledgement follows the report |
| `UpdateWindowContractTest` | given a producer that changes faster than a slow frame clock, when frames flow, then two never wait |

## Red before the code

| Test | Failure before the code |
|---|---|
| given a shown screen, when one text changes, then a patch from it is sent | `AssertionFailedError`: expected `ScreenPatch`, got `Screen` |
| given a declined patch, when the server changes, then the next patch starts from the shown revision | the same |
| given patches that add rows, when their bytes pass the size rule, then a whole screen is sent | the same |
| given a document over the limit reached by patches, when sent, then the screen is unavailable | the same |
| given a patch that waits for its answer, when the server changes ten times, then the screen is not rendered until the answer | the same |
| given a screen opened again, when it is sent, then it is whole | against an empty `openingScreen`: expected `Whole`, got `Patch` |
| given PatchNotApplied, when received, then the same revision is sent whole, and once | no frame in 3s |
| given a patch that is still leaving, when PatchNotApplied names it, then the whole screen follows it | no frame in 3s |
| given PatchNotApplied for a whole screen or another revision, when received, then nothing is sent | no frame in 3s, at its last assertion |
| given a whole screen that waits for the connection, when OpenScreen arrives, then only the new screen is sent | passed before the code. It only asserts that nothing more is sent, and nothing was sent whole then. |

## Red with each break

Each break was undone after its run.

| Break | Test that failed, and how |
|---|---|
| `ScreenOutbox` always gives no base | test 1: expected `ScreenPatch`, got `Screen` |
| `HeldDocument.acknowledged` ignores `shown` | declined patch: expected base 1, got 2 |
| `ScreenEncoding` does not add the patch bytes | size rule: expected `Screen`, got `ScreenPatch`. Over the limit: expected `ScreenUnavailable`. |
| `ScreenEncoding` drops the `documentBytes` check, so it never goes back to whole | the same two failures |
| `LiveScreen` renders while the window is full and holds back the frame | renders: expected `[0, 1]`, got `[0, 1, ..., 11]` |
| `openingScreen` keeps the base | opened again: expected `Whole`, got `Patch` |
| `HeldDocument.patchNotApplied` drops the `isPatch` check | once: expected no events. Whole or other revision: expected no events. |
| `ScreenOutbox.patchNotApplied` drops the revision comparison | whole or other revision: expected no events |
| the waiting screen goes out while `sending` runs | still leaving: expected no events. Waiting screen: expected `ScreenPatch`, got `Screen`. |
| `openingScreen` keeps the waiting screen | waiting screen: expected no events |

## Changed session test assertions

| Test | Change |
|---|---|
| none | |

Only the test clients changed: `ScreenClient.awaitScreen`, `LoadClient` and `LoadSession` read a patch through the new `FakeDeviceDocuments`.

## Choices the design does not settle

- The class is `ScreenOutbox`. The waiting whole screen is kept there as a `ScreenFrame.Sent` and encoded when the connection is free. Its name is that of the open screen.
- It is sent from one place in `Conversation.run`, after each handled input.
- A `ScreenApplied` for that revision that arrives while the whole screen waits does not drop it. Only a consumer that breaks the rules sends both, and it only affects its own picture.

## Questions, each with the choice taken

- The test "given a screen opened again" cannot fail in a session with the break "keep the base in open": a second opening has new node ids, so it is sent whole anyway, as the design says for its test 7. I test `ScreenOutbox` with the same ids on both sides. Nothing covers the one call of `openingScreen` in `Conversation.open` for its effect on the base. Is that enough?

## Noticed and not changed

- A whole screen after `PatchNotApplied` that is over a limit is refused by the same code path as every other one. It has no test of its own: a patch is only sent when the frames of its document are within `documentBytes`, so the whole screen is not larger.
- No test can tell whether `HeldDocument.patchNotApplied` marks the screen as whole, because the whole frame that is sent next replaces that record anyway.

## Skipped

- Anything on a device or emulator: there is none.
- The contract tests with both libraries, the texts, the ADR and the memory measurement: out of scope.
