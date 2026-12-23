Crew role: worker · Dispatched by: engineering-manager · Item: #385 (T128, slice 5: `FontVersionChanged`)

# Goal and why

An app can get new fonts while a server screen is open. It then sends `FontVersionChanged`, and today the producer ignores it: the screen goes on in the old fonts. After this slice the producer lays the open screen out again in the fonts of the new version and keeps the state of the screen, or it refuses the session when it does not hold that version. This is rule 3e of `specs/001-consumer-catalog-bridge/contracts/messages.md`. No app can reach it yet, because the admission still refuses every font version until slice 7. So it is tested with injected held fonts, as slice 4 is.

# Size

Medium to large: about ten production files of `producer` and their tests, at most 1,100 changed lines. If you go past that, stop at a commit that builds alone and report what is left.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the threads and for what a session owns.

# Base and branch

Your branch is `crew/385-font-change`, made from `a7aabd4f` on branch `crew/385-session-fonts-base`. That base is `main`, then the six commits of the open pull request about the size of an open screen, then the four commits of slice 4.

# Facts and decisions

- The design is `git show origin/crew/cloud-briefs:385/design.md`. Read "A session", "A font change while a screen is open", "Two traps in today's code", "Refusal after acceptance", "5. Invariants" and "Slice 5: `FontVersionChanged`". It has the shapes of `FontChanges`, `FontChange`, `WantedFonts` and `untilNextWindow`, and the reason for each. Where this brief and the design differ, this brief wins.
- The design is older than your base. `LiveScreen` now also has `resize(setup)` with a holder of the latest setup, and `ViewportChanged` reaches it through `Measurements` and `OpenedScreen.resize`. In `sendChanges` a new density raises `measuringContext` on the scene thread already. Your raise goes to the same thread, so the counter needs no atomic any more.
- `resize` and a font change can both wait for the same render. The render must then use the new size and the new fonts together, and an old report must be stale. Write a test for it (test 11).
- An event queue keeps one `ContextChanged` only. So the wanted fonts live in a holder, `WantedFonts`, and never travel in the event.
- In one step on the scene thread, before the reports of the same batch are applied: raise the context, set `consumer.fonts` from the holder, and note that a read is owed. The writes happen inside one mutable snapshot.
- `LiveScreen` gets one hook for this, `applyContext`. Later work adds the device values to the same hook, so its name and its KDoc must not speak of fonts only.
- A full send window does not hold back that step. It only delays the render.
- The timer branch goes before `incoming` in `Conversation.handleNext`, next to the one for measurements. A busy app must not be able to starve it.
- A change to no version is always held. The session gets `ConsumerFonts()`, which is Roboto only.
- A change to the version already in use costs one unit of the limit and does nothing else.
- Each change takes one unit of the limit of `TriggerBudget`. Over the limit only the latest change is kept, and it is applied when the next second starts. "Nothing waits" and "a change to no version waits" are two different states.
- A version that is not held ends the session. `Refused` must be the last message. A send that is in progress goes out whole first. Look at how `ProducerSession` sends a refusal before acceptance and use the same kind, `FontVersionNotSupported`, and the same text.
- `ProducerEvent.Refused` gets `introduction.copy(fontVersion = <the version asked for>)`. Its KDoc says today when it happens: extend it.
- A frame carries the font version it was laid out with. `sendScreen` copies it from the frame, never from the session. Slice 4 did this. Keep it.
- `Conversation.kt` has about 290 lines and detekt limits the number of functions of a class. Put the new behaviour in `FontChanges` and `WantedFonts`, and keep the additions to `Conversation` small.

# Files to change

In `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`: new `internal/session/FontChanges.kt` and `internal/session/WantedFonts.kt`; `internal/session/Conversation.kt`, `internal/session/TriggerBudget.kt`, `internal/session/ScreenOpening.kt`, `internal/session/OpenedScreen.kt`, `internal/LiveScreen.kt`, `ProducerEvent.kt`.

Tests next to `ProducerSessionFontTest` and `LiveScreenFontsTest`. `testing/TestHeldFonts.kt` and `testing/TestLiveScreens.kt` have the helpers of slice 4. The session tests run in `runTest`, as all of them do now: no `runBlocking`.

# Proof

The ten tests of the design's table for slice 5, each red first, and red again under its own break. And one more:

| # | Test | Break |
|---|---|---|
| 11 | given a new size and a new font version that both wait, when the screen renders, then one frame has both, and a report from before them is ignored | Apply the wanted fonts after the render |

`given`, `when` and `then` go in the name of each test. Never compare with a value that the code under test gave you.

Every existing test of `contextChanged()` and of `resize` passes without a change. If one needs a change, say in the report which one and why.

# Commands

- `./gradlew :producer:test --tests '*FontChange*' --tests '*WantedFonts*' --tests '*TriggerBudget*' --tests '*LiveScreen*' --tests '*ProducerSession*'` while you work
- `./gradlew :producer:check :contract-tests:check`, on each code commit
- Ten runs of the new session tests in a row on the last commit, to find a test that fails now and then: `for i in $(seq 10); do ./gradlew :producer:test --rerun --tests '<your new session tests>' || break; done`
- The full check of the common rules, once

# What could go stale

- `docs/limitations.md`: the sentence that says a font version change is ignored.
- `specs/001-consumer-catalog-bridge/contracts/font-bundle.md`, "How the two sides agree at run time": it lists acting on `FontVersionChanged` as not built.
- `specs/001-consumer-catalog-bridge/contracts/messages.md`, rule 3e, and the KDoc of `LiveScreen.contextChanged`, `LiveScreen.resize` and `ProducerEvent.Refused`.

Say only what is true after this slice. The app still cannot use a font version, because admission refuses it.

# Out of scope

Admitting a font version (slice 7), the font resolver of a scene (slice 6), `consumer`, `core`, `DeviceChanged`, `Trigger`, `Switched`, and any clean-up that your change does not need.

# When stuck

If the refusal cannot be the last message without a larger change of `ProducerSession`, stop there, describe the two ways you see and report.
