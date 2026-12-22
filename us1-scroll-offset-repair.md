Crew role: worker · Dispatched by: engineering-manager · Item: #484 (repair after the review)

# Goal and why

The review of `fix/35/scroll-offset` passed with three small findings and showed one older fault in the same lines. Fix all four, so that a scroll is sent with the right place and the right length for its own content.

# Size

Small: one function of the reader, its test class.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `fix/35/scroll-offset`, head `437eff09`, one commit on `32636dd5`. Your branch: `crew/us1-scroll-offset-repair`, made from that head. Add your work as new commits on top and leave the first commit as it is.

# Read first

The review: `git fetch origin crew/report-us1-scroll-offset-review`, then `git show FETCH_HEAD:cloud-report.md`. It has the probes with their numbers.

# Facts

- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScrollReading.kt`: `contentBox` finds the box of the scrolled content, `readScroll` writes the node. `readScroll` takes the length of the content from `ScrollState.maxValue`.
- `ScreenReader.kt`, `readScrollIn`, calls both.
- Compose centers content that reports a size outside its constraints. The place of such content on the axis that does not scroll is then not the edge of the viewport.

# What to change

1. Finding 1. Content with a `required*` size directly after the scroll keeps its centering on the axis that does not scroll. For `Column(Modifier.size(50.dp).verticalScroll(state).requiredWidth(80.dp))` with 40 dp boxes, they are at x -15, as on the server. The review also measured `requiredWidth(20.dp)`: x 15. On the axis that scrolls, the start of the content is still the start, wherever the server scrolled to. For content that is shorter than the viewport on the scrolling axis, such as `requiredHeight(20.dp)` in a vertical scroll of 50 dp, the server shows it at y 15 and the document must say the same. The review suggests a rule and did not try it: take the axis that does not scroll from the box of the viewport, and the scrolling axis from the content's box only when the content is longer than the viewport.
2. The older fault. Two containers that share one `ScrollState` are both sent with the content length of the one that was measured last. Take the length from the content's own box and not from `ScrollState.maxValue`, so each container has its own. The length is never less than the viewport. After this the reader may not need the `ScrollState` at all: then remove what is left unused.
3. Finding 2: add the missing `// Arrange` to "given an app component in a moved scroll".
4. Finding 3: remove the parameter of `verticalScrollOfRows` that never changes.

# Tests first

In `ScreenReaderTest.kt`, or in a new `ScrollReadingTest.kt` beside it if the class gets too large for detekt:

- the `requiredWidth(80.dp)` case, at scroll 0 and moved
- the `requiredHeight(20.dp)` case in a vertical scroll
- two vertical scrolls of 50 dp that share one state, one with 3 rows of 40 dp and one with 6, in both orders. The document says 120 and 240.

Each must fail on `437eff09` for the reason in its name. After the change, break each part once and see its test fail.

# Commands

- `./gradlew :producer:test :producer:detekt --configuration-cache` on each commit
- the full check of `common.md`, once, on the last code commit
- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`

# Commit messages

- `fix(producer): keep content centered across a scroll`
- `fix(producer): size each scroll by its own content`
- `test(producer): follow the test layout in the scroll tests`

# What could go stale

`docs/limitations.md`, section "Scroll containers and lazy lists", and the KDoc of `readScroll` ("Its content is its own size plus how far it can scroll").

# Out of scope

The consumer, the wire messages, a start position in the document, `research.md`.

# When stuck

If the length from the content's box differs from the viewport plus `maxValue` in a case with one state, for example by a rounding step or with padding after the scroll, stop at that case. Say which numbers you saw and which one Compose scrolls to.

# Report

As in `common.md`, plus a table with the cases above: the old values, the new values and what the server draws.
