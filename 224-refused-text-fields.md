Crew role: worker · Dispatched by: engineering-manager · Item: #224 (refuse `fontFeatureSettings` and `localeList` in a server text)

# Goal and why

A server text can set `fontFeatureSettings` or `localeList`. The document cannot hold them, and the server drops them without a word, so the app draws the text without them and line breaks can move. FR-079 asks the server to refuse what it cannot send, with a clear reason. The owner approved refusing both.

# Size

Small: one function in the reader, its tests, two documents.

# Skills

`build-and-verify` before the first Gradle command.

# Base

`main`, newest commit. Name it in the report. Your branch: `feat/224/refuse-dropped-text-fields`. One commit: `feat(producer): refuse a text with font features or its own locale`.

# Facts

- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/TextReading.kt`: `hasUnsentDrawing()` and `hasUnsentParagraphStyle()` list the style fields that end in `NotSendableReason.UnsupportedTextStyle`. Neither looks at the two fields.
- `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/TextRefusalTest.kt` and `ParagraphStyleRefusalTest.kt` hold the tests of the other fields, with the cases of a value that means "nothing set".
- `NotSendableReason` can carry a `detail` since the newest commit of `main`. `UnavailableFontFace` uses it to name the font face.
- `BasicText` fills in the locale of its surroundings when a style has none. Find out if the style that the reader sees then holds a locale that the developer never set. A text with no locale of its own must not be refused.
- Texts of Material 3 are refused today for other reasons. This change must not hide those reasons.

# What to change

1. A text with `fontFeatureSettings` that is not null and not empty is refused. Null and an empty string mean "nothing set".
2. A text with a `localeList` that the developer set is refused. An empty list means "nothing set".
3. The refusal names the field, as `detail`, if this fits the way `UnavailableFontFace` does it. Do not add a detail to the other fields.

# Tests first

One test for each field that is refused, one for each "nothing set" value that passes, and one screen that goes through a session, where the event names the field. Breaks: take each condition away.

# What could go stale

`docs/limitations.md`, the sentence "The document still drops `localeList` and `fontFeatureSettings`". `specs/001-consumer-catalog-bridge/research.md`: "Text properties the reader does not refuse yet" and the row on `TextStyle.localeList`. Search both names in `specs/` and `docs/`.

# Commands

- `./gradlew :producer:test --tests '*RefusalTest' --tests '*ScreenReaderTest'`
- `./gradlew :producer:check :contract-tests:check`
- The full check of the common rules, once

# Out of scope

Sending either field, the other fields of #224, `core`, `consumer`.

# When stuck

If the reader cannot tell a locale that the developer set from one that Compose filled in, stop and report what it sees in both cases. Do not refuse by guessing.
