# Cloud run report: #224, refuse `fontFeatureSettings` and `localeList`

## Result

Done. Base: `main` at `0f7722c84b52efcb3db8cfb0a0e788ea550db36f`. Branch: `feat/224/refuse-dropped-text-fields`.

Commits, in order:

1. `6f2f1ce` test(producer): remove the second declaration of the home screen name
2. `613b36b` feat(producer): refuse a text with font features or its own locale (last code commit)

## The extra commit

The brief asked for one commit, but the producer tests of `main` did not compile. `HOME` was declared in `ProducerSessionDeviceTest.kt` (private) and in `SessionScreenFixtures.kt` (internal). `compileTestKotlin` failed with "Conflicting declarations: val HOME". No producer test could run. I removed the private one, in its own commit, so it can be kept or dropped apart from the feature.

## What changed

- `TextReading.kt`: a `fontFeatureSettings` or `localeList` that is not null and not empty is refused as `UnsupportedTextStyle`, with the field name as `detail`. The check runs after the other style, face and overflow checks, so their reasons still win.
- `NotSendableReason.kt`: the `UnsupportedTextStyle` description now also names font features and an own locale. Without this, the message listed other causes and then ": localeList".
- Tests: new `TextLocaleAndFeatureRefusalTest.kt` and one session test in `ProducerSessionScreenTest.kt`.
- `docs/limitations.md` and `specs/001-consumer-catalog-bridge/research.md` (the risk bullet and the `TextStyle.localeList` row).

## Locale that Compose fills in

A temporary probe test (not committed) printed `localeList=null` for the style in the producer mark, on the `ScaledBasicText` path, when the developer set none. The mark keeps the style as the developer passed it, before `BasicText` resolves it. A plain `BasicText` layout result in the same scene also printed `null`. So a text with no locale of its own is not refused.

## Commands

All Gradle commands ran with `--configuration-cache` and `LANG=C.UTF-8 LC_ALL=C.UTF-8`.

| Command | Exit |
|---|---|
| `./gradlew :producer:test --tests '*LocaleProbeTest'` on the untouched tests of main | 1, compile errors on `HOME` |
| the same after the `HOME` fix | 0 |
| `./gradlew :producer:check --continue` on commit 1 (617 tests) | 0 |
| `./gradlew :producer:test --tests '*RefusalTest' --tests '*ScreenReaderTest' --tests '*ProducerSessionScreenTest'`, red | 1 |
| the same, green | 0 |
| `./gradlew :producer:test --tests '*RefusalTest' --tests '*ScreenReaderTest'` | 0 |
| `./gradlew :producer:check :contract-tests:check --continue` | 0 |
| `./gradlew build -x functionalTest --continue` on the last code commit | 1, only the known root failure |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The only failure of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which fails because the machine runs as root.

## Red output

Before the code, 126 tests ran and 3 failed:

- `given a text with font features ... names that field`: AssertionFailedError at TextLocaleAndFeatureRefusalTest.kt:28
- `given a text with its own locale ... names that field`: AssertionFailedError at TextLocaleAndFeatureRefusalTest.kt:40
- `given a text with its own locale, when opened ...`: TurbineAssertionError (timeout, no event) at ProducerSessionScreenTest.kt:260

The four "nothing set" tests and the ordering test passed before the code, as expected. Their breaks are below.

## Breaks

Each was undone, and `cmp` showed the file equal to the correct one.

| Break | Failed |
|---|---|
| font features condition is `false` | the font features test |
| locale condition is `false` | the locale test and the session test |
| features: `!= ""` only (null is refused) | "null font feature settings", and 19 others |
| features: `!= null` only (empty is refused) | "empty font feature settings" |
| locale: `?.isEmpty() != true` (null is refused) | "no locale list", and 17 others |
| locale: `!= null` only (empty is refused) | "empty locale list" |
| check moved before the other checks | "a face with no file and its own locale" (TextLocaleAndFeatureRefusalTest.kt:105) |

One extra break removed the call altogether and failed the two field tests and the session test. My scripted undo of it put the line at the top of the file. I moved it back and `cmp` confirmed the file.

## Skipped

Device and emulator checks: the machine has none. This change only adds a refusal and does not change rendering.

## Noticed, not changed

- FR-079 in `spec.md` lists examples of what cannot be sent and does not name these two fields. I left it.

## Open questions

- `main` did not compile its producer tests at `0f7722c`. Choice: fixed it in commit 1. If `main` gets its own fix first, drop that commit on rebase.

## `main` moved during the run

At the end of the run `main` was at `91146ab`, six documentation commits ahead of the base. It still declares `HOME` twice. `git merge-tree` shows the branch merges without conflicts. I did not rebase, and I ran nothing on the newer commits.
