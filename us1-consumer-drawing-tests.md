Crew role: worker · Dispatched by: engineering-manager · Item: #35 (nothing tests how the app draws a server screen)

# Goal and why

User Story 1 promises that the app draws what the server sent: text in its color, size, alignment and lines, boxes with their background and border, and descriptions for accessibility. Someone removed each of these in turn from the consumer, and every test that runs in our checks still passed. Some have a test on a phone, which no check runs. Write tests that run on the desktop and fail when the app draws something wrong.

# Size

Medium: only tests, in one module.

# Skills

`build-and-verify` before the first Gradle command.

# Base

`main` at `32636dd5`. Your branch: `test/35/drawn-screen`.

# Facts

- What draws: `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/`. `DocumentText.kt` turns a `TextStyleSpec` into a `TextStyle`. Find the files for decoration and semantics beside it.
- Desktop tests live in `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/`. `testing/DesktopScene.kt` draws a document, and `internal/document/` has the tests closest to these. Shared fixtures (`documentOf`, `plainStyle`, `DrawnTestDocument`, `textLayoutOf`) are used by `consumer/src/androidDeviceTest/.../internal/document/DocumentTextTest.kt`. Use what already exists before you write a new fixture.
- Device tests that show what to check: `DocumentTextTest.kt`, `DocumentDecorationTest.kt`, `DocumentSemanticsTest.kt` in that folder, `SsrScreenTest.kt:193` (the retry button) and `SsrScreenSizeTest.kt:105` (a document Compose cannot measure). Leave them as they are.

# Tests to write

For each one: draw a document and look at the result, either the text layout, the semantics, or the pixels. Do not call the mapping functions of the main code and do not compare with a value taken from them.

1. A text is drawn in its color and its size.
2. A text with one line and an ellipsis shows one line that ends in an ellipsis. A text with `Clip` and two lines shows two.
3. A centered text, an end aligned text and a line height.
4. An italic text, and a text in another weight.
5. A text with no family is drawn with the bundled Roboto. `DesktopBundledFontsTest.kt` may hold part of this: say what it misses.
6. A box with a background, with a border and with rounded corners: read pixels inside, on the border and outside the corner.
7. A description, a heading and a role reach the semantics tree, for a box and for a text.
8. The retry button of the default problem message asks for the screen again.
9. A document that Compose cannot measure at this density gives the problem `AnswerUnreadable`, not a crash.

If one of them cannot be seen on the desktop, say why and leave it out.

For each test, break the main code once (drop the color, the size, the alignment, and so on), see that exactly this test fails, and undo the break. A test that shares a break with another one is fine, but each break in this list needs a test that fails: color, size, `maxLines`, overflow, alignment, line height, italic, weight, font family, background, border, corners, description, heading, role, retry, unmeasurable document.

# A flaky test nearby

`SsrScreenViewportSidesTest` failed once with "Dispatchers.Main is used concurrently with setting it". `ViewportScreenUnderTest.kt:255-275` sets the main dispatcher and resets it. Find which earlier test still uses the main dispatcher at that moment, prove it, and fix that in a commit of its own. If you cannot make it fail in about 20 runs of the whole `:consumer:jvmTest` with all cores busy, write down what you read in the code and leave it.

# Commands

- `./gradlew :consumer:jvmTest`, three times in a row on the last commit
- `./gradlew :consumer:check`
- The full check of the common rules is not needed, because only tests change.

# Commits

One per topic, for example `test(consumer): check the color and size of a drawn text`. Each one passes alone.

# Out of scope

Main code. If a test shows that the app draws something wrong, do not fix it: leave the test out, and put the case with its numbers first in the report. Device tests, the switcher, clicks, fonts from the app.
