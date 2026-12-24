UNFINISHED

# Review of five small deliveries (small-second-wave-review)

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
