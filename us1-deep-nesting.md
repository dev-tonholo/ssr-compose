Crew role: worker · Dispatched by: engineering-manager · Item: #35 (a deeply nested screen ends the conversation with no hint)

# Goal and why

The app refuses a message whose JSON is nested deeper than 128 levels. The producer does not check this when it sends. So a screen with 63 or more boxes inside each other makes the app say that it could not read the answer, a retry gives the same, and the server developer sees no event. The producer must refuse such a screen the way it refuses every other screen that it cannot send.

# Size

Medium: `core` and `producer`, one rule that both sides must share.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you place the shared rule.

# Base

`main` at `32636dd5`. Your branch: `fix/35/deep-nesting`.

# Facts

- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/internal/NestingDepth.kt` holds `MAX_NESTING_DEPTH = 128` and `exceedsNestingDepth`, which works on a parsed `JsonElement`. Only `JsonFrameDecoding.kt` uses it.
- A test that was not kept showed it with nested boxes that have a background: 62 are shown, 63 end in `Problem(AnswerUnreadable)`.
- Each level of children takes 2 JSON levels, a slot takes 4, and a list inside the values of an app component takes 2. So the number of boxes alone does not say how deep the JSON is.
- `ProducerLimits.documentBytes` is checked on the encoded frame. Over the limit, the app gets `ScreenUnavailable`, the server gets a "not sendable" event with the limit in its text, the screen is closed and the session goes on. `ProducerSessionScreenTest`, "given a document over the byte limit, when opened, then refuses it and sends a smaller screen", shows all of it. Do the same here.
- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/NotSendableReason.kt` lists the reasons that the reader gives.

# What to change

1. One rule in `core`, beside `MAX_NESTING_DEPTH`, that tells for an encoded frame whether the decoder would refuse it for its depth. The decoder and the producer use the same limit. A scan of the encoded bytes that counts open objects and arrays outside of strings is exact and needs no second copy of the document rules. If you take another way, it must be exact too, with values and slots counted. Escaped quotes and brackets inside a text must not count.
2. The producer checks it where it checks `documentBytes`, for the first screen and for each later one, and refuses in the same way. The event names the depth limit and says in plain words what to do: fewer boxes inside each other.
3. A codec that a server gives itself, if the API allows one, must not break: say in the report what happens for a codec that is not JSON.
4. Measure the cost of the check once, for a document of 1,000 rows, against the time to encode it. Give both numbers in the report. If it is more than a tenth of the encoding, look for a cheaper way and say what you did.

# Tests first

- `core`: a frame exactly at the limit is accepted by the rule and by the decoder, one level more is refused by both. Text with brackets, quotes and backslashes in it does not count. A list value and a slot count. Use the real codec for the frames, so that the test cannot drift from the wire format.
- `producer`, `ProducerSessionScreenTest`: a screen nested past the limit gives `ScreenUnavailable` and a not sendable event, and the session then opens a normal screen. A screen just under the limit is sent.
- `producer`: a screen that is open and then grows past the limit after a state change is refused in the same way as one that grows past the byte limit. Look at what the byte limit does there and match it.
- `contract-tests`: the deepest screen that the producer sends is shown by the consumer.

Each new test must fail on the base for the reason in its name, or say in the report which one already passed.

# Commands

- `./gradlew :core:jvmTest :producer:test :contract-tests:jvmTest`
- `./gradlew :core:apiCheck` or the task the repository uses for the public API, if there is one. Nothing public may be added without the internal API marker that `core` uses.
- The full check of the common rules, once, on the last commit

# Commits

Two: `feat(core): tell whether a frame is nested too deeply to be read` and `fix(producer): refuse a screen the app cannot read for its depth`. Each one builds and passes its tests alone.

# What could go stale

- `specs/001-consumer-catalog-bridge/contracts/messages.md`, rule 3: add this case to the list of screens that give `ScreenUnavailable`, in a few words.
- `docs/limitations.md`: one sentence with the limit in boxes, about 60.
- Do not change `research.md`: another branch splits that file.

# Out of scope

A higher limit, a limit on the size of an incoming frame (task T088), a flatter wire format.

# When stuck

If the check cannot sit beside the byte check without changing a public type, stop and report the options.
