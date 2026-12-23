# 0042. CBOR is the wire codec

- Status: Accepted by the owner (#349)
- Date: 2026-12-23
- Modules: `core`, `consumer`, `producer`

## Context

Contract version 1 sent every message as JSON. On the Moto G6, the low-end phone that judges performance, an end-to-end probe of 2026-12-08 compared codecs (#349):

| Screen | What was timed, median | JSON | CBOR |
|---|---|---|---|
| 1,000 rows | reading the frame | 235 to 258 ms | about 110 ms |
| 1,000 rows | from a change on the server to the drawn frame | 2.7 s | 1.8 s |
| 5,000 nodes | from a change on the server to the drawn frame | 23 s | 8.7 s |

CBOR comes from `kotlinx-serialization-cbor`, which uses the same `@Serializable` models as the JSON codec. The library needs help before it can read a frame from a peer we do not trust. It has no limit for nesting, so a very deep frame ends in a `StackOverflowError`. It also accepts one byte after a message without an error, and for a sealed value with a third item it throws an `ArrayIndexOutOfBoundsException`, which is not one of its decoding errors.

## Options

1. Keep JSON. Frames are text that a person can read. The low-end phone takes about twice as long to read a large screen.
2. CBOR. Much faster to read on that phone, with the same models. Frames are bytes, and the library needs a check of our own in front of it.
3. kotlinx ProtoBuf. Turned down: in the same probe it read 5 to 7 times slower than JSON and allocated about 17 times more memory.

## Decision

Option 2. `MessageCodec.cbor()` is the codec of the app and of the producer. `MessageCodec.json()` stays for debugging and tests. There is no public setting to choose a codec.

Contract version 1 changes in place, since nothing is released ([ADR 0019](0019-contract-version-1-carries-the-document.md)). There is no fallback. A producer that gets a first frame in JSON refuses it with `IntroductionNotValid`, and an app that gets JSON shows `AnswerUnreadable`.

Each frame is checked in one pass, without recursion, before the library decodes it. The frame must be exactly one item, with no tag, no length past the end of the frame, no whole number that a `Long` cannot hold and at most 128 levels. The array that names the type of a sealed value does not count as a level, so the limit allows the same documents as it did in JSON.

Maps and arrays are written with indefinite lengths, the library's default. With definite lengths, an object that holds only default values is written as an empty map and is read back as `null`. The writer for definite lengths also buffers and copies every level. The sizes are close.

## Consequences

- Good: a large screen is read and drawn much sooner on the low-end phone.
- Good: bytes travel as bytes, not as Base64 text.
- Bad: a frame in a log or a debugger is not text. A test cannot write one by hand or search one for a word, so it decodes the frame or builds it from encoded parts. The sample recording stays JSON text so that a change to it can be reviewed, and the sample builds turn it into CBOR.
- Bad: the check in front of the library is ours to keep right, also when the library changes.
- Bad: development builds from before this decision cannot talk to builds after it. They are refused at the first frame. The app then shows `AnswerUnreadable`, because it cannot read the refusal, and only the server's events name it.
- Look again if: a new end-to-end probe on the low-end phone finds another codec clearly faster than CBOR, or CBOR no longer clearly faster than JSON; or the library gets its own nesting limit, refuses trailing bytes and a length past the end of the frame, and answers every input with its decoding errors only, which would make our check unnecessary.
- Follow-up: a producer that accepts several codecs at once is T089.
