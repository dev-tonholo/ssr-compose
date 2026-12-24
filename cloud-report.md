# Run report: #88 introduction limits

## Result

Done. Branch `fix/88/introduction-limits`, based on fb75ea90, last code commit 3577326.

1. 65922d0 `fix(core): refuse control characters in the app identity`
2. 627e5e3 `fix(producer): refuse a first frame over 8192 bytes`
3. 3577326 `test(producer): cover the screen size bound in admission`

No pull request was opened.

## Open questions

1. The `RefusalTest` frame in the brief could not go red. Choice taken: a valid JSON introduction padded with spaces over the limit, served by a producer with the JSON codec (9,000 bytes). The brief's version (CBOR prefix and 9,000 zero bytes) was run on the code before the size check and its refusal assertions passed, because zeros do not decode. A valid CBOR introduction followed by zeros was also refused before the check, so trailing bytes do not work either.
2. `docs/limitations.md` is not in the brief's file list, but rule 8 of `.ai/rules/documentation.md` asks for it. Choice taken: one bullet under "Fixed wire and protocol limits". Drop it if another run owns that file.
3. "Fix what says the frame limit is missing" also matched `messages.md` rule 5a, `design/T051-producer-and-session.md` and `design/T125-app-components.md`. Choice taken: they now say the limit for later frames is what is missing. `design/R20-sending-only-what-changed.md` is about the device and was not changed.
4. The public name of the limit in `ProducerLimits` is still the owner's to choose.

## Commands

Every Gradle command ran with `-I <init script>` (see "Machine" below).

| Command | Exit code |
|---|---|
| `./gradlew :core:jvmTest --tests "*AppIdentityTest"` (before the fix) | 1 |
| the same (after the fix) | 0 |
| `./gradlew :producer:test --tests "*AdmissionTest" --tests "*RefusalTest"` (before the size check) | 1 |
| the same (on each producer commit) | 0 |
| `./gradlew detekt` (on each of the three commits) | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` (on 3577326) | 1, only the expected test |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The one failure of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (62 tests, 1 failed, in `:producer-text-layoutlib:test`). It is the one `common.md` allows when running as root.

## Red output and breaks

| Test | Red before the fix | Break | What failed with the break |
|---|---|---|---|
| app field with a control character | `AssertionError` at `AppIdentityTest.kt:53` | length check only, once each for version, variant, flavor | the same assertion, all three times |
| first frame of 8192 bytes | passed (no limit yet) | `>` to `>=` | `AssertionFailedError` at `AdmissionTest.kt:295`, `assertIs<Admitted>` |
| first frame of 8193 bytes | expected `Refusal(IntroductionNotValid)`, was `Admitted` | size branch removed | the same assertion (`AdmissionTest.kt:360`) |
| `RefusalTest`, first frame over the limit | failed: the frame was accepted | size branch removed | `MessageDecodingException: The frame is not a message`: the producer answered `Accepted` in JSON and the test reads the CBOR refusal |
| screen width above 100000 | passed (code existed) | `device.isWithinBounds()` removed from `Admission.kt` | `AssertionFailedError` at `AdmissionTest.kt:374`. The density and language tests failed too |

## Security rules touched

Rule 7 of `.ai/rules/security.md` (handshake values are untrusted input): both checks. The size check runs before the introduction is decoded and after the contract version check. Rule 4 of that file is about the consumer and rule 8 (no logging of handshake details) is unchanged: nothing is logged. Rules 1 to 3, 5, 6, 9 and 10 are not affected.

## Callers of isWithinBounds

`Admission.kt` is the only production caller of `AppIdentity.isWithinBounds()`. The other production method of that name is on `DeviceContext` and did not change.

## Machine

Maven Central answered 429 to some downloads and Gradle then held those files as missing. A local init script, outside the repository, added Google's public mirror of Maven Central as the first repository. No build file changed.

## Skipped

Device checks: there is no device, and nothing here renders. `functionalTest` is left out of the full check, as `common.md` says. `testing.md`'s contract test rule was not applied: no document or message shape changed.

## Noticed, not changed

- Frames after the first one still have no size limit (T088).
- A connection that never sends a first frame is still held with no timeout (noted in the T051 design).
