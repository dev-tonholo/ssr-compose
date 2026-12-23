Crew role: worker · Dispatched by: engineering-manager · Item: #546 (the first screen takes seconds when the server changes it often)

# Goal and why

A screen with app components that changes ten times per second needs 5 to 10 seconds to appear on the slow reference phone. With 1,000 rows and a changing component on top it did not appear in 72 seconds. The app has everything it needs much sooner. It drops sizes it needs and then refuses every document. Repair the rule that says which components the app measures off screen.

Read the issue text first: `git show origin/crew/cloud-briefs:546-issue.md`.

# Size

Complex: few lines, but in the rule that decides what is composed and measured, on the path of every update.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code. The machine has no Compose skills, so the facts below and the rules in `common.md` stand in for them.

# Base

Branch `crew/546-base`. Your prompt names the exact commit. Your branch: `crew/546-first-screen`, made from that commit.

# How it works today

All paths are under `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/`.

1. A `Screen` with `pending = true` is held aside as a `PendingDocument`. `PendingScreen` composes copies of some of its components off screen, to measure them.
2. `measure/ComponentOwners.kt` decides who may report a component. `ownerOf(id)` says `Shown` when the screen that is shown has the component composed with the same input, else `OffScreen`. `buildOffScreenComponents` lists the copies to compose. It starts only from `latest.askedIds`, the components the document marks `measured = false`, and adds the parents each one needs.
3. `measure/MeasureCollector.kt`, `isConfirmed`, goes over every component on the draw path. It needs a size for each of them, from the shown screen or from the off-screen copies (`MeasureSources.confirmedMeasurementOf`). The contract says the same: rule 3f in `specs/001-consumer-catalog-bridge/contracts/messages.md` wants a measurement "for every app component the document shows, those marked `measured = false` and the others alike".

So a component that is owned `OffScreen` and is not asked for has no size anywhere. It is measured once, while it is asked for. The next document says `measured = true` for it, its copy leaves the composition, and its size is dropped. If another component changed in the same document, that document is pending too, and it can never be confirmed. This repeats for as long as something keeps changing.

It happens in three cases. The third one was found by reading, so prove it with a test before you rely on it:

- Nothing is shown yet, so every component is owned `OffScreen`.
- A new component enters a screen that is shown, while another one keeps changing.
- A component on a shown screen gets a new input once, while another one keeps changing. Its input differs from the shown one, so it is owned `OffScreen`. After the server has its size it is no longer asked for.

# The change

The off-screen copies are the components on the draw path that the shown screen cannot answer for, whether the document asks for them or not.

Going over all components for each pending document on the main thread would cost time on every update of a large screen, and `ComponentOwnersTest`, "given one thousand composed components and one asked, when created, then unrelated inputs stay untouched", guards against it. So find the candidates where the document is prepared:

- `session/ConsumerSession.kt`, `Conversation.decode`, runs `DocumentReconciler.reconcile` in the decoding context. Add there, for a pending document: the ids of the components on the draw path (`applied.drawOrder`) that differ from the document on screen. An id differs when the shown document has no such id in its `drawOrder`, or when its node in `componentsById` is another object (`!==`). With nothing shown, all of them differ. The shown document is the `applied` of `SessionState.Showing`, as `ConsumerSession.shownDocument` gives it, read on the main thread together with `documents.held`. `decode` already starts again when `held` changed meanwhile. It has to do the same when the shown document changed.
- Carry the set in `PendingDocument`.
- `ComponentOwners` starts from `askedIds` and from that set. It skips an id that is owned `Shown`, as today. For an id that is owned `OffScreen` it adds the parents, as today.
- A component that is owned `OffScreen` can hold others in its slots that did not change and are not composed on the shown screen, for example a panel that opens. Its off-screen copy shows the slot, so `isConfirmed` wants their sizes too. So when a component is owned `OffScreen`, the components inside its slots are candidates too, at any depth, and each one is again skipped when it is owned `Shown`.
- A component that did not change, whose parent did not change either, and that is not composed on the shown screen stays out. That is the content of a panel that is closed. Its parent does not show the slot, so `isConfirmed` does not ask for it, and composing it would cost time for nothing.

If you find a smaller rule that gives the same answers in all cases below, take it and say why in the report.

Facts:

- `MeasuringDocument` in `measure/MeasuringDocument.kt` keeps a copy by its id. A copy that stays in the list from one document to the next stays composed and keeps its size. So on the first screen each component is composed once, not once per document.
- A copy inside an off-screen parent is composed by that parent. For it, being in the list only means that its size is recorded (`measuresOffScreen`).
- An id absent from the latest `drawOrder` is never in the list (invariant 14 in `specs/001-consumer-catalog-bridge/design/R20-working-by-change.md`). Keep that.
- What is reported to the server must not grow: `MeasureCollector` sends a size only when it differs from the document or was asked for. Check that a component with a right size that is now measured off screen without being asked for sends nothing.
- `asConfirmed` gives a new object to each component that was asked for. The reconciler keeps an object when the content is equal. So after a confirm, an unchanged component is the same object in the next document.

# Tests first

Each of these is red on the base for the reason in its name. Keep the red output.

1. Contract test in `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/`, next to `FirstScreenContractTest` and with its support code: a real producer and a real app side, a component that changes with every revision, one that never changes, and one that holds server content in a slot. The screen appears although the changing component never pauses. If the support code there has no real measuring, put this test in `consumer/src/jvmTest/.../internal/screen/`, over `PendingHost` with `runControlledScene`, and let the contract test cover what it can. Say in the report what each one covers.
2. The same for a screen that is shown: a new component enters while another one keeps changing.
3. The same for a component that gets a new input once while another one keeps changing.
4. A panel on a shown screen that opens because of a new value, with a component inside that did not change, while another component keeps changing.

And these guard the cost. They may be green before the change, so the break is their proof:

5. A closed panel with components inside, on a shown screen, while another component changes: none of those inside is composed off screen.
6. A shown screen of 1,000 components where one changes: only that one is composed off screen, and the inputs of the others are not compared. The test named above in `ComponentOwnersTest` covers a part of it. Do not weaken it.
7. A pending document whose sizes are all right sends no measurement for the components nobody asked for.

Two tests of `ComponentOwnersTest` say the old rule: "given no shown document, when listing off-screen copies, then only asked components are included" and "given an asked leaf, when listing copies, then only its off-screen chain is kept". Change them to the new rule, with new names. If any other existing test goes red, stop and report which one and why, unless it says the same old rule word for word.

# Texts

- KDoc of what you change, short.
- `specs/001-consumer-catalog-bridge/design/R20-working-by-change.md`, the bullet that starts "`ComponentOwners` takes the latest `AppliedDocument`": add one or two sentences with the new rule, "Since 2026-12-23 (#546) ...". Leave the rest of that page.
- Rule 3f already says the right thing. Do not change the contract.
- `docs/limitations.md`: search for a sentence that says the first screen waits while the server keeps changing. If there is one, correct it. If not, add nothing.

# Commits

One or two, each with its tests and texts, each one builds and passes detekt and its tests alone. For the main one: `fix(consumer): measure every new component of a pending screen`

# Commands

From the root of your checkout:

- `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest` while you build.
- `./gradlew :contract-tests:check --rerun-tasks` once at the end, exit code 0.
- `./gradlew :consumer:check :core:check :contract-tests:check` on each commit.
- The full check of the common rules, once, on the last commit.

# Done

- Tests 1 to 4 were red and are green, 5 to 7 are green and each one fails with its break.
- On the main thread, preparing the list for a shown screen where one of 1,000 components changed looks at the changed ones and at what is inside them, not at all 1,000. Say in the report how you know.

# What could go stale

Search `askedIds`, `offScreenComponents` and `PendingDocument(` in `consumer/`, `specs/` and `docs/` at the end.

# Out of scope

Making the first measuring of 1,000 components faster, `isConfirmed` itself, the producer, the contract, any public signature, any measurement of time. The engineering manager measures on the phone afterwards. Another worker changes `talk` and `receive` in `ConsumerSession.kt` at the same time, so leave these two functions as they are. Do not tick anything in `tasks.md`.

# When stuck

If one of the tests 1 to 4 is green on the base, the description above is wrong for that case. Say so in the report with the test, leave that case out of the change if nothing needs it, and go on.

# Report

As in `common.md`. Also a table: each test, red output before the change or the break that makes it fail.
