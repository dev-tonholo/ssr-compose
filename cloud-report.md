# Run report: desktop tests for what the app draws (#35)

## Read this first: line height on desktop

On desktop, small text is not drawn with the line height the document asks for. The baselines of the inner lines are too far apart. Density 1, no font scale.

| Size (sp) | Line height asked (sp) | Baseline to baseline drawn (px) |
|---|---|---|
| 14 | 20 | 21 |
| 14 | 60 | 62 (baselines 13.18, 75.18, 137.18, 199.18) |
| 14 | 150 | 154 |
| 20 | 60 | 61 |
| 20 | 150 | 153 |
| 100 | 60 | 60 |
| 100 | 150 | 150 |

The last pair of lines is a little closer (61.4 for size 14 and line height 60). The same numbers for 14, 20 and 100 sp at line height 60 come out of a plain Compose `TextMeasurer` with the Roboto file and no consumer code. So this is how Compose desktop lays it out, not the consumer's mapping. I did not check Android, and I did not change main code.

I left the failing case (size 14) out. The line height test uses size 100 and line height 150, where the numbers are right. It still fails when the consumer drops the line height.

## Result

18 new desktop tests and one fix for the flaky test. Branch `test/35/drawn-screen`, last code commit `b6e7072`, base `32636dd5`.

| Commit | Subject |
|---|---|
| `cea9e15` | test(consumer): check the color and size of a drawn text |
| `a885fbc` | test(consumer): check the lines and overflow of a drawn text |
| `8727113` | test(consumer): check the alignment and line height of a drawn text |
| `f93bd03` | test(consumer): check the italic, weight and default font of a drawn text |
| `f67214b` | test(consumer): check the background, border and corners of a drawn box |
| `818d8dc` | test(consumer): check the semantics of a drawn box and text |
| `663b1d9` | test(consumer): check the retry button of the default problem message |
| `947fbb6` | test(consumer): check that an unmeasurable document is unreadable |
| `b6e7072` | test(consumer): end the scene's coroutines before the main dispatcher is reset |

All nine cases of the brief can be seen on the desktop. None was left out, apart from the line height case above.

What `DesktopBundledFontsTest` misses for case 5: it checks that the bundled family measures like the Roboto files. It draws no document, so it passes even if a drawn text never gets that family. The new test draws a text with no family and compares its line width with the Roboto Regular file.

## The flaky test

It failed once in this run, on a check of `663b1d9`: `SsrScreenViewportIntrinsicParentsTest`, "no room for the screen", `IllegalStateException: Dispatchers.Main is used concurrently with setting it` at `resetMain`. The next test then hung, and I stopped that run. The bug is older than this branch, so commits before `b6e7072` can still hit it.

Cause: `runControlledScene` closed its scene and reset the main dispatcher at once. The scene's coroutines were still queued. `runTest` ran them after the body, so they resumed on the real main dispatcher, after their test had ended, while a later test could be setting or resetting it.

Proof, with temporary logging that wrapped the main dispatcher and recorded any dispatch made by a scene whose test had ended: 51, 53 and 57 late dispatches in three runs before the fix, 0 in three runs after it. They came from these tests of `SsrScreenViewport*`, among others:

- "given a collapsed parent that sizes the screen by its height, when shown, then it does not connect"
- "given a dropped connection, when retried, then it connects only once the loading layout has its room"
- "given a later error with the same reason, when retried, then it opens again"
- "given a layout pass ahead of the real one, when the real space grows, then it connects only then"

I did not catch which one of them was running at the moment of the one failure.

Fix: `runControlledScene` now joins the scene's job before `resetMain`. After the fix, `:consumer:jvmTest` passed 20 of 20 runs with busy loops on all cores.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :consumer:jvmTest --rerun`, three times on `b6e7072` | 0, 0, 0 |
| `./gradlew :consumer:check` on `b6e7072` | 0 |
| `./gradlew :consumer:jvmTest --rerun`, 20 times under load on `b6e7072` | 0 each |
| `./gradlew :consumer:jvmTest :consumer:detekt` on `a885fbc`, `8727113`, `f93bd03`, `f67214b`, `818d8dc`, `947fbb6` | 0 each |
| the same on `663b1d9` | first run hung (flaky test above), second run 0 |
| the same on the content of `cea9e15` and of `b6e7072` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew :consumer:detektJvmTestSourceSet :consumer:detektTestJvm --continue` | 1 |

The last command is not part of `check`. It reports findings that were there before. The only one in a file I touched is an `InjectDispatcher` finding on a line I did not change in `ViewportScreenUnderTest.kt`.

## Skipped

- Device tests: no phone and no emulator.
- The full repository check: the brief says it is not needed.
- `LayoutlibRuntimeUnpackTest` is not in the modules I ran.

## Noticed and not changed

- A first break for case 9 changed `isMeasurableAt` to always pass, and no test failed. The consumer reads that function only when the density differs from the one the document was checked at. No desktop test covers that path. The break that the new test catches is in `ReconcileResultAssembly`.
- The retry test covers a screen that is unavailable. It does not cover introducing the app again after a refusal. A device test covers that.
- `runScene` and `runSsrScreen` also do not wait for the scene's job. They run on the real main dispatcher, and I saw no unfinished coroutine after `runScene` in one instrumented run. I did not change them.
- One failure of this flaky kind leaves the main dispatcher broken, so the next test can hang with no time limit.

## Open questions

- Should the line height on desktop be fixed, for example with a line height style in `DocumentText`? Choice taken: main code is out of scope, so I only reported it.

## Red output

The main code existed already, so each red run is a break of the main code. Each break was undone by the reverse edit, and no main file differs from the base. For each break: the edit, the command, the failed tests and the assertion (long messages are cut at 300 characters).

```text
## break color: `color = color.toColor(),` -> `color = androidx.compose.ui.graphics.Color.Black,`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnTextPaintTest -> exit 1
- FAILED given a colored text, when drawn, then its ink has that color[jvm]: java.lang.AssertionError: 
assertEquals(expected = expected.red, actual = inkColor.red, absoluteTolerance = CHANNEL_TOLERANCE)
                        |        |             |        |                        |
                        |        0.2           |        0.0                      0.0078431
tests run: 2
## break size: `fontSize = size.sp,` -> `fontSize = TextUnit.Unspecified,`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnTextPaintTest -> exit 1
- FAILED given a text of size 100, when drawn, then its capital is as tall as that size makes it[jvm]: java.lang.AssertionError: Expected the range <70..73> to contain the value <11>.
tests run: 2
## break maxLines: `maxLines = node.maxLines ?: Int.MAX_VALUE,` -> `maxLines = Int.MAX_VALUE,`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnTextLinesTest -> exit 1
- FAILED given a long text of one line with an ellipsis, when drawn, then its one line ends in an ellipsis[jvm]: java.lang.AssertionError: 
assertEquals(expected = maxLines, actual = layout.lineCount)
                        |                  |      |
                        1                  |      25
                                           TextLayoutResult(layoutInput=TextLayoutInput(text=The producer s
- FAILED given a long text of two clipped lines, when drawn, then it shows two lines and no ellipsis[jvm]: java.lang.AssertionError: 
assertEquals(expected = maxLines, actual = layout.lineCount)
                        |                  |      |
                        2                  |      401
                                           TextLayoutResult(layoutInput=TextLayoutInput(text=The producer 
tests run: 2
## break overflow: `overflow = node.overflow.toTextOverflow(),` -> `overflow = TextOverflow.Clip,`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnTextLinesTest -> exit 1
- FAILED given a long text of one line with an ellipsis, when drawn, then its one line ends in an ellipsis[jvm]: java.lang.AssertionError: 
assertTrue(actual = layout.isLineEllipsized(lineIndex = 0))
                    |      |
                    |      false
                    TextLayoutResult(layoutInput=TextLayoutInput(text=The producer sends a text that is far longer than its box. The producer sends a t
tests run: 2
## break alignment: `textAlign = align.toTextAlign(),` -> `textAlign = TextAlign.Start,`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnTextPlacementTest -> exit 1
- FAILED given an end aligned text, when drawn, then its ink ends at the end of its box[jvm]: java.lang.AssertionError: 
assertEquals(
    expected = ROOT_SIDE_DP,
               |
               400.0

    actual = ink.right.toFloat(),
             |   |     |
             |   23    23.0
             IntRect.fromLTRB(1, 2, 23, 13)

    absoluteTolerance = SIDE_BEARING_TOLERANCE_PX,
        
- FAILED given a centered text, when drawn, then its ink is in the middle of its box[jvm]: java.lang.AssertionError: 
assertEquals(
    expected = ROOT_SIDE_DP / 2,
               |            |
               400.0        200.0

    actual = (ink.left + ink.right) / 2f,
              |   |    | |   |      |
              |   1    | |   23     12.0
              |        | IntRect.fromLTR
tests run: 3
## break line-height: `lineHeight = lineHeight?.sp ?: TextUnit.Unspecified,` -> `lineHeight = TextUnit.Unspecified,`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnTextPlacementTest -> exit 1
- FAILED given a text with a line height, when drawn, then its baselines are that far apart[jvm]: java.lang.AssertionError: 
assertEquals(
    expected = LINE_HEIGHT_SP,
               |
               150.0

    actual = layout.getLineBaseline(lineIndex = 2) - layout.getLineBaseline(lineIndex = 1),
             |      |                              | |      |
             |      326.58594      
tests run: 3
## break italic: `fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,` -> `fontStyle = FontStyle.Normal,`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnTextFaceTest -> exit 1
- FAILED given an italic text, when drawn, then its stem leans to the right[jvm]: java.lang.AssertionError: The stem leans 0 px
assertTrue(actual = lean >= LEAST_ITALIC_LEAN_PX, message = "The stem leans $lean px")
                    |    |  |
                    0    |  8
                         false

tests run: 3
## break weight: `fontWeight = FontWeight(weight = weight),` -> `fontWeight = FontWeight.Normal,`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnTextFaceTest -> exit 1
- FAILED given a bold text, when drawn, then its stem is wider than a regular one[jvm]: java.lang.AssertionError: Bold is 9 px, regular 9 px
assertTrue(actual = bold >= regular * LEAST_BOLD_RATIO, message = "Bold is $bold px, regular $regular px")
                    ||    |  |       | |
                    |9.0  |  9       | 1.3
                    9    false      11.7

tests run: 3
## break font-family: `fontFamily = family,` -> `fontFamily = FontFamily.Default,`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnTextFaceTest -> exit 1
- FAILED given a text with no family, when drawn, then its line is as wide as in the Roboto file[jvm]: java.lang.AssertionError: 
assertEquals(expected = expected, actual = layout.multiParagraph.getLineWidth(lineIndex = 0).roundUp())
                        |                  |      |              |                           |
                        143                |      |              165.26562
tests run: 3
## break background: `return then(other = background).then(other = border)` -> `return then(other = border)`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnBoxDecorationTest -> exit 1
- FAILED given a box with a background, when drawn, then its inside has that color[jvm]: java.lang.AssertionError: 
assertEquals(expected = Color(color = BACKGROUND_ARGB.toInt()), actual = inside)
                        |             |               |                  |
                        |             4294901760      -65536             Color(0.0, 0.0, 0.0, 0.0, sRGB IEC61966-2.1)
tests run: 3
## break border: `return then(other = background).then(other = border)` -> `return then(other = background)`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnBoxDecorationTest -> exit 1
- FAILED given a box with a border, when drawn, then its edge has that color up to the border width[jvm]: java.lang.AssertionError: 
assertEquals(expected = Color(color = BORDER_ARGB.toInt()), actual = outerEdge)
                        |             |           |                  |
                        |             4278190335  -16776961          Color(1.0, 0.0, 0.0, 1.0, sRGB IEC61966-2.1)
        
tests run: 3
## break corners: `val shape = decoration.shape.toShape()` -> `val shape = RectangleShape`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnBoxDecorationTest -> exit 1
- FAILED given a box with rounded corners, when drawn, then nothing is painted outside each corner[jvm]: java.lang.AssertionError: 
assertEquals(expected = listOf(0f, 0f, 0f, 0f), actual = corners)
                        |                                |
                        [0.0, 0.0, 0.0, 0.0]             [1.0, 1.0, 1.0, 1.0]
 expected:<[0.0, 0.0, 0.0, 0.0]> but was:<[1.0, 1.0, 1.0, 1.0]>
tests run: 3
## break description: `semantics.description?.let { description -> contentDescription = description }` -> ``
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnSemanticsTest -> exit 1
- FAILED given a text and a box with a description, when drawn, then each is described by it[jvm]: java.lang.AssertionError: 
assertEquals(expected = listOf(listOf(DESCRIPTION), listOf(DESCRIPTION)), actual = descriptions)
                        |      |      |             |      |                       |
                        |      |      "3 of 5 done" |      "3 of 5 done"           [null, n
tests run: 3
## break heading: `if (semantics.heading) heading()` -> ``
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnSemanticsTest -> exit 1
- FAILED given a text and a box marked as headings, when drawn, then each is a heading[jvm]: java.lang.AssertionError: 
assertEquals(expected = listOf(true, true), actual = headings)
                        |                            |
                        [true, true]                 [false, false]
 expected:<[true, true]> but was:<[false, false]>
tests run: 3
## break role: `semantics.role?.let { nodeRole -> role = nodeRole.toRole() }` -> ``
command: ./gradlew :consumer:jvmTest --console=plain --tests *DrawnSemanticsTest -> exit 1
- FAILED given a text and a box with a role, when drawn, then each has that role[jvm]: java.lang.AssertionError: 
assertEquals(expected = listOf(Role.Tab, Role.Tab), actual = roles)
                        |           |         |              |
                        [Tab, Tab]  Tab       Tab            [null, null]
 expected:<[Tab, Tab]> but was:<[null, null]>
tests run: 3
## break retry: `onClick = retry)` -> `onClick = {})`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DesktopSsrScreenProblemTest -> exit 1
- FAILED given the default problem message, when retry is pressed, then the screen is asked for again[jvm]: java.lang.AssertionError: The screen was not asked for again
assertTrue(actual = askedAgain, message = "The screen was not asked for again")
                    |
                    false

tests run: 2
## break unmeasurable: `root.depthFirst { node -> node.allChildren }.all { node -> density.canMeasure(node = node) }` -> `density.density > 0f`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DesktopSsrScreenProblemTest -> exit 0
tests run: 2
## break unmeasurable: `return MeasurableCheck(density = density, isMeasurable = isMeasurable)` -> `return MeasurableCheck(density = density, isMeasurable = isMeasurable || density > 0f)`
command: ./gradlew :consumer:jvmTest --console=plain --tests *DesktopSsrScreenProblemTest -> exit 1
- FAILED given a box too tall for Compose at this density, when shown, then the answer is unreadable[jvm]: java.lang.IllegalArgumentException: Can't represent a width of 300 and height of 300000 in Constraints
tests run: 2
```
