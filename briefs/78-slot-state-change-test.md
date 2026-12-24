Crew role: worker · Dispatched by: engineering-manager · Item: #78

# Goal and why

When state read by the content of a slot changes, the app must get a new screen. No producer test says so. It is the one case of T072 that is left.

# Size and reason

Small, about 80 lines, all test code.

# Skills

`build-and-verify`.

# Facts and decisions

Base: `main` at `fb75ea90`. Branch: `test/78/state-change-in-slot`. `T` below is `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer`.

- `tasks.md:257` lists five cases. Four are covered: content in the reported space (`T/internal/hole/HoleLayoutTest.kt:168`, `T/internal/reader/ScreenReaderHoleTest.kt:77`), app components in a slot (`:179`), nesting (`T/internal/measuring/LiveScreenNestingTest.kt:116`), a slot not given (`T/ConsumerComponentTest.kt:193`).
- `TestScope.testLiveScreen { content }` (`T/testing/TestLiveScreens.kt:35`) gives a `LiveScreen` with an unbounded send window. `screen.frames().test { awaitItem() }` reads frames.
- `T/testing/SentFrames.kt`: `frame.sent()`, `frame.component(name)`, `frame.reportOf(name, width, height, slots)`. `screen.measured(revision, components)` reports.
- `ConsumerComponent(catalogVersion, name, slots = mapOf("content" to { ... }))`. Use `SESSION_CATALOG` (`T/testing/ReadScene.kt:20`).
- `ScaledBasicText(text, style = robotoStyle(sizeSp = 14))`.
- A test may write `mutableStateOf` directly between two frames, as `T/internal/LiveScreenTest.kt:87-103` does.
- A slot has no nodes until its space is reported (`contracts/messages.md:59`).

# Files to change

- New `T/SlotsTest.kt`
- `specs/001-consumer-catalog-bridge/tasks.md`: tick T072 (line 257)

# Exact text or example

1. Compose `Section` with a slot "content". It holds `Box(Modifier.size(width = 200.dp, height = 40.dp))` with one text that reads a state with the value "Before".
2. Take the first frame. Report Section 300 by 100 with the slot space `SlotSpace(maxWidth = 300f, maxHeight = null)`.
3. Take the second frame. Report Section 300 by 120 with the same space, as `LiveScreenNestingTest.kt:70-113` reports twice.
4. Take the third frame. It is not pending, and its slot holds the text "Before".
5. Set the state to "After".
6. Take the fourth frame. Its slot holds "After", and its revision is higher than the third one.

The fixed size matters. Without it the new text changes the size of the slot, and a screen is sent for that reason, so the break below would not fail the test.

If the second frame is already not pending, leave out step 3's report and say so.

| Test name | Break that must make it fail |
|---|---|
| `given text in a slot reading state, when the state changes, then a new screen holds the new text` | in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/FrameNumbering.kt:63`, change `last.document == document` to `last.document.root.id == document.root.id` |

# Commands

From the repository root.

- `./gradlew :producer:test --tests '*SlotsTest' --configuration-cache`
- `./gradlew :producer:test :producer:detekt --configuration-cache`
- The full check of `common.md` once.

# Done

- One commit: `test(producer): send a new screen when state in a slot changes`.
- The break fails the test. Report the failure and undo the break by hand.

# What could go stale

Only the tick of T072.

# Out of scope

Product code and the other test files.

# When stuck

If no fourth frame comes without a break, that is a defect. Report it with the frames you got. Do not fix it.

# Report

As `common.md` says. Verdict: DONE, BLOCKED or DEFECT FOUND.
