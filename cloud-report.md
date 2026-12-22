# Run report: producer reading tests (#35)

## Result

All five cases of the brief now have tests. Only test files changed. The producer read every case correctly, so no case was left out.

Work branch: `test/35/read-screen`, from `32636dd5`. Last code commit: `8818624`.

## Commits

- `10b3d90` test(producer): check that the reader keeps the alignment of a text
- `26340a8` test(producer): check that the reader keeps the italic and weight of a text
- `9ef11ee` test(producer): check that the reader keeps the role of a box and of a text
- `5421ccf` test(producer): check that the reader keeps a description and a heading
- `8818624` test(producer): check that a session reads with the device's curve and direction

New files, all under `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/`: `reader/TextStyleReadingTest.kt`, `reader/SemanticsReadingTest.kt` and `session/ProducerSessionDeviceTest.kt`. `ScreenReaderTest.kt` and the scroll tests were not touched.

The last commit was amended once before the final runs, to replace a comment on a constant with a named constant of the same value. It was pushed with `--force-with-lease` to this run's own branch.

## Commands

All Gradle commands ran with `LANG=C.UTF-8 LC_ALL=C.UTF-8` and `--configuration-cache`.

| Command | Exit code |
|---|---|
| `./gradlew :producer:test` on `8818624` | 0 |
| `./gradlew :producer:check` on `8818624` | 0 |
| `./gradlew :producer:detekt :producer:test --tests '*ReadingTest'` on each of the five commits before the amend | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew :producer:test --tests '*<class>'` for each new class, final form | 0 |
| The same filtered command with each break below | 1 |

The test results held 601 tests in `test` and 1 each in `robotoFacesLoadedTest` and `skikoRegisteredTest`, with no failure and no skip.

The session test exists only in the last commit, so the per commit run did not include it. The full runs on `8818624` did.

## Red output

The behaviour already existed, so each test passed on its first run, except the font scale test (see below). The red output comes from breaking the main code once per reading. Every break was undone with the reverse replacement, and `git status` showed only test files afterwards. Messages are cut at 400 characters. The curve break ran before the amend.

### align

Break: `alignment = mark.style.textAlign.toAlign(direction = layoutInfo.layoutDirection),` -> `alignment = TextStyleSpec.Align.Start,` in TextReading.kt, exit 1

```
- given an end aligned text, when read, then it is sent end aligned(): org.opentest4j.AssertionFailedError: 
assertEquals(expected = TextStyleSpec.Align.End, actual = actual.style.align)
                                                          |      |     |
                                                          |      |     Start
                                                          |      TextStyleSpec(family=null, size=16.0, weight=400, italic=false, color
- given a centered text, when read, then it is sent centered(): org.opentest4j.AssertionFailedError: 
assertEquals(expected = TextStyleSpec.Align.Center, actual = actual.style.align)
                                                             |      |     |
                                                             |      |     Start
                                                             |      TextStyleSpec(family=null, size=16.0, weight=400, italic=
- given a left aligned text in a right to left layout, when read, then it is sent end aligned(): org.opentest4j.AssertionFailedError: 
assertEquals(expected = TextStyleSpec.Align.End, actual = actual.style.align)
                                                          |      |     |
                                                          |      |     Start
                                                          |      TextStyleSpec(family=null, size=16.0, weight=400, italic=false, color
```

### direction

Break: `toAlign(direction = layoutInfo.layoutDirection)` -> `toAlign(direction = androidx.compose.ui.unit.LayoutDirection.Ltr)` in TextReading.kt, exit 1

```
- given a left aligned text in a right to left layout, when read, then it is sent end aligned(): org.opentest4j.AssertionFailedError: 
assertEquals(expected = TextStyleSpec.Align.End, actual = actual.style.align)
                                                          |      |     |
                                                          |      |     Start
                                                          |      TextStyleSpec(family=null, size=16.0, weight=400, italic=false, color
```

### italic

Break: `italic = fontStyle == FontStyle.Italic,` -> `italic = false,` in TextReading.kt, exit 1

```
- given an italic text, when read, then it is sent italic(): org.opentest4j.AssertionFailedError: 
assertTrue(actual = actual.style.italic)
                    |      |     |
                    |      |     false
                    |      TextStyleSpec(family=null, size=16.0, weight=400, italic=false, color=DocumentColor(argb=4278190080), lineHeight=null, align=Start)
                    Text(id=12, x=0.0, y=0.0, width=26.5, height=19.0, text=text, style=
```

### weight

Break: `weight = (fontWeight ?: FontWeight.Normal).weight,` -> `weight = FontWeight.Normal.weight,` in TextReading.kt, exit 1

```
- given a bold text, when read, then it is sent in that weight(): org.opentest4j.AssertionFailedError: 
assertEquals(expected = FontWeight.Bold.weight, actual = actual.style.weight)
                                   |    |                |      |     |
                                   |    700              |      |     400
                                   |                     |      TextStyleSpec(family=null, size=16.0, weight=400, italic=false, color=Docu
```

### role

Break: `role = config.getOrNull(SemanticsProperties.Role)?.toNodeRole(),` -> `role = null,` in NodeSemanticsReading.kt, exit 1

```
- given a box with the switch role, when read, then it is sent as a switch(): java.util.NoSuchElementException: List is empty.
- given a text with the button role, when read, then it is sent as a button(): org.opentest4j.AssertionFailedError: 
assertEquals(expected = NodeSemantics(role = NodeRole.Button), actual = actual.semantics)
                        |                                               |      |
                        |                                               |      null
                        |                                               Text(id=6, x=0.0, y=0.0, width=26.5
```

### boxsem

Break: `sent.copy(decoration = decorated?.decoration, semantics = semantics)` -> `sent.copy(decoration = decorated?.decoration)` in ScreenReader.kt, exit 1

```
- given a box with the switch role, when read, then it is sent as a switch(): org.opentest4j.AssertionFailedError: 
assertEquals(
    expected = NodeSemantics(role = NodeRole.Switch),
               |
               NodeSemantics(description=null, heading=false, role=Switch)

    actual = assertIs<DocumentNode.Box>(value = actual).semantics,
             |                                  |       |
             |                                  |       null
             |
```

### textsem

Break: `semantics = semantics,` -> `semantics = null,` in TextReading.kt, exit 1

```
- given a text with the button role, when read, then it is sent as a button(): org.opentest4j.AssertionFailedError: 
assertEquals(expected = NodeSemantics(role = NodeRole.Button), actual = actual.semantics)
                        |                                               |      |
                        |                                               |      null
                        |                                               Text(id=6, x=0.0, y=0.0, width=26.5
```

### description

Break: `?.joinToString(separator = DESCRIPTION_SEPARATOR),` -> `?.let { null },` in NodeSemanticsReading.kt, exit 1

```
- given a text with a description, when read, then it is sent with the description(): org.opentest4j.AssertionFailedError: 
assertEquals(expected = NodeSemantics(description = DESCRIPTION), actual = actual.semantics)
                        |                           |                      |      |
                        |                           "description"          |      null
                        |                                                  Text(id=3, x=0.0, y=0.0
- given a box with a description, when read, then it is sent with the description(): java.util.NoSuchElementException: List is empty.
```

### heading

Break: `heading = SemanticsProperties.Heading in config,` -> `heading = false,` in NodeSemanticsReading.kt, exit 1

```
- given a text marked as a heading, when read, then it is sent as a heading(): org.opentest4j.AssertionFailedError: 
assertEquals(expected = NodeSemantics(heading = true), actual = actual.semantics)
                        |                                       |      |
                        |                                       |      null
                        |                                       Text(id=9, x=0.0, y=0.0, width=26.5, height=19.0, text=text, style=
```

### boxsem2

Break: `sent.copy(decoration = decorated?.decoration, semantics = semantics)` -> `sent.copy(decoration = decorated?.decoration)` in ScreenReader.kt, exit 1

```
- given a box with a description, when read, then it is sent with the description(): org.opentest4j.AssertionFailedError: 
assertEquals(
    expected = NodeSemantics(description = DESCRIPTION),
               |                           |
               |                           "description"
               NodeSemantics(description=description, heading=false, role=null)

    actual = assertIs<DocumentNode.Box>(value = actual).semantics,
             |                           
- given a box with the switch role, when read, then it is sent as a switch(): org.opentest4j.AssertionFailedError: 
assertEquals(
    expected = NodeSemantics(role = NodeRole.Switch),
               |
               NodeSemantics(description=null, heading=false, role=Switch)

    actual = assertIs<DocumentNode.Box>(value = actual).semantics,
             |                                  |       |
             |                                  |       null
             |
```

### textsem2

Break: `semantics = semantics,` -> `semantics = null,` in TextReading.kt, exit 1

```
- given a text with a description, when read, then it is sent with the description(): org.opentest4j.AssertionFailedError: 
assertEquals(expected = NodeSemantics(description = DESCRIPTION), actual = actual.semantics)
                        |                           |                      |      |
                        |                           "description"          |      null
                        |                                                  Text(id=3, x=0.0, y=0.0
- given a text marked as a heading, when read, then it is sent as a heading(): org.opentest4j.AssertionFailedError: 
assertEquals(expected = NodeSemantics(heading = true), actual = actual.semantics)
                        |                                       |      |
                        |                                       |      null
                        |                                       Text(id=9, x=0.0, y=0.0, width=26.5, height=19.0, text=text, style=
- given a text with the button role, when read, then it is sent as a button(): org.opentest4j.AssertionFailedError: 
assertEquals(expected = NodeSemantics(role = NodeRole.Button), actual = actual.semantics)
                        |                                               |      |
                        |                                               |      null
                        |                                               Text(id=15, x=0.0, y=0.0, width=26.
```

### curve

Break: `curve = device.fontScaleCurve,` -> `curve = dev.tonholo.ssrcompose.core.handshake.FontScaleCurve(points = dev.tonholo.ssrcompose.core.handshake.FontScaleCurve.SAMPLED_SIZES.map { dev.tonholo.ssrcompose.core.handshake.FontScalePoint(sp = it, dp = it * device.fontScale) }),` in ScreenOpening.kt, exit 1

```
- given a device at font scale 1_3, when opened, then a text is larger as its size curve says(): org.opentest4j.AssertionFailedError: 
assertEquals(
    expected = SCALED_LINE_HEIGHT_DP,
               |
               40.4

    actual = twoLines.height - oneLine.height,
             |        |      | |       |
             |        65.8   | |       24.2
             |               | Text(id=9, x=0.0, y=0.0, width=35.0, height=24.2, text=text, style=TextStyleSpec(family=null, size=16.0, weig
```

### rtl

Break: `layoutDirection = device.layoutDirection.toCompose(),` -> `layoutDirection = LayoutDirection.Ltr,` in SceneSetup.kt, exit 1

```
- given a right to left device, when a row is opened, then its first item is at the right(): org.opentest4j.AssertionFailedError: 
assertEquals(expected = firstX, actual = first.x, absoluteTolerance = TOLERANCE_DP)
                        |                |     |                      |
                        381.4            |     0.0                    0.01
                                         Box(id=4, x=0.0, y=0.0, width=30.0, height=10.0, decoration=Decoration(background=Document
```

## The font scale test

Two first forms of this test failed on unchanged main code. Both were wrong expectations of mine, not producer bugs.

- The height of one line of 16 sp with a line height of 24 sp: expected 26.4, actual 23.8. A single line is trimmed to the font's metrics.
- What a second line adds at a line height of 24 sp: expected 26.4 (`curve(24)`), actual 30.4. ADR 0023 says that above font scale 1.05 the line height follows the factor of the font size, as Android does. 24 / 16 x 20.2 is 30.3, which is 30.4 on whole pixels.

The final test uses a line height of 32 sp and expects each line to add 2 x 20.2 = 40.4 dp. It measures the larger text through the line advance, because the document keeps the font size in sp as the server wrote it.

## Skipped

- The full `./gradlew build` check, as the brief says it is not needed for a change in tests only.
- Anything that needs a device or emulator.

## Noticed and not changed

- Removing the role or the description from the reading also drops a box that has nothing else to send. The box tests then fail with `List is empty` instead of a value mismatch.

## Open questions

None.
