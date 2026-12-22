Crew role: worker · Dispatched by: engineering-manager · Item: #35 (parts of a server screen that no test reads)

# Goal and why

The producer turns a composed screen into a document. Someone removed the reading of alignment, italic, role and text semantics in turn, and the tests of the producer still passed, or only tests about something else failed. A mistake there would move centered text to the left or make a screen reader say nothing. Write the tests that fail when one of these is lost.

# Size

Small to medium: only tests, in one module.

# Skills

`build-and-verify` before the first Gradle command.

# Base

`main` at `32636dd5`. Your branch: `test/35/read-screen`.

# Facts

- What reads: `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/` (`ScreenReader.kt`, `TextReading.kt` and the files beside them).
- The tests: `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScreenReaderTest.kt` composes a screen, reads it and compares nodes. `TextAlignReadingTest.kt` tests only the function that maps an alignment, so nothing shows that the reader uses it.
- Another task changes how a scroll is read, in `ScrollReading.kt` and in the scroll tests of `ScreenReaderTest.kt`. Do not touch the scroll tests, and put your tests in a new class beside it if `ScreenReaderTest.kt` is already large.

# Tests to write

Compose a screen with the public composables of the producer and foundation, read it, and check the document:

1. A centered text, an end aligned text, and a left aligned text in a right to left layout.
2. An italic text and a text in another weight, both with a font file the bundled Roboto has.
3. A box marked with a role, for example a switch, and a text with a role.
4. A box with a description, and a text with a description. A text marked as a heading.
5. Through a session, as `ProducerSessionScreenTest` does: a device with a font scale of 1.3 and its size curve gets a larger text, and a right to left device gets its row in the other order. The expected values come from the size curve and the widths you give, not from the code under test.

For each one, remove the reading of it from the main code once, see that this test fails, and undo the break.

# Commands

- `./gradlew :producer:test`
- `./gradlew :producer:check`
- The full check of the common rules is not needed, because only tests change.

# Commits

One per topic, for example `test(producer): check that the reader keeps the alignment of a text`. Each one passes alone.

# Out of scope

Main code. If a test shows that the producer reads something wrong, do not fix it: leave the test out, and put the case first in the report. Scrolls, clicks, app components, fonts from the app.
