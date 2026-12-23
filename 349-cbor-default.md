Crew role: worker · Dispatched by: engineering-manager · Item: #349 (CBOR as the default wire codec, part 2 of 2: the switch)

# Goal and why

Part 1 added `MessageCodec.cbor()` in `core`. Nothing uses it. After this part the app and the server speak CBOR, the decision is written down, and no text says any more that JSON is the codec. On a low-end phone, reading a screen of 1,000 rows took about 110 ms from CBOR against 235 to 258 ms from JSON. From a change on the server to the drawn frame, the median went from 2.7 s to 1.8 s. The owner approved CBOR as the default in issue #349, and JSON stays as `MessageCodec.json()`.

# Size

Medium: three production lines, one decision record, texts, and many tests that name a codec. At most 900 changed lines.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the contract and the decision record.

# Base and branch

Your branch is `crew/349-cbor-default`, made from `26d57813` on branch `crew/349-cbor-codec`. Another run reviews that branch now and may change the inside of the CBOR codec later. So use only `MessageCodec.cbor()` and `MessageCodec.json()`, and change no file in `core/src/commonMain`.

# Facts and decisions

- Production uses today: `consumer/.../SsrScreen.kt` (`codec = MessageCodec.json()`), `producer/.../internal/admission/ProducerCodecs.kt` and the default of `refusalCodec` in `producer/.../internal/session/ProducerSession.kt`. All three become CBOR. The producer names its codec in one place only: the refusal codec comes from `ProducerCodecs`.
- Contract version 1 changes in place, since nothing is released (ADR 0019). There is no fallback: a producer that gets a first frame in JSON refuses it with `IntroductionNotValid`, and an app that gets JSON shows `AnswerUnreadable`. A producer that accepts several codecs is T089 and not part of this.
- There is no public setting to choose JSON. `MessageCodec` stays behind `InternalSsrComposeApi`. Do not add a parameter to `SsrScreen` or to the producer.
- Tests that go through a session, a real producer or a real `SsrScreen` use the codec of production. So most uses of `MessageCodec.json()` in tests become `MessageCodec.cbor()`. A test keeps JSON when it is about JSON, or when it reads the text of a frame to say something the decoded message cannot say. List in the report each one that stays, with its reason. If one helper per module can hold the codec for its tests, use it, and do not build a new one across modules.
- Some tests count bytes or build a frame by hand. A limit of a test that is written in bytes can change its meaning when a frame gets smaller. Look at each one: the test must still reach the limit it is about. `documentBytes` and the size limits of the producer stay as they are.
- `samples/showcase-recording` and the tests that read it may hold recorded frames. Find out in which format, and keep the recording working. Do not record again by hand: if a script makes it, run the script, and say it.
- The load test in `producer/src/loadTest` has a fake producer and a client. They follow production too.
- The decision record is the next number in `docs/adr/`, 0042. Read `docs/adr/README.md` and the two newest records for the shape and for how a record names a decision the owner already took. Say: the measured numbers of the issue, why kotlinx ProtoBuf was turned down (it read 5 to 7 times slower than JSON and allocated about 17 times more), why the library's CBOR needs our own check before it decodes (no limit for nesting, one byte after a message accepted), why lengths are indefinite, what tests and logs lose when frames are not text, and what would make us look at it again. The facts about the library are in the report of part 1: `git fetch origin crew/report-349-cbor-codec`, then `git show FETCH_HEAD:cloud-report.md`. State only what is proven there or in the issue text above.

# Files to change

- The three production files above
- Tests in `consumer`, `producer`, `contract-tests` and `samples` that name a codec: `git grep -l 'MessageCodec.json()'`
- `docs/adr/0042-<name>.md` and the list in `docs/adr/README.md`
- `docs/limitations.md`: the line about the codec, and the two about the 128 levels
- `specs/001-consumer-catalog-bridge/contracts/messages.md` (line 5 says that this feature ships one codec, JSON, and why), `data-model.md`, `plan.md` and the design files where a sentence says what the wire is today. A sentence that reports an old measurement stays as it is.

# Proof

Each new test is red first, and red again under its own break.

| Test | Break |
|---|---|
| given an app and a producer as they ship, when a screen opens and a component is measured, then each frame in both directions reads with the CBOR codec and none with the JSON one | Leave one side on JSON |
| given a first frame in JSON, when a producer gets it, then the session is refused as an introduction that is not valid, and the refusal reads with the CBOR codec | Fall back to JSON |
| given an accepted session, when the server answers in JSON, then the app shows that the answer cannot be read | Decode with both codecs |
| given a document deeper than the limit, when the producer renders it, then it is refused before it is sent, with the text of today | Skip the check in `Conversation` |

The first one belongs in `contract-tests`, on the real app side and the real producer. For the others, look first whether a test of today says it already with JSON. Then change that one.

# Commands

- `./gradlew :consumer:jvmTest :producer:test :contract-tests:check` while you work
- `./gradlew :core:check :consumer:check :producer:check :contract-tests:check`, on each code commit. The commit that switches production and the tests that break with it are one commit, so that each commit passes alone.
- The builds of the samples: look in `.github/workflows` for the commands of the job "Samples", and run the ones that need no device
- The full check of the common rules, once

# What could go stale

`git grep -nE 'JSON|json\(\)' -- docs specs README.md` at the end. For each line that is left in a text about today's wire, say in the report why it is still true.

# Out of scope

The inside of the CBOR codec, a setting for the codec, several codecs in one producer, compression, the patch messages of T143, measurements on a phone, catalog and font files, which stay JSON.

# When stuck

If a test fails with CBOR for a reason that is not its own codec, it may have found a fault in part 1. Write the smallest test that shows it, leave it out of your branch, put it in the report, and go on with the rest.
