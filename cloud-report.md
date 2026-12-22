PASS

# Review of #224: refuse `fontFeatureSettings` and `localeList`

Head `613b36b2f3eef9fd8d9e72266993f65064f42699`, base `0f7722c84b52efcb3db8cfb0a0e788ea550db36f`. No critical, major or medium finding. One minor finding and two nits, none of which block.

## Findings

### Minor: a text out of bounds now reports the new reason

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/TextReading.kt:76`

`refuseDroppedFields()` runs before `DocumentNode.Text` is built, and that constructor is where a placement out of bounds is refused. A probe read a text with `Modifier.offset(x = 100_001.dp)`:

- with no locale: `OutOfBounds`
- with `localeList` and `fontFeatureSettings`: `UnsupportedTextStyle`, detail `fontFeatureSettings`

The text is still refused, and the developer sees `OutOfBounds` after removing the field. The older style refusals already run before the placement check in the same way, so this is a small case. The worker's report names style, face and overflow reasons, and those do win.

Suggested fix: keep the value of `documentValue { ... }`, call `mark.style.refuseDroppedFields()` after it, then return the value. I tried it: the probe gave `OutOfBounds`, and the brief's three test filters passed (exit 0). No test covers this order today.

### Nit: a blank `fontFeatureSettings` is refused

`TextReading.kt:151`. `" "` and `","` are refused with detail `fontFeatureSettings`. They name no feature, so I expect the device to draw them like no value, but I did not run that on a device. It matches the item brief ("not null and not empty"), and the reason names the field, so a developer can fix it at once. I would leave it.

### Nit: a locale equal to the device's language is refused

`LocaleList("en-US")`, `LocaleList.current`, `LocalLocaleList.current` and `LocaleList("")` (read as `und`) are all refused with detail `localeList`. I think this is right for a server developer. `LocaleList.current` on the server is the server machine's language (`en` here), not the device's, and the document cannot carry any of them. The text in `docs/limitations.md` ("not empty") already says it.

## Point 1: where a locale comes from

Temporary probes, not committed. "Style" is what the producer mark held. Material 3 was added to `producer` as a temporary test dependency (`org.jetbrains.compose.material3:material3:1.9.0`) and then removed.

| Case | Reader | Style locale |
|---|---|---|
| plain `ScaledBasicText` | sent | null |
| screen locale `ja-JP`, none on the style | sent | null |
| Material 3 `Text`, with no theme, a theme, a theme with a locale, or a style with a locale | `UnscaledText` | no mark |
| `LocalTextStyle.current` merged with a Roboto style, with or without `MaterialTheme` | `UnsupportedTextStyle`, no detail | null |
| theme with a locale, `ScaledBasicText(style = LocalTextStyle.current)` | `UnsupportedTextStyle`, no detail | `ja-JP` |
| theme with a locale, `ScaledBasicText` with its own style | sent | null |
| `typography.bodyLarge` merged with a Roboto style | `UnsupportedTextStyle`, no detail | null |
| `ProvideTextStyle` with a locale, style `LocalTextStyle.current` | `UnsupportedTextStyle`, no detail | `ja-JP` |
| `ProvideTextStyle` with a locale, no style passed | `NoFontFamily` | null |
| `LocalLocaleList.current` or `LocaleList.current` set on the style | `localeList` | `en` |
| `merge(null locale)` and `merge(ja-JP)` | `localeList` | `ja-JP` |
| `ja-JP` style merged with `LocaleList.Empty` | sent | empty |
| `tnum` style merged with `""` | sent | null |
| component slot, with a locale | `localeList` | `ja-JP` |
| component slot, without | sent | null |
| locale in an `AnnotatedString` span | `SeveralStyles` | null |

The claim holds: in no case did a text get a locale that was not written in a style the developer passed. The Material 3 reasons are not hidden. I did not override the locale list through a composition local: `LocalLocaleList` is typed as read-only.

## Point 2: values that mean nothing

Sent: null, `""`, `LocaleList.Empty`, `LocaleList(emptyList())`. Refused: the values in the two nits.

## Point 3: order of the checks

With both fields set, the older reason won for: `softWrap = false`, `Visible` and `StartEllipsis` overflow, letter spacing, text direction, size in em, line height in em, no family, unknown family, missing face, oversized font size, oversized line height, decoration on the node, scroll on the node, `onTextLayout` and `autoSize`. It did not win for a placement out of bounds (the minor finding). Between two texts, the first one in the tree is reported, as before.

## Point 5: documents

`docs/limitations.md:25` and `research.md` (lines 1842 and 2837) are correct. I found no other sentence in `docs/` or `specs/` that still says the two fields are dropped. The other mentions of #224 (ADR 0026, `research.md` lines 2514 and 2557) are about Material `Text` and are not made wrong. The same holds on the newest `main` (`8cc24ef`), and `git merge-tree` merges the head into it with no conflict (exit 0).

## The check list

1. Item brief: every line is done. The two commits instead of one are explained. Nothing outside the scope changed, apart from the wording in `NotSendableReason`, which the change needs.
2. Callers: `readText` has one caller, `readTextIn`. Cancel, threads and peers do not apply, since this is one synchronous check and no wire type changes.
3. Suspected faults were probed as above.
4. Each new test failed when its code was broken. Features condition off: the features test. Locale condition off: the locale test and the session test. `!= null` for features or locale: the matching "empty" test. `?.isEmpty() != true` and `!= ""`: the "null" tests and many others. Check moved first: the face test. No test pins a constant.
5. `6f2f1ce`: `./gradlew :producer:check --continue` exit 0, with tests and detekt. `613b36b`: covered by the checks below.
6. Rules: two one-line commit messages with no trailer. The added lines have no `!!`, `@Suppress`, `java.util.concurrent` or em dash.
7. Documents and KDoc are right. See point 5.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :producer:test --tests '*RefusalTest' --tests '*ScreenReaderTest' --tests '*ProducerSessionScreenTest'` | 0 |
| `./gradlew :producer:check :contract-tests:check --continue` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (the machine runs as root) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

Skipped: device and emulator checks, since the machine has none.

## Open questions

None.
