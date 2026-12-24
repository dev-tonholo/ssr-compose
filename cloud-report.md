DONE

Repair of #382 slice 5. Base `b0863dae053fc61bd99f3ce1f821acd3fb689660`, branch `fix/382/held-document`, last code commit `22113f7`.

## Commits

- `ea4535e refactor(producer): drop the sent frame while the device answers` (point 1). `latest` now holds the screen, `pending` and the patch mark.
- `9c3656f fix(producer): hold one document after a patch is shown` (point 2 and its test). `checked` became `rebuilds`, which returns a Boolean, so the patched copy is let go. The new document is indexed only after `mayCarry` accepts the patch.
- `22113f7 test(producer): cover the pending flag and the limit of a patch` (points 3 and 4).

Point 1 changes structure only. No new test was written for it and the existing tests stay green. No memory was measured in this run.

The KDoc of `HeldDocument` and `HeldScreen` was read and is still right.

## Commands

Gradle ran with `-I <init script outside the repository>` to use the Google mirror of Maven Central.

| Command | Commit or state | Exit |
|---|---|---|
| `./gradlew :producer:test :producer:detekt --configuration-cache`, without the init script | point 1 | 1, dependencies did not resolve |
| `./gradlew :producer:test :producer:detekt --configuration-cache` | `ea4535e` | 0 |
| `./gradlew :producer:test --tests '*HeldDocumentTest' --tests '*ScreenEncodingTest' --configuration-cache` | new test of point 2, old code | 1 |
| `./gradlew :producer:test :producer:detekt --configuration-cache` | `9c3656f` | 0 |
| the `--tests` command above | tests of points 3 and 4 | 0 |
| the `--tests` command above | break for point 3 | 1 |
| the `--tests` command above | break for point 4 | 1 |
| `./gradlew :producer:test :producer:detekt --configuration-cache` | `22113f7` | 0 |
| `python3 .ai/scripts/check-links.py` | `22113f7` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | `22113f7` | 0 |

Each commit was built and tested with the same tree it holds.

## Red output

- `given a patch that was sent, when it is shown, then the base holds the new document itself`, with the patched copy kept (the old code): 18 tests, 1 failed. `assertSame` at `HeldDocumentTest.kt:58`, `AssertionFailedError: expected: ScreenDocument@33db72bd<ScreenDocument(root=Box(id=1, ...` (an equal document that is another object).
- `given a base, when one text changes, then a patch from it is encoded`, with `pending = false` in `ProducerMessage.ScreenPatch`: `assertTrue(actual = message.pending)` was `false`, `ScreenEncodingTest.kt:59`.
- `given a patch that fills the document limit exactly, when sent, then it stays a patch`, with `<` in place of `<=`: `ScreenEncodingTest.kt:202`, expected a value of type `EncodedScreen$Patch`.

Both breaks were undone with the reverse edit.

## Skipped

- The full check, as the brief says.
- Everything that needs a device.

## Noticed and not changed

- After a pending screen is shown, `HeldDocument` builds its own confirmed form, and `FrameNumbering.deviceShowed` keeps its `confirmedDocument`. If those are separate objects for the changed nodes, the session still holds some nodes twice in that case. This was read, not measured.

## Open questions

None.
