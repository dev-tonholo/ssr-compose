PASS

Review `small-third-recheck-review` of `fix/88/first-frame-limits`, head 53eb577af, base 725bf09b2, six commits. No critical, major or medium finding. No device was used.

## Findings

Minor, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/admission/Admission.kt` (size branch of `admit`): no test holds "refused without being decoded", which `messages.md` rule 8 and T082 say. Case: the size check moves after decoding, and an oversized frame is parsed before it is refused. Proof: I moved it after `decodeIntroduction` and 1076 tests of `:core:jvmTest` and `:producer:test` passed. The code is right today. Fix: an `AdmissionTest` case with a codec that counts `decodeFirstFrame` calls, expecting 0 at 8,193 bytes.

Minor, `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/DeviceChangeReportingTest.kt`, "the same device is read again": it expects an empty list, so it cannot fail when the consumer sends nothing, and it passes with its Act deleted. The two other tests in the file do fail then. Fix: after the hide and return, also change to `LANDSCAPE` and expect only that message. I tried it: 713 tests pass on the real code, it fails when nothing is sent, and it still fails with `.distinctUntilChanged()` removed and `.drop(count = 1)`.

Nit, `specs/001-consumer-catalog-bridge/tasks.md` T096: it says the common tests are built, but "a change during the introduction is sent once accepted" is now held only by `ConsumerSessionTest.kt`, which the line does not name.

Question, no action for this delivery: see the flaky contract test below.

## The first review, point by point

| Point | State | Proof |
|---|---|---|
| 88 minor: order of version and size | done | size branch moved above the version branch: only the new "newer contract" test fails |
| 88 nit: screen width test repeats older ones | kept, the brief asked for it | device bounds removed: it fails with two older tests |
| 88 nit: no C1 control character | not done | `isISOControl()` replaced by a C0 and DEL check: 1076 tests pass |
| 90 minor: request both screens first | done | one consumer set by the last open: "neither sees the other's" fails, with one older test |
| 90 nit: assert the answers before opening | not done | the screens are still opened before the assertions |
| 90 nit: codec used after acceptance | not done | read only |
| 90 nit: T083 "Built" list omits `ProducerSessionScreenTest.kt` | not done | read the line |
| 91 minor: T084 names the new file | done | the line names `ProducerSessionCatalogTest.kt` |
| 104 medium: the Act never read the device again | done | see below |
| 104 minor: "change before the answer" repeats a test | done, dropped | `.drop(count = 1)`: the older `ConsumerSessionTest` test fails |

The nits do not block.

## The test of #104

It does its act now. The window hides and returns, so the same device is read a second time. With `.distinctUntilChanged()` removed and `.dropWhile` replaced by `.drop(count = 1)`, it fails, which the old one did not. With `.dropWhile` removed it fails too. When the consumer sends no device change at all, it passes, as an "nothing is sent" test must. Then 7 tests fail, among them "two values change in turn" and "the introduced values return".

## Do the documents agree

Yes. `messages.md` rules 5a and 8, `data-model.md`, `tasks.md` T081 and T088, `T051-producer-and-session.md`, `T125-app-components.md` and `docs/limitations.md` all say: the first frame holds at most 8,192 bytes, later frames have no limit yet, and app fields hold no control character. This matches the code.

## Breaks

Each was made in a separate worktree and undone.

| Break | Failed |
|---|---|
| no device change sent | 7: two new tests and five in `ConsumerSessionTest` |
| `.dropWhile` removed | 36, with all three new tests |
| `.drop(count = 1)` | 1, "newest values are sent" |
| `.take(count = 1)` | "in turn" and "values return" |
| `.filter { it != device }` | "values return", alone |
| `.distinctUntilChanged()` removed | 1, "hides and returns" |
| size branch removed | the 8,193 byte test and `RefusalTest` |
| `>` to `>=` | the 8,192 byte test |
| control check removed, for each of the three fields | the control character test |
| `codecs.values.first()` | "three contract versions", alone |
| last registered version's screen | "older catalog", with two older tests |
| any version with the name | "one version only", alone |
| `OtherCatalog` ignored | the new state change test, with one older test |
| `screen.close()` removed and frames never end | the new state change test, with six older tests |

The three breaks that no test caught are the size check after decoding, the C0 and DEL check, and deleting the Act of "same device".

## Commands

Gradle ran with an init script outside the repository that points Maven Central at Google's mirror, because Maven Central answered 429. The same script was put in the TestKit home under `gradle-plugin/build/`.

| Command on 53eb577af | Exit |
|---|---|
| `./gradlew build --continue --configuration-cache`, no mirror | 1, plugins not resolved |
| the same, mirror for the main build only | 1, TestKit builds could not resolve, and one contract test failed |
| the same, mirror for TestKit too | 1, one failed test |
| `./gradlew -p build-logic test` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The one failed test of the last full run is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache when unpacked then the error names the home and property". It is the known failure as root. `functionalTest` had 62 tests and 0 failures.

Each commit alone, `detekt` plus its modules' tests, all exit 0: 545c2a3 and bafe622 with `:core:jvmTest :producer:test`, 3308546, a0b9404 and a5d805c with `:producer:test`, 53eb577 with `:consumer:jvmTest`. All commit messages are one line with no trailer. The diff has no `!!`, no wildcard import and no em dash. Nothing outside the items changed. No worker report exists for the combined branch, so I read the four reports of the item branches and checked the code instead.

## A flaky contract test, not from this delivery

`ChangingScreenContractTest` sometimes fails with `ClosedSendChannelException`. In the first run that reached it, "given a shown screen, when a component changes once while another always changes, then it is shown" failed. In 10 repeats on the head, "given a component that always changes, when the screen opens, then it is shown" failed once. In 30 repeats on the base, the first of these failed and there were 2 failed runs. `main` has moved to b4d22e86, "test(contract-tests): stop the producer before its connection closes", which looks like the fix. I did not run it. The branch merges with it without conflicts, and the two change no common file.
