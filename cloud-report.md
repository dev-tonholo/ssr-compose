# Run report: us1-scroll-offset (#35)

## Result

Done. The children of a scroll are now placed from the start of its content. Branch `fix/35/scroll-offset`, base `32636dd5`, last code commit `437eff0` (`fix(producer): place scrolled content from its start`).

## What changed

- `ScreenReader.readScrollIn` places the children in the box of the scroll's content, not in the box of the viewport. That box is the coordinator just inside the scroll modifier (`contentBox` in `ScrollReading.kt`).
- This reads where Compose really put the content. So it needs no formula from `value`, `maxValue`, `reverseScrolling` or the layout direction.
- Nine reader tests of scrolled or right to left content, one test of padding after the scroll modifier, one of a text in a box, and one live screen test. That is 11 new tests.
- Two sentences in `docs/limitations.md`.

## Compose source

`commonMain/androidx/compose/foundation/Scroll.kt` in the sources jar of `org.jetbrains.compose.foundation:foundation-desktop:1.13.0`, `ScrollNode.measure`: the offset is `if (reverseScrolling) scroll - side else -scroll`, with `scroll = value.coerceIn(0, side)`, and the content is placed with `placeRelativeWithLayer`. The relative placement mirrors x in a right to left layout. `ScrollingLayoutElement.inspectableProperties` also holds `reverseScrolling`.

## Right to left

On the base, the reader placed a right to left horizontal scroll wrong even for the position it started at: the content is mirrored, so it sits at `-side + value` from the viewport's left edge. With 200 dp of columns in 50 dp and a position of 50 dp, the first column was at x 80 and belongs at x 180. The fix covers it.

## Commands and exit codes

| Command | Exit | Note |
|---|---|---|
| `./gradlew :producer:test --tests '*ScreenReaderTest' --tests '*LiveScreenTest'` on the untouched base | 0 | |
| the same, with the new tests and no fix | 1 | 39 tests, 11 failed |
| the same with `:producer:detekt`, with the fix | 0 | run again after the import order change |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `437eff0` | 1 | only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (61 tests in that module, 1 failed), the known root user failure |
| `python3 .ai/scripts/check-links.py` | 0 | 284 links, 0 broken |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | |

## Red output of the new tests

All 11 new tests failed on the base. None passed already. First lines of each failure:

```
- given a moved reversed horizontal scroll, when read, then columns are placed from the content left() :: org.opentest4j.AssertionFailedError:  | assertEquals(expected = expected, actual = actual)
- given a right to left horizontal scroll, when read, then its first column is at the content right() :: org.opentest4j.AssertionFailedError:  | assertEquals(expected = expected, actual = actual)
- given an app component in a moved scroll, when read, then it is placed from the content top() :: org.opentest4j.AssertionFailedError:  | assertEquals(expected = 0f to TAIL_DP.toFloat(), actual = component.x to component.y)
- given a vertical scroll away from its start, when read, then its rows are placed from the content top() :: org.opentest4j.AssertionFailedError:  | assertEquals(expected = expected, actual = actual)
- given a moved scroll padded after its modifier, when read, then the padding stays in its content() :: org.opentest4j.AssertionFailedError:  | assertEquals(expected = expected, actual = actual)
- given a moved scroll inside a moved scroll, when read, then each places children from its content start() :: org.opentest4j.AssertionFailedError:  | assertEquals(expected = expected, actual = actual)
- given a horizontal scroll away from its start, when read, then columns are placed from the content left() :: org.opentest4j.AssertionFailedError:  | assertEquals(expected = expected, actual = actual)
- given a moved reversed vertical scroll, when read, then its rows are placed from the content top() :: org.opentest4j.AssertionFailedError:  | assertEquals(expected = expected, actual = actual)
- given a reversed vertical scroll at its start, when read, then its rows are placed from the content top() :: org.opentest4j.AssertionFailedError:  | assertEquals(expected = expected, actual = actual)
- given a box with a text in a moved scroll, when read, then the text keeps its place in the box() :: org.opentest4j.AssertionFailedError:  | assertEquals(expected = 0f to TAIL_DP.toFloat(), actual = card.x to card.y)
- given a sent scroll, when the server moves it and changes nothing else, then no new screen is sent() :: app.cash.turbine.TurbineAssertionError: Expected no events but found Item(Sent(revision=2, document=ScreenDocument(root=Box(id=39, x=0.0, y=0.0, width=400.0, height=800.0, decoration=null, click=null, semantics=null, chi
```

Values seen on the base (dp): vertical at 50 dp had its first row at y -50; reversed vertical at its start at y -150, and at 50 dp at y -100; horizontal and reversed horizontal had their first column at x -50 and -100; the app component and the card were at y 50 and not 100; the padded content was at y -14 and not 6; the live screen sent revision 2 after `scrollTo`.

## Breaks

Each was undone with the reverse edit.

Break A, the call passes `parent = box` again: all 11 new tests failed, with the lines above.

Break B, `contentBox` takes the innermost coordinator (`.first()`) in place of the content's: 1 failure.

```
- given a moved scroll padded after its modifier, when read, then the padding stays in its content() :: org.opentest4j.AssertionFailedError:  | assertEquals(expected = expected, actual = actual)
```

Break C, `readBoxIn` places a box's children in the box's parent: 1 failure.

```
- given a box with a text in a moved scroll, when read, then the text keeps its place in the box() :: org.opentest4j.AssertionFailedError:  | assertEquals(expected = INNER_PADDING_DP.toFloat() to INNER_PADDING_DP.toFloat(), actual = text.x to text.y)
```

Break C protects the text's place inside the box. The other half of that test, the card's place, is covered by break A.

## Skipped

- No device or emulator, so nothing was looked at on a running app.
- `functionalTest`, as the common rules say.

## Noticed and not changed

- `contentWidth` and `contentHeight` still come from `ScrollState.maxValue`. If two containers share one `ScrollState`, the last one measured sets `maxValue`, so one of them would report the wrong content size. Not run.
- A search for `ScrollState`, `scroll` and `reverseScrolling` in `specs/`, `docs/` and `samples/` found no sentence that this change makes wrong. `research.md` was not edited.

## Open questions

- The brief says that with `reverseScrolling` the device starts at the top or left edge. In a right to left layout the device's horizontal scroll starts at the right. Choice taken: the docs say "the top or the start side (the left, or the right in a right to left layout)".
- The brief suggests the position and the reversed flag from the inspector values. Choice taken: read the placed content box, which changes less and follows the layout direction by itself.
