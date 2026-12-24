Crew role: worker · Dispatched by: engineering-manager · Item: #79

# Goal and why

An app component inside a slot can have a slot of its own. The app must draw the inner content inside the inner component, at the server's positions. No consumer test draws two levels. This adds a desktop test (part of T073).

# Size and reason

Small, about 130 lines, all test code.

# Skills

`build-and-verify`.

# Facts and decisions

Base: `main` at `fb75ea90`. Branch: `test/79/nested-slots-on-the-consumer`. `J` below is `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer`.

- `tasks.md:258`: "`placed.slot("name")` gives content that draws the slot's `SlotContent` at the boxes the producer gave [...]; nested slots render nested".
- Covered already: one level (`consumer/src/commonTest/.../internal/document/SlotBindingTest.kt:60`), the space report (`SlotContentBoxTest.kt:74`), a slot not given (`ComponentBindingsTest.kt:322`). Do not repeat them.
- Nested components are drawn by `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/measure/MeasuredTree.kt:52-59`. A test with `FakeSlotHost` does not reach this path, so the test shows a whole screen.
- `J/testing/DesktopSsrScreen.kt`: `runSsrScreen(connection, bindings) { scene -> ... }` and `scene.awaitText(text)`.
- `J/testing/DrawnScene.kt`: `scene.textNode(text)` gives the semantics node. Its `boundsInRoot` is in pixels, and the density is 1.
- `J/DesktopSsrScreenTest.kt:37-56` shows how to deliver `ACCEPTED` and a `ProducerMessage.Screen(screen = SCREEN, revision, pending = false, content)` through `FakeConnection`.
- `documentOf(...)` and `componentNode(id, name)` are in `consumer/src/sharedTest/.../testing/DocumentBuilders.kt:19,34`. `textNode(id, family = null, text)` and `SlotContent` use are in `consumer/src/commonTest/.../testing/TextNodes.kt`. Move nodes with `.copy(x = ..., y = ...)`.

# Files to change

- New `J/SlotRenderingTest.kt`

# Exact text or example

Document, all values in dp:

- `Section` at x 10, y 10, 200 by 200, slot "content" 150 by 150 holding:
  - `Card` at x 0, y 20, 100 by 100, slot "content" 80 by 80 holding:
    - a text "Inner text" at x 2, y 4

Bindings:

- `Section`: `Box(modifier = Modifier.padding(all = 5.dp)) { placed.slot(name = "content")() }`
- `Card`: the same with 3.dp

Expected left and top of "Inner text": x = 10 + 5 + 0 + 3 + 2 = 20, y = 10 + 5 + 20 + 3 + 4 = 42. Write the two numbers as constants.

| Test name | Break that must make it fail |
|---|---|
| `given a component with a slot inside a slot, when shown, then the inner text is inside both` | in `MeasuredTree.kt:57` change the `component` lambda to `{ }` |

A second break for the position: in `consumer/.../internal/document/SlotContentBox.kt`, change `placeable.place(x = 0, y = 0)` to `placeable.place(x = 1, y = 0)`. Undo both by hand.

# Commands

From the repository root.

- `./gradlew :consumer:jvmTest --tests '*SlotRenderingTest' --configuration-cache`
- `./gradlew :consumer:jvmTest :consumer:detekt --configuration-cache`
- The full check of `common.md` once.

# Done

- One commit: `test(consumer): draw a slot inside a slot at the producer's positions`.
- Both breaks fail the test.

# What could go stale

Nothing. T073 stays open for the device case. Do not edit `tasks.md`.

# Out of scope

Product code, device tests, the existing test helpers.

# When stuck

If the positions differ from the sums above with no break, report the bounds you got and do not change the expected values.

# Report

As `common.md` says. Say that no device test ran. Verdict: DONE, BLOCKED or DEFECT FOUND.
