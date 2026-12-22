Crew role: worker · Dispatched by: engineering-manager · Item: #35 (a scroll that the server moved loses content on the device)

# Goal and why

A server screen can start a scroll away from its beginning, for example with `rememberScrollState(initial = 600)`, move it later with `scrollTo`, or use `reverseScrolling = true`. Today the producer sends the children where they are at that scroll position. The device always starts at the beginning and cannot scroll before it, so the user can never reach the part above. Send the children where they are inside the content, so everything can be reached.

# Size

Small to medium: one place in the reader, its tests, a line in the docs.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you decide anything about the contract.

# Base

`main` at `32636dd5`. Your branch: `fix/35/scroll-offset`.

# Facts

- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScrollReading.kt` writes the `Scroll` node. It takes the `ScrollState` from the inspector values of the modifier, and uses only `maxValue`. `ScreenReader.kt:239` (`readScrollIn`) reads the children with positions relative to the scroll's box.
- A test that was not kept showed this, for five rows of 200 dp in a scroll 300 dp high, at density 5:
  - `rememberScrollState(initial = 600)`: children at y -120, 80, 280, 480, 680
  - `verticalScroll(reverseScrolling = true)`: children at y -700, -500, -300, -100, 100
  - both must be 0, 200, 400, 600, 800
- Compose places the content at `-value` along the axis, and with `reverseScrolling` at `value - maxValue`. Check this in the source of the foundation version that the build uses, and say where you saw it. The inspector values of the modifier also hold whether it is reversed.
- The device scrolls on its own and sends nothing back (rule in `specs/001-consumer-catalog-bridge/contracts/producer-api.md`: `verticalScroll` and `horizontalScroll` are supported). There is no field in the document for where a scroll starts, and this task adds none.

# What to change

1. The children of a scroll are placed from the start of its content, on both axes, reversed or not, whatever the server's scroll position is.
2. A server that moves its own scroll state and changes nothing else gives the same document as before the move. Then no new screen is sent. Show it with a test through a live screen, as `LiveScreenTest` does.
3. Say in `docs/limitations.md`, section "Scroll containers and lazy lists", in one or two sentences: the device always opens a scroll at the start of its content, so an initial position or a `scrollTo` on the server is not followed. With `reverseScrolling` the device also starts at the top or left edge and not at the end.

# Tests first

In `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScreenReaderTest.kt`, in the style of "given a vertical scroll of fixed rows, when read, then it is a scroll node holding all its content" (line 236):

- a vertical scroll that starts away from the beginning
- a vertical scroll with `reverseScrolling`, at its start and moved
- a horizontal scroll that starts away from the beginning, left to right, and one right to left. In a right to left layout Compose reverses a horizontal scroll by itself: find out what the reader gives today, and make it right.
- a scroll inside a scroll, both moved
- a box with a background inside a moved scroll, with a text in it: the text keeps its place inside the box
- an app component inside a moved scroll

Also the live screen test of point 2. Each new test must fail on the base for the reason in its name, or say in the report which one already passed.

# Commands

- `./gradlew :producer:test --tests '*ScreenReaderTest' --tests '*LiveScreenTest'`
- The full check of the common rules, once, on the last commit

# Commits

`fix(producer): place scrolled content from its start`. The docs line belongs in the same commit.

# What could go stale

Search `ScrollState`, `scroll` and `reverseScrolling` in `specs/`, `docs/` and `samples/`. Report a sentence that is wrong now. Do not change `research.md`: another branch splits that file.

# Out of scope

A start position in the document, scrolling a lazy list, the consumer, the windowing of far children.

# When stuck

If a scroll position is not known when the screen is read, for example before the first layout, say what you saw and take the choice that keeps all content reachable.
