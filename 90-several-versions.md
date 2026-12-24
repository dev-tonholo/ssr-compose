Crew role: worker · Dispatched by: engineering-manager · Item: #90 (T083)

# Goal and why

One producer serves several catalog and contract versions at once. The code exists. These tests pin it, so that story 5 cannot break without notice.

# Size and reason

Small. One new test file, about 250 lines, no production code.

# Skills

`build-and-verify`.

# Facts and decisions

Base: `main`, exactly the commit fb75ea90. Other runs edit neighbouring lines of `tasks.md` at the same time, so change only the lines this brief names. Branch: `test/90/several-versions`.

Paths below start at `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`.

- `internal/registry/ScreenRegistry.kt:23`: `fun screen(catalogVersion, name) = screensByVersion[catalogVersion]?.get(name)`.
- `internal/session/Conversation.kt:186-192`: with no screen the session emits `ProducerEvent.ScreenNotRegistered(screen, catalogVersion)`, sends `ScreenUnavailable` with the reason "This screen cannot be shown right now." and stays accepted.
- `internal/admission/Admission.kt:32-35`: the codec is `codecs[prefixVersion]`. The set of accepted versions is `Registration.contractVersions`.
- `internal/session/Conversation.kt:79`: the answer is `Accepted(contractVersion = codec.contractVersion)`.
- `Producer { }` refuses a contract version the library has no codec for (`ProducerBuilder.kt:80-85`). So build the producer directly: `DefaultProducer(registration = Registration(screens = ScreenRegistry(...), contractVersions = ...), limits = ProducerLimits(), environment = ProducerEnvironment(textLayout = testServerTextLayout().withFonts(fonts = HeldFonts.Empty.engineFonts), codecs = ..., sessionContext = dispatcher))` with `dispatcher = StandardTestDispatcher(scheduler = testScheduler)`. See `screenEnvironment` in `internal/session/SessionScreenFixtures.kt`.
- `ScreenClient.introduce` in those fixtures assumes contract version 1. Write a small client of your own in the new file for other versions. Do not change the fixtures.
- Three contract versions use two test codecs next to the real CBOR one:

```kotlin
private class TestContractCodec(
    version: Int,
    private val delegate: MessageCodec = MessageCodec.cbor(),
) : MessageCodec by delegate {
    override val contractVersion = ContractVersion(value = version)
    // encodeFirstFrame: encode with the delegate an introduction whose contractVersion is the delegate's,
    //   then replace the 4 byte big-endian prefix with this version.
    // decodeFirstFrame: throw MessageDecodingException unless the prefix is this version, put the delegate's
    //   prefix back, decode, and return the introduction with contractVersion = this version.
}
```

`MessageFrame.CONTRACT_VERSION_BYTES` and `MessageFrame.readContractVersion` are public under `@InternalSsrComposeApi`.

Localized reasons are part of the line of T083 but are put off (`design/T051-producer-and-session.md`, R22 decision 6). Do not test them.

# Files to change

- add `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/MultiVersionTest.kt`
- `specs/001-consumer-catalog-bridge/tasks.md`

# Exact text or example

| Test | Break that must make it fail |
|---|---|
| `given a component only the older catalog has, when an older app opens it, then its bridge places it` (screens of versions "1" and "2" each call `ConsumerComponent` with their own `CatalogVersion` and name) | in `ScreenRegistry.screen`, return the screen of the last registered version |
| `given a screen of one version only, when another version asks, then it is unavailable and reported` (then open a registered screen on the same session) | in `ScreenRegistry.screen`, fall back to any version that has the name |
| `given three contract versions, when apps of each connect, then each is accepted with its own` (versions 1, 2 and 3, open at the same time, each also opens a screen) | in `Admission.decodeAndValidate`, use `codecs.values.first()` |
| `given two open sessions, when each screen reads its consumer, then neither sees the other's` (different app version and device language, screens show `LocalConsumer.current`) | in `ScreenOpening.kt`, keep the first `Consumer` in a top level `var` and give it to every screen |

Two apps with the same screen name at the same time are already tested at `ProducerSessionScreenTest.kt:649`. Do not repeat it.

Test text must be drawn with `ShownText` (`producer/testing/ShownText.kt`), or the screen is not sendable.

`tasks.md:284` (T083): tick it, and say that localized reasons are put off (R22 decision 6).

# Commands

```
./gradlew :producer:test --tests "*MultiVersionTest"
./gradlew detekt
```

Each passes with exit code 0. The full check of `common.md` runs once.

# Done

Four tests pass, each break was shown to fail its test, no production code changed. One commit: `test(producer): serve several catalog and contract versions at once`.

# What could go stale

Only the line of `tasks.md`.

# Out of scope

Production code, a second real codec, localized reasons, `DeviceChanged`.

# When stuck

The breaks were worked out by reading, not run. If a test fails with no break, stop and report the output. If a break does not fail its test, strengthen the test and say so.

# Report

As `common.md` says.
