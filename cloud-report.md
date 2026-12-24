CHANGES REQUESTED

# Review of five small deliveries (small-second-wave-review)

| Row | Head | Verdict |
|---|---|---|
| 78 | `5c9c638` | PASS |
| 79 | `d28a036` | PASS |
| 80 | `9a7e0d9` | PASS |
| 82 | `2c7fb14` | CHANGES REQUESTED |

Base of every row: `fb75ea90`. The brief's title says five deliveries, but its table has four rows. All four rows are reviewed.

## Setup, for every row

Gradle ran with `LANG` and `LC_ALL` set to `C.UTF-8`, and with `-I <init script>` that points Maven Central at its Google mirror. The script is outside the repository. The first tries without a working mirror exited 1 on dependency downloads.

## Row 78: `test/78/state-change-in-slot` at `5c9c638`

PASS

Findings:

- minor, `specs/001-consumer-catalog-bridge/tasks.md:257`: T072 names `SlotsTest.kt`, which holds one of its cases. The other cases are covered in other files, and the line does not say so. A reader of the tick will look in `SlotsTest.kt` and not find them. Fix: add a "Built:" sentence that names the files, as T073 does.
- nit, `tasks.md:258` and `:265`: T073 says it waits "once T072 and T074 land", and T077 says the remaining tests "are tracked in T072 and T074". Both get stale when rows 78 and 80 land.
- nit, `tasks.md:257`: the new tick is `[X]`. Row 80 writes `[x]`.

Checks:

1. Brief: one new test file and one tick, in one commit with the asked message. Nothing outside the scope changed. T072 is complete across the tree: slot content and app components (`LiveScreenNestingTest`), nesting (`LiveScreenNestingTest`, three levels), a slot not given (`ConsumerComponentTest`, at the hole call), an empty slot with `space = null` (`ScreenReaderHoleTest`, `LiveScreenSlotReportTest`), state change (`SlotsTest`). I read these tests; they ran in the module run below.
2. and 3. No product code changed.
4. `./gradlew :producer:test --tests '*SlotsTest'` exit 0. With the brief's break in `FrameNumbering.kt` it exits 1, no fourth frame at `SlotsTest.kt:42`. With my break (`ScreenReader.kt` keeps the first non-empty nodes it read for a slot) it exits 1 the same way. A third probe, `onInvalidated = {}` in `LiveScreen.kt`, exits 0: other wake paths still deliver the change, so this is not a fault of the test. All undone.
- Expected values: the expected texts are constants in the test. The revision check compares two frames, which is the behaviour.
5. One commit. `./gradlew :producer:test :producer:detekt` on the head exit 0.
6. No finding. Names, the three sections, named arguments and imports follow the rules.
7. See the findings above.

## Row 79: `test/79/nested-slots-on-the-consumer` at `d28a036`

PASS

Findings:

- nit, `specs/001-consumer-catalog-bridge/tasks.md:258`: T073 lists `SlotBindingTest.kt` and `SsrScreenSlotTest.kt` as built, and not the new `SlotRenderingTest.kt` in `jvmTest`. The brief said not to edit `tasks.md`, so this is for whoever closes T073.

Checks:

1. Brief: one new test file and one commit with the asked message. The document, the bindings and the expected 20 and 42 match the brief. Nothing outside the scope changed.
2. and 3. No product code changed.
4. `./gradlew :consumer:jvmTest --tests '*SlotRenderingTest'` exit 0. `MeasuredTree.kt` with `component = { }`: exit 1, `expected (20.0, 42.0) but was null`. `SlotContentBox.kt` with `place(x = 1, y = 0)`: exit 1, `was (22.0, 42.0)`. My break, the inner component's slot nodes drawn without the `Card` binding: exit 1, `was (15.0, 35.0)`. All undone.
- Expected values: 20 and 42 are constants with their sums in a comment. Nothing is read from the code under test.
5. One commit. `./gradlew :consumer:jvmTest :consumer:detekt` on the head exit 0.
6. No finding.
7. See the finding above.

No device test ran.

## Row 80: `test/80/two-level-slot-contract` at `9a7e0d9`

PASS

Findings:

- minor, `specs/001-consumer-catalog-bridge/tasks.md:258`: T073 still says it waits "once T072 and T074 land". With T072 and T074 ticked, that sentence is stale. It is harmless until both branches are merged.
- nit, `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/SlotContractTest.kt:79`: when the nesting is lost, the test fails only after the one minute `runTest` timeout, with no hint of what is missing. The brief expects this. A bounded wait that reports the last pending document would say more.

Is all of T074 built? Yes. The file is at the named path, the screen has two levels of slots, each slot holds one server text and one app component, and the test compares nesting and positions on the consumer's side.

Checks:

1. Brief: one new test file and one tick, in one commit with the asked message. Nothing outside the scope changed.
2. and 3. No product code changed.
4. `./gradlew :contract-tests:jvmTest --tests '*SlotContractTest'`. `SlotLayout.kt` with `place(x = 0, y = 1)`: exit 1, `Outer text expected 0.0 but was 0.2`. `ScreenReader.kt` dropping components from `slotNodes`: exit 1, `runTest` timeout after 1 minute. My break, slot nodes positioned from the screen root and not from their slot: exit 1, `Outer text expected 8.0 but was 24.0`. All undone.
- Expected values: the positions are constants that follow from the paddings and heights of the screen. Nothing is read from the output.
5. One commit. `./gradlew :contract-tests:jvmTest :contract-tests:detekt` on the head exit 0.
6. No finding.
7. See the first finding.

## Row 82: `fix/82/name-every-required-slot` at `2c7fb14`

CHANGES REQUESTED

Findings:

- medium, `compiler-plugin/src/test/kotlin/dev/tonholo/ssrcompose/compiler/producer/BridgeSlotsTest.kt:35`: the test passes with the feature taken out. It calls `Panel(content = {})`, and an empty lambda also fits a callback. Case: in `BridgeParameterMapping.kt`, add `accepts == SlotAccepts.Producer -> BridgeParameterKind.ActionOfText` to the slot branch. The bridge then takes a remote action, and a server cannot put any content in the slot. Proof: with that change `./gradlew :compiler-plugin:test` exits 0, so no test of the module catches it. Fix: give the slot composable content, for example `Panel(content = { Panel(content = {}) })`. I tried that line: it passes on the head (exit 0) and fails under the change (exit 1, `COMPILATION_ERROR`). The brief gave the weak source, so the worker followed the brief.
- nit, `specs/001-consumer-catalog-bridge/spec.md:265` and `research.md:207`: both still say the message names "the composable and the slot". `producer-api.md` now says "each such slot".

With one slot, is the message word for word what it was? Yes. The new code builds `slot 'x' receives` inside the same two halves of the sentence. `UnplaceableExpectation.kt` pins the full text, it is unchanged, and `UnplaceableComponentTest` passed.

Checks:

1. Brief: the two commits, the two tests and the two documents are there. The added test for two slots is inside the brief's text. Nothing outside the scope changed.
2. `messageOf` has two callers, `UnplaceableBridgeMarker.kt` and `BridgeBodyGenerator.kt`. Both only pass the text on. With no required slot with arguments it still returns null. Many slots make a long message, which is bounded by the component's parameters.
3. The finding has its proof above.
4. `UnplaceableMessageTest`, `BridgeSlotsTest` and `UnplaceableComponentTest` on the head: exit 0. `.take(n = 1)`: exit 1, both message tests fail. My break, names sorted: exit 1, both fail. `accepts == SlotAccepts.Producer -> null`: exit 1, `BridgeSlotsTest` fails. The change to `ActionOfText`: exit 0, the finding. All undone.
- Expected values: the messages are written by hand in the tests.
5. `./gradlew :compiler-plugin:test :compiler-plugin:detekt` on `cdf2550` exit 0 and on `2c7fb14` exit 0.
6. No finding. Both commit messages are one line with no trailer.
7. See the nit.

Full check on `2c7fb14`: `./gradlew build -x functionalTest --continue --configuration-cache` exit 1, with one failure, `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (the run is root). `check-links.py` exit 0, `sync-agents.py --check` exit 0.

## All four together

They fit. The five commits of the four branches cherry-pick onto `fb75ea90` with no conflict, also the two ticks in `tasks.md`. The full check on that throwaway branch exits 1 with only the same root failure. `check-links.py` and `sync-agents.py --check` exit 0. The branch was not pushed.

`main` has moved past `fb75ea90`. I did not try the branches on the new `main`.
