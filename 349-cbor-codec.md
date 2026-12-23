Crew role: worker · Dispatched by: engineering-manager · Item: #349 (CBOR as the default wire codec, part 1 of 2: the codec)

# Goal and why

A large screen spends most of its time on a small phone in reading JSON. A probe on a low-end phone read a screen of 1,000 rows in about 110 ms from CBOR, against 235 to 258 ms from JSON. This part adds a CBOR `MessageCodec` in `core`, next to the JSON one, with everything that makes it safe to read bytes from an untrusted peer. Nothing uses it yet. Part 2 makes it the default, with the decision record and the documents.

# Size

Medium: `core` only, about four production files and their tests, at most 900 changed lines.

# Skills

`build-and-verify` before the first Gradle command, `add-dependency` before you add the library, `system-architecture` for the contract.

# Base and branch

Your branch is `crew/349-cbor-codec`, made from `6e1eb651` on `main`.

# Facts and decisions

- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/MessageCodec.kt` is the interface, `internal/JsonMessageCodec.kt` the only implementation. Both ends create it with `MessageCodec.json()`. Add `MessageCodec.cbor()` beside it. `json()` stays, for debugging and tests.
- The contract version stays 1, because nothing is released (ADR 0019). The first frame keeps its prefix from `MessageFrame`, so a reader still learns the version before it decodes. `Introduce` is refused as a later frame, and the version inside must equal the prefix, as in the JSON codec. Share those rules between the two codecs instead of copying them. The format is the only thing that differs.
- Use the library `kotlinx-serialization-cbor` in the version of `kotlinx-serialization` in `gradle/libs.versions.toml` (1.13.0). It must support every target of `core`. Check that first. If a target is missing, stop and report.
- Use the same `@Serializable` models. Producer messages go through `ProducerWireMessage`, as in JSON.
- Decoding throws `MessageDecodingException` and nothing else, for every input: an empty frame, a cut frame, random bytes, a wrong type, a JSON frame, bytes left over after the message. Find out which exceptions the library throws for each. An `OutOfMemoryError` or a `StackOverflowError` must be impossible, not caught.
- CBOR in this library has no limit for nesting: its `CborConfiguration` has no such setting. `MAX_NESTING_DEPTH` is 128 and the JSON codec refuses more. A frame of a few kilobytes can nest thousands of levels, and the reader calls itself for each. So check the depth before the decoder runs, with a loop and not with recursion, in one pass over the bytes. The pass must know every kind of CBOR item: definite and indefinite lengths, byte and text strings in chunks, tags, and the break code.
- A CBOR header can declare a length of billions in five or nine bytes. The same pass refuses a string that declares more bytes than the frame has left, and an array or a map that declares more items than the frame can still hold (an item takes at least one byte, a map entry at least two). Look at what the library allocates from a declared length, and write what you found in the report.
- `isNestedTooDeeply(frame)` in `NestingDepth.kt` reads JSON characters. The producer calls it on an encoded frame before it sends, in `Conversation.refusalFor`, to refuse its own document that the app would refuse. With CBOR that check gives a wrong answer. Move the question to the codec, as a member of `MessageCodec`, for example `isNestedTooDeeply(frame: ByteArray): Boolean`, and let `Conversation` ask its own codec. Then `producer/.../internal/session/Conversation.kt` and the tests of the function change too, and nothing else in `producer`. The limit is the same number for both formats. Count a level as the JSON codec does, one for each array or map, and find out whether a model nests differently in the two formats: the library writes a sealed class as an array of two around the map. If the same document has more levels in CBOR, a document that is allowed today would be refused. Measure it, and then keep the promise of the producer's documents: what fits today must fit with CBOR. Choose the smallest way to do that and explain it in the report.
- Numbers must come back exactly, bit for bit: `Float`, `Double`, `Int` and `Long`, with the smallest and the largest values, `-0.0`, and what the models allow of `NaN` and infinity. Text must come back exactly, also outside the basic plane. A lone surrogate must not come back as another text without a word: find out what JSON does today and do the same or refuse.
- `Base64ByteArraySerializer` in `core/data/internal` writes bytes as text, which JSON needs. In CBOR, bytes can be a byte string and save a third. Do it only if the same model can serve both formats without a second model class, for example by asking the encoder. Otherwise leave Base64 and say it in the report.
- `encodeDefaults` stays off, as in JSON. An unknown key and an unknown message type behave as in the JSON codec: look at its tests.
- Choose definite or indefinite lengths and give the reason in the report: the size of a frame, the work to write it, and what the depth check costs.
- Do not measure speed on this machine to prove anything. The proof is on a phone, later.

# Files to change

- `gradle/libs.versions.toml`, `core/build.gradle.kts`
- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/`: `MessageCodec.kt`, `NestingDepth.kt`, new files in `internal/`
- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Conversation.kt`, one call
- Tests in `core/src/commonTest/.../message/`

`JsonMessageCodecTest` has about 50 tests, and many hold for every codec. Do not copy them. Move the ones that hold for both into a shared abstract test class, or run them once per codec, whichever reads better, and keep the ones about JSON text where they are. No test may lose its meaning in the move. List in the report what moved.

# Proof

Each test is red first, and red again under its own break.

| Test | Break |
|---|---|
| given every message of both directions, when it is encoded then decoded with CBOR, then it is equal | Drop a field in the wire model |
| given a frame at the depth limit, when it is decoded with CBOR, then it is equal | Lower the limit by one |
| given a frame one level past the limit, when it is decoded with CBOR, then only a decoding error is thrown | Skip the check |
| given 100,000 nested arrays of definite length, of indefinite length, and of tags, when decoded, then only a decoding error is thrown | Skip the check |
| given a string, an array and a map that declare billions of items in a small frame, when decoded, then only a decoding error is thrown | Skip the length check |
| given a valid frame cut at every possible place, when decoded, then only a decoding error is thrown | Let one library exception through |
| given a valid frame with each of its bytes changed to a few other values, when decoded, then it gives a message or a decoding error | Let one library exception through |
| given bytes after a complete message, when decoded, then only a decoding error is thrown | Ignore the rest |
| given floats and longs at their limits, when encoded then decoded, then the bits are equal | Write a float as text |
| given a document that is allowed today at the depth limit, when the producer sends it with CBOR, then it is not refused | Count the wrapper of a sealed class |

The test "every message" must fail when somebody adds a message and forgets it: get the list from the sealed classes, or use a `when` without `else`, not a list written by hand.

# Commands

- `./gradlew :core:jvmTest :core:detekt` while you work, and the tests of each other target of `core` that can run on Linux
- `./gradlew :core:check :producer:check :contract-tests:check`, on each code commit
- The full check of the common rules, once

# What could go stale

`specs/001-consumer-catalog-bridge/data-model.md:297` lists the names of this package. KDoc of `MessageCodec`, `MessageFrame` and `MAX_NESTING_DEPTH` speak of JSON. `docs/limitations.md` and `contracts/messages.md` say that JSON is the codec, and that stays true until part 2: do not touch them.

# Out of scope

Making CBOR the default, a producer that accepts several codecs at once (T089), compression, a patch format, a new contract version, the speed of the JSON codec, and the font files, which stay JSON.

# When stuck

If the library cannot be made safe without a parser of your own for the whole format, stop before you write one, describe what is missing and report.
