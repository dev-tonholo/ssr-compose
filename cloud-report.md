DONE

Repair of `feat/383/patch-session` from `10cdbeed323e4833aa91db2f70f2a38463fff778`. Branch `fix/383/patch-session`, last code commit `a49bd8e`.

## What was done

Six tests for the rules in findings 1 and 2 of the review, and the KDoc nit of finding 4. No behaviour changed.

- `4cf5ad5` test(consumer): hold the order of patches and frames
- `a49bd8e` docs(consumer): say that a replaced document drops PatchNotApplied

Tests 1, 2, 5 and 6 are in the new `ConsumerSessionPatchOrderTest.kt`. Tests 3 and 4 are in `ConsumerSessionPatchChangesTest.kt`. `PatchSessionValues.kt` has a new `offerPatch`, which delivers a patch without handling the frame before it. `deliverPatch` now uses it.

`git diff 10cdbeed3 -- consumer/src/commonMain` shows KDoc lines only, in `SessionDocuments.kt`.

Two test names differ from the brief, because the brief's names passed 120 characters:

- test 4: `given a pending patch that changes a component, when held aside, then it is in the changed ids`
- test 6: `given a refusal and an acknowledgement waiting, when the connection frees, then PatchNotApplied goes first`

## Commands

All Gradle commands had `-I <init script outside the repository>`, which points Maven Central at its Google mirror.

| Command | Exit |
|---|---|
| `./gradlew :consumer:jvmTest --tests '*ConsumerSessionPatch*' --configuration-cache` without the init script | 1, plugin artifacts did not resolve |
| the same with the init script, on the base code with the new tests | 0 |
| the same, once with each of the six breaks | 1 each |
| `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt --configuration-cache` on `4cf5ad5` | 0 |
| the same on `a49bd8e` | 0 |
| `./gradlew :consumer:jvmTest --rerun --tests '*ConsumerSessionPatch*' --configuration-cache`, 20 times on `a49bd8e` | 0 all 20 times, 23 tests each |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Red output per break

Each test passes on the base code, so its red run is the run with its break. Each break was undone by the reverse edit.

| Break | Failed test | Assertion |
|---|---|---|
| 1. no `awaitHandled` line in `onPatch` | test 1 | `assertEquals(expected = BASE_REVISION, actual = shownWhileUnhandled)`: expected 41, was 43 |
| 1, same run | test 2 | `assertEquals(expected = PATCH_REVISION, actual = shownWhileUnhandled)`: expected 43, was 44 |
| 2. no `previousScreenRevision = message.revision` in `onPatch` | test 2 | `assertEquals(expected = PATCH_REVISION, actual = shownWhileUnhandled)`: expected 43, was 44 |
| 3. `holdAside` does not call `countedFromShown` | test 3 | `leftComponentIds`: expected `[11]`, was `[]` |
| 4. `changedIds` is always empty | test 4 | `pending.changedIds`: expected `[2]`, was `[]` |
| 5. `ReportQueue.clear` keeps the refusal | test 5 | `harness.refusals()`: expected `[]`, was `[PatchNotApplied(revision=43)]` |
| 6. refusal branch below the acknowledgement branch | test 6 | expected `[PatchNotApplied(43), ScreenApplied(42)]`, was `[ScreenApplied(42), PatchNotApplied(43)]` |

## Skipped

- The full check, as the brief says.
- Device steps. There is no device.
- `kotlin-coroutines-guidance` and `design-behavior-tests` are not on this machine.

## Noticed and not changed

- Finding 3 of the review stays, as the brief says.
- The other nit of finding 4, the sentence in `DocumentChanges.kt:5` about who builds instances, is not in the brief and stays.

## Open questions

None.
