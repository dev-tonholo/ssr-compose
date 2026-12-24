Crew role: worker · Dispatched by: engineering-manager · Item: #88 (T081), with the open parts of #89 (T082) and #95 (T088)

# Goal and why

The producer must refuse two introductions that it accepts today: a first frame over 8,192 bytes, and an app version, variant or flavor that holds a control character. An introduction is untrusted input (`.ai/rules/security.md` rule 7).

# Size and reason

Small. Two checks in two files, their tests and a few lines of text. About 150 changed lines.

# Skills

`build-and-verify`. `system-architecture` before you judge the change in `core`.

# Facts and decisions

Base: `main`, exactly the commit fb75ea90. Other runs edit neighbouring lines of `tasks.md` at the same time, so change only the lines this brief names. Branch: `fix/88/introduction-limits`.

`specs/001-consumer-catalog-bridge/research.md:381`: "introduction frame at most 8 KB; ... app version, variant and flavor at most 64 characters each with no control characters".

`specs/001-consumer-catalog-bridge/contracts/messages.md:111`, rule 8: "A frame larger than its limit is refused without being decoded. Not built yet (T088)."

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/admission/Admission.kt:23-43`:

```kotlin
fun admit(firstFrame: ByteArray): AdmissionResult {
    val prefixVersion = readPrefixVersion(firstFrame = firstFrame)
    return when {
        prefixVersion == null -> AdmissionResult.Refusal(kind = RefusalKind.IntroductionNotValid)
        prefixVersion !in registration.contractVersions -> refuseUnsupportedContract(prefixVersion = prefixVersion)
        else -> decodeAndValidate(prefixVersion = prefixVersion, firstFrame = firstFrame)
    }
}
```

`core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/handshake/AppIdentity.kt:16-20`:

```kotlin
/** Returns whether each app identity field is within its supported length. */
public fun isWithinBounds(): Boolean =
    version.length <= MAX_APP_FIELD_LENGTH &&
        variant.length <= MAX_APP_FIELD_LENGTH &&
        flavor.length <= MAX_APP_FIELD_LENGTH
```

`Admission.kt:74` already refuses when `isWithinBounds()` is false, with `IntroductionNotValid` and no introduction.

Decisions:

- The limit is 8,192 bytes (`firstFrame.size`, prefix included). Exactly 8,192 is accepted.
- It is a private named constant in `Admission.kt`. Do not add anything to `ProducerLimits`. Its public name is a question for the owner, and `ProducerLimits.kt` is being changed by #486.
- The size check runs after the contract version check and before decoding. So an app with a newer contract still gets "too new". Put it as a new branch of the `when` above, before `else`. The result is `AdmissionResult.Refusal(kind = RefusalKind.IntroductionNotValid)`.
- Only the first frame gets this limit. Later frames are not part of this task.
- Control characters are what `Char.isISOControl()` says. Change `isWithinBounds()` of `AppIdentity` and its KDoc. Do not change the language check.

Not needed: a text in the app's language. Every reason is in English for now (`design/T051-producer-and-session.md`, R22 decision 6).

# Files to change

- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/handshake/AppIdentity.kt`
- `core/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/handshake/AppIdentityTest.kt`
- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/admission/Admission.kt`
- `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/admission/AdmissionTest.kt`
- add `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/RefusalTest.kt`
- `specs/001-consumer-catalog-bridge/contracts/messages.md`, `data-model.md`, `tasks.md`

# Exact text or example

| Test (file) | Break that must make it fail |
|---|---|
| `given an app field with a control character, when checked, then identity is out of bounds` (`AppIdentityTest`; one identity each for version, variant and flavor) | remove the control character check of one field |
| `given a first frame of 8192 bytes, when admitted, then it is Admitted` (`AdmissionTest`) | change `>` to `>=` in the size check |
| `given a first frame of 8193 bytes, when admitted, then returns IntroductionNotValid` (`AdmissionTest`) | remove the size branch |
| `given a screen width above 100000 pixels, when admitted, then returns IntroductionNotValid` (`AdmissionTest`; code exists) | remove `!introduction.device.isWithinBounds()` in `Admission.kt:74` |
| `given a first frame over the limit, when served, then it is refused and reported with no screen` (`RefusalTest`) | remove the size branch |

For an exact frame size use the JSON codec, which allows spaces after the value: `codecs = mapOf(contractOne to MessageCodec.json())`, then `frame + ByteArray(size = target - frame.size) { ' '.code.toByte() }`. `AdmissionTest` has `createAdmission(codecs = ...)` and `createIntroduction()`.

`RefusalTest` is in package `dev.tonholo.ssrcompose.producer`. Use the fixtures of `internal/session/SessionScreenFixtures.kt` (`screenProducer`, `CODEC`, `screenIntroduction`) and `InMemoryConnection.pair()`. The frame there is CBOR: a frame of 9,000 zero bytes after the 4 byte prefix of version 1 is enough, because it must not be decoded. Assert the `Refused` answer with kind `IntroductionNotValid`, the event `ProducerEvent.Refused(kind = IntroductionNotValid, introduction = null)`, that `serve` returns and that no other message follows. That test cannot tell "not decoded" from "decoded and refused". The 8,193 byte test can, because its frame is valid.

Texts:

- `messages.md` rule 8 becomes: "A frame larger than its limit is refused without being decoded. The first frame may hold at most 8,192 bytes, and a larger one gets `Refused`, kind "introduction not valid". Limits for later frames are not built yet."
- `data-model.md:179`: add that a field holds no control characters.
- `tasks.md:282` (T081) and `:283` (T082): tick them. Say for T082 that localized reasons are put off (R22 decision 6).
- `tasks.md:292` (T088): replace "Still open" with: the 8 KB frame limit is built as a constant; making it configurable in `ProducerLimits` is open. Leave it unticked.
- `tasks.md:293` (T089): tick it.

# Commands

From the repo root, one per line. Each passes with exit code 0.

```
./gradlew :core:jvmTest --tests "*AppIdentityTest"
./gradlew :producer:test --tests "*AdmissionTest" --tests "*RefusalTest"
./gradlew detekt
python3 .ai/scripts/check-links.py
```

The full check of `common.md` runs once, on the last code commit.

# Done

- The control character, 8,193 byte and `RefusalTest` rows were red against today's code and then green. The 8,192 byte and screen width rows pass today, so show them failing by their breaks.
- Commits, each green alone:
  1. `fix(core): refuse control characters in the app identity` (with the `data-model.md` line)
  2. `fix(producer): refuse a first frame over 8192 bytes` (with `RefusalTest`, `messages.md` and `tasks.md`)
  3. `test(producer): cover the screen size bound in admission`

# What could go stale

Run `grep -rn "isWithinBounds" --include=*.kt .` and check every caller. Run `grep -rn "T088" specs` and fix what says the frame limit is missing.

# Out of scope

`ProducerLimits`, limits for later frames, callback argument limits (T067), localized reasons.

# When stuck

If the 8,192 byte frame cannot be built as described, or a valid introduction of the existing tests is larger than the limit, stop and report the sizes you measured. Take the choice that changes less for anything smaller, and write it in the report.

# Report

As `common.md` says. Say which rules of `.ai/rules/security.md` the change touches.
