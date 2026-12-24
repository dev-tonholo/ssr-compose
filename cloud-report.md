CHANGES REQUESTED

Review `small-third-wave-review`. Gradle ran with an init script outside the repository that adds Google's Maven Central mirror, because the default repository failed to serve some files. No device was used.

| Item | Head | Verdict |
|---|---|---|
| 88, introduction limits | 35773264 | PASS |
| 90, several versions | 3a181e00 | PASS |
| 91, guard after a state change | 8c0b5f93 | PASS |
| 104, device change reporting tests | 790aaeff | CHANGES REQUESTED: one test never does what its name says |

No open questions.

## 88, introduction limits: PASS

Head 35773264, base fb75ea90. No critical, major or medium finding.

### Findings

Minor, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/admission/Admission.kt` (the size branch of `admit`): no test holds the order "contract version first, size second". An app with a newer contract and a first frame over 8,192 bytes must get "too new". I moved the size branch above the version branch and all 1070 tests of `:core:jvmTest` and `:producer:test` passed. Fix: one `AdmissionTest` case, an 8,193 byte frame with prefix 2 and the set `{1}`, expecting `ContractVersionTooNew`.

Nit, `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/admission/AdmissionTest.kt` (screen width test): it guards a line that two older tests in the same file already guard (see "Repeated tests"). The brief asked for it.

Nit, `core/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/handshake/AppIdentityTest.kt`: the three cases are all C0 or DEL, none is C1. C1 is refused today (probe below).

### Is the limit checked before anything is decoded

Yes, for both codecs. Only the 4 byte prefix is read before the size check. A wrapper codec that counted `decodeFirstFrame` calls saw 0 calls at 8,193 and at 10,000,000 bytes, with CBOR and with JSON, and 1 call at 8,192. The transport has still handed over the whole array by then, which is outside this item.

### Largest valid introduction

It is far under 8,192 bytes. The introduction carries one font version label, not the fonts, so an app with many fonts sends the same size. With every field at its bound, a 32 point font scale curve and three byte characters, the largest admitted frame I built is 1,637 bytes in CBOR (the wire codec) and 2,125 bytes in JSON.

### Control characters and the other planes

In each of version, variant and flavor, NUL, TAB, LF, DEL, U+0085 and U+009F give `Refusal(IntroductionNotValid, introduction = null)`, the same result as 65 characters, with both codecs. Characters outside the first plane are accepted (an emoji, U+E0001) and count as two toward the 64, so 32 emoji pass and 33 are refused. U+2028 and U+202E are accepted, since they are not ISO controls. The language tag still accepts control characters, which the brief left out on purpose.

### Checks

1. Brief: every line is done. The two extra files (`docs/limitations.md`, two design files) follow `documentation.md` rule 8 and the brief's "what could go stale". Nothing outside scope changed.
2. Callers: `Admission` is the only production caller of `AppIdentity.isWithinBounds`, and `ProducerSession` the only caller of `admit`. A version name with a trailing newline is now refused, which is what research R14 asks.
3. Probes: one throwaway `ProbeTest` in `:producer`, exit 0, removed.
4. Breaks, each with `:core:jvmTest :producer:test`: control check removed, and each of the three fields checked for length only (1 failure each, the control character test); `>` to `>=` (the 8,192 test); size branch removed (the 8,193 test and `RefusalTest`); device bounds removed (screen width, language and density tests); size branch moved above the version branch (0 failures).
5. Each of the three commits: `detekt :core:jvmTest :producer:test`, exit 0.
6. Rules: no `!!`, no wildcard import, no new comment besides KDoc, one line commit messages with no trailer.
7. Documents: `messages.md`, `data-model.md`, `tasks.md`, the designs and `limitations.md` agree with the code.

Full check on 35773264: `./gradlew build -x functionalTest --continue --configuration-cache` exit 1, with one failure, `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (root). `check-links.py` exit 0, `sync-agents.py --check` exit 0.

Security rules: 1 and 2 (transport encryption) not touched. 3 and 4 are the consumer's, not touched. 5 (session state) not touched. 6 (action IDs) not touched. 7 (handshake input) is what this change tightens, and it holds. 8 (logging) holds, nothing is logged. 9 (secrets) and 10 (personal names) hold.

## 90, several versions: PASS

Head 3a181e00, base fb75ea90. No critical, major or medium finding.

### Findings

Minor, `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/MultiVersionTest.kt`, "neither sees the other's": each screen is opened and composed before the other one opens, so a consumer shared by "the last screen opened wins" passes it. I made `ScreenOpening` give every screen one top level `Consumer`, set on each `open`: all four new tests passed, and only `ProducerSessionScreenTest` "given two catalog versions, when both open home" failed. Fix: call `first.request` and `second.request` before the two `awaitScreen`. I tried it: it passes on the real code and fails with that break.

Nit, same file, "three contract versions": the screens are opened before the answers are asserted. With `codecs.values.first()` the test fails on a 3 s Turbine timeout in `open`, not on the answers. Fix: assert the answers, then open.

Nit, same test: the three codecs encode every later frame the same way, so it cannot tell which codec a session uses after it is accepted. Encoding screens with `MessageCodec.cbor()` leaves it green; two older tests that inject their own codec fail.

Nit, `specs/001-consumer-catalog-bridge/tasks.md` T083: "two sessions ... at the same time" is held by `ProducerSessionScreenTest.kt`, which the "Built" list leaves out.

### Each test under a break

| Break | Result in `:producer:test` |
|---|---|
| `ScreenRegistry.screen` returns the last registered version's screen | "older catalog" test fails, with two older tests |
| falls back to any version with the name | "one version only" test fails, alone |
| `Admission` uses `codecs.values.first()` | "three contract versions" fails, alone |
| every screen gets the first `Consumer` | "neither sees the other's" fails, with older tests |
| every screen gets the `Consumer` of the newest session | "neither sees the other's" fails, with one older test |
| every screen gets the `Consumer` of the last open | the four new tests pass (see the minor finding) |

The tests read what a client receives and the events, so a change that keeps the behaviour keeps them green. They build `DefaultProducer` from internal types, as the brief asked.

### Checks

1. Brief: all four tests are there, `tasks.md` is ticked, no production code changed.
2. Callers: test only, nothing to follow.
3. Probes: the breaks above and the suggested fix, all reverted.
4. See the table.
5. The one commit: `detekt :producer:test`, exit 0.
6. Rules: names, sections and named arguments follow the rules; no `!!`, no comment, one line commit message with no trailer.
7. Documents: only the T083 line. `check-links.py` exit 0, `sync-agents.py --check` exit 0.

No full check, since no code outside tests changed.


## 91, guard after a state change: PASS

Head 8c0b5f93, base fb75ea90. No critical, major or medium finding.

### Findings

Minor, `specs/001-consumer-catalog-bridge/tasks.md` T084: the line is ticked and names `ProducerSessionScreenTest.kt`, but the new test is in `ProducerSessionCatalogTest.kt`. Someone who follows the line does not find it. Fix: add the new file to the line.

### The test under a break

| Break | Result in `:producer:test` |
|---|---|
| `Conversation.handleFrame` ignores `OtherCatalog` | the new test fails, with the test at open |
| `screen.close()` removed from `reject` and `OpenedScreen` keeps collecting | the new test fails at `disposed.awaitCompleted()`, with six older tests |
| only `screen.close()` removed | the new test passes, three older tests fail (the frame flow still ends, so it is still disposed) |
| `FrameNumbering` reports `OtherCatalog` only as the first frame | the new test fails, alone |

The last row is what this test adds: no other test sees a guard that works only at open. It asserts the reply, the event, the disposal and the next open, all from outside, so a change that keeps the behaviour keeps it green.

The worker moved the test to a new file because of `LargeClass`. I put it back into `ProducerSessionScreenTest.kt` and `detekt` failed with `LargeClass` at line 86, so the reason holds.

### Checks

1. Brief: done, apart from the file, which the report explains. No production code changed.
2. Callers: test only.
3. Probes: the breaks above and the `LargeClass` check, all reverted.
4. See the table.
5. The one commit: `detekt :producer:test`, exit 0.
6. Rules: one line commit message with no trailer, no `!!`, no comment.
7. Documents: the minor finding. `check-links.py` exit 0, `sync-agents.py --check` exit 0.

No full check, since no code outside tests changed.

## 104, device change reporting tests: CHANGES REQUESTED

Head 790aaeff, base fb75ea90. One medium finding.

### Findings

Medium, `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/DeviceChangeReportingTest.kt`, "given an accepted app, when the same device is read again, then nothing is sent": the device is never read again. `FakeDeviceValues.current` is a `mutableStateOf`, so writing `DEVICE.copy()`, which equals the current value, changes no state and `snapshotFlow` emits nothing. Proof: I deleted the `changeDevice` line, the whole Act, and all 703 tests of `:consumer:jvmTest` passed. The test only checks that the introduced device is not sent at acceptance, and T096's "an unchanged value sends nothing" is not tested by it (the older "hides and returns" test does hold it). Fix: hide and return the window, so the same device is read a second time:

```kotlin
harness.changeDevice(device = DEVICE.copy(screenWidthPx = 0, screenHeightPx = 0))
harness.changeDevice(device = DEVICE.copy())
```

I ran that: it passes on the real code, and with `.distinctUntilChanged()` removed and `.dropWhile` replaced by `.drop(count = 1)` this test fails, which the current one does not.

Minor, same file, "given a change before the answer": it repeats `ConsumerSessionTest` "given changes while connecting, when accepted, then the newest values are sent". With `.drop(count = 1)` both fail. The new one changes the device twice instead of once, and `snapshotFlow` keeps only the current value, so that adds little. The brief asked for it and left the old test out of its "already tested" list. Fix: drop it, or keep it and accept the overlap.

### Each test under a break

| Break | Result in `:consumer:jvmTest` |
|---|---|
| `.dropWhile` to `.drop(count = 1)` | "before the answer" fails, with the older test |
| `.dropWhile` removed | "same device", "in turn" and "values return" fail, with many older tests |
| `.take(count = 1)` added | "in turn" and "values return" fail, alone |
| `.filter { it != device }` | "values return" fails, alone |
| `.distinctUntilChanged()` removed | no new test fails; `ConsumerSessionTest` "hides and returns" does |
| the Act of "same device" deleted | nothing fails |

The other three tests compare the sent messages only, so a change that keeps the behaviour keeps them green.

### Checks

1. Brief: four tests and the two `tasks.md` lines, no production code. The second test does not do what its name says.
2. Callers: test only.
3. Probes: the breaks above and the suggested fix, all reverted.
4. See the table.
5. The one commit: `detekt :consumer:jvmTest`, exit 0.
6. Rules: one line commit message with no trailer, no `!!`, no comment.
7. Documents: the two `tasks.md` lines match the code. `check-links.py` exit 0, `sync-agents.py --check` exit 0.

No full check, since no code outside tests changed.

## Repeated tests

| New test | Existing test it repeats | Shown by |
|---|---|---|
| `DeviceChangeReportingTest` "given a change before the answer" | `ConsumerSessionTest` "given changes while connecting, when accepted, then the newest values are sent" | both fail with `.drop(count = 1)` |
| `MultiVersionTest` "given a component only the older catalog has" | `ProducerSessionScreenTest` "given two catalog versions, when both open home, then each gets its own screen" | both fail when the registry returns the last version's screen |
| `AdmissionTest` "given a screen width above 100000 pixels" | `AdmissionTest` "given a device language over 35 characters" (same line of `Admission`) and `DeviceContextTest` "given device values outside their bounds" (same bound) | removing the device bounds check fails the old `AdmissionTest` cases too |

The first is the closest to a true copy. The other two add a small thing: a component instead of a text, and the width bound at admission.

## 50 runs of each new test class

Each run was `--tests "*<class>" --rerun`, plain, one after the other.

| Class | Task | Runs | Failed runs |
|---|---|---|---|
| `RefusalTest` (the filter also takes the other `*RefusalTest` classes, 93 tests a run) | `:producer:test` | 50 | 0 |
| `MultiVersionTest` | `:producer:test` | 50 | 0 |
| `ProducerSessionCatalogTest` | `:producer:test` | 50 | 0 |
| `DeviceChangeReportingTest` | `:consumer:jvmTest` | 50 | 0 |

The loops ran on the idle 4 core machine, so they say nothing about these tests under load.
