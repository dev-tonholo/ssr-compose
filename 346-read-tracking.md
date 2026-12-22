Crew role: system-architect · Dispatched by: engineering-manager · Item: #346, which state writes should delay a new screen

# Goal and why

Mode: design, with a small prototype that proves or kills the idea.

When a new document arrives, the consumer composes and measures it off screen, between two frames, and shows it at once when every size matches. It does not do that when it saw any Compose state being written in the meantime, because a component may have changed its own size. Then the document waits one more frame, and off-screen sizes are thrown away and measured again.

Today every write in the whole process counts. A review bot is right that a chat list, a ticker or any other part of the app that writes state at that moment makes the new screen wait a frame, although the write has nothing to do with it. The same rule also delays every component that writes state while it is first composed or measured, such as one with `BoxWithConstraints`, a scroll, a lazy list or a vector painter. The owner asked for the best experience for the person who uses the app, so we want to know if only the writes that can change a held size could count.

# Size

One design question, one prototype, one written answer. No production pull request comes out of this run.

# Skills

`system-architecture` first, `build-and-verify` before the first Gradle command.

# Base

Branch `test/346/slot-component-growth`, commit `3b7c275e96a9cd91ec951c8afccba44855a7f4f6`. Your branch for the prototype and its tests: `crew/346-read-tracking`.

# Read

- `specs/001-consumer-catalog-bridge/design/R20-measuring-on-arrival.md`
- Rule 3f in `specs/001-consumer-catalog-bridge/contracts/messages.md`, and `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md`
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PendingMeasure.kt` (`measureNewSlot`, `measureOnArrival`, `composeAndMeasure`, `dropSizesOlderThan`, `confirms`) and `internal/measure/StateWrites.kt`
- The tests `PendingMeasureTest`, `MeasureOnArrivalTest`, `StateWritesTest` in `consumer/src`
- The source of the Compose runtime and UI version this repository uses. The source jars are on Maven Central. Do not answer from memory.

# The question

Can the consumer record which states the held tree read while it was composed and measured, for example with `Snapshot.observe` around `precompose` and `premeasure`, and count a write only when it hits a state the tree had already read?

Settle each of these from the source, with the file and the function, and with a test in the prototype:

1. Does an outer read observer hear the reads of a slot's composition, which runs in the recomposer's own snapshot, and the reads of the measure pass, which the layout observes on its own?
2. What does the observer hear for `derivedStateOf`, when the value is calculated in the window and when another part of the app has calculated it already? If a cached one hides the state below it, how does the consumer stay safe?
3. What about a read that happens in an effect, in `snapshotFlow`, in a `SubcomposeLayout` below the component, in a composition local that holds a state, and in `onSizeChanged` or `onGloballyPositioned`?
4. A state that is written first and then read in the same window is not old. Can the order be told reliably, also when the write comes from another thread or from a mutable snapshot that is applied later?
5. A component that inserts or removes nodes without a state read, or that calls `requestLayout` or `invalidateMeasurement` from a modifier node: is that a gap today, and does the idea make it wider?
6. What does it cost? Time one arrival with 1 and with 200 components on the JVM, with and without the observer.
7. Which components from the list above would then be shown on arrival, and which would still wait?

Compare it with at least one other way, such as asking the held tree whether something in it was invalidated, and with keeping today's rule.

# What must not get worse

An old size must never confirm a document in a case where today's rule catches it. If the idea has such a case, say which one, how likely it is in a real app, and whether a simple fallback closes it (for example: count every write as soon as the tree read something the consumer cannot follow).

# Done

The report has: a recommendation in one paragraph; the answers 1 to 7 with proof; the decision table for which writes count; the smallest change to the code, as a list of slices with files, tests and the size of each; the new wording for rule 3f and for `R20-measuring-on-arrival.md`; what is not known without a phone. Every claim about Compose names the source file. If the answer is to keep today's rule, say so plainly and give the sentence the design note should have about writes from other parts of the app.

# Commands

- `./gradlew :consumer:jvmTest --tests '*PendingMeasure*' --tests '*MeasureOnArrival*' --tests '*StateWrites*' :consumer:detekt --configuration-cache`
- If you recommend the change: the full check of the common rules, once, on the prototype.

If Maven Central answers 429, wait two minutes and run the same command again.

# What could go stale

Another run repairs the same files on `crew/346-stack-bots` right now. Do not wait for it. Say in the report which lines of your prototype touch `composeHeld` and `dropSizesOlderThan`.

# Out of scope

The number of effect turns, the producer, the protocol, the measurement of components that are already on the screen, a run on a phone.

# When stuck

If the runtime source cannot be fetched, say so and answer only what a test can show.
