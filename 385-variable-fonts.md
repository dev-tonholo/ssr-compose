Crew role: worker · Dispatched by: engineering-manager · Item: #385 (T128, slice 3: refuse variable fonts)

# Goal and why

A variable font holds many weights in one file. A phone can draw it at the asked weight, while the server measures the file's default weight. Then the text has another width on the phone, and nothing reports it. The owner decided to refuse such files for now, in the app's build, where the developer can fix it, and again when the server starts.

# Size

Small to medium: one public function in `core`, two callers, about ten tests. Under 500 changed lines.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the module boundaries.

# Base

Branch `crew/385-fonts-base`, commit `47af3eb56f7dd163728aa3172bdc681a69dff976`. It is `main` plus the open pull request with slice 1. Your branch: `feat/385/refuse-variable-fonts`.

# Facts and decisions

- The design is `git show origin/crew/cloud-briefs:385/design.md`. Read "Slice 3: refuse variable fonts" and "Variable fonts are drawn differently from how they are measured". Check each path and name before you use it.
- The function goes into `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/font/FontBundleReader.kt`, which is an `object` with public functions such as `requireFontFileSize`:

```kotlin
/** @throws FontBundleException when [bytes] are a variable font, a font collection, or too short for a table list. */
public fun requireStaticFont(bytes: ByteArray)
```

- An OpenType file starts with a tag of 4 bytes, then the table count as an unsigned 16-bit number at byte 4, big endian. The table records start at byte 12 and take 16 bytes each, and each one starts with the table's tag of 4 bytes. A variable font has a table called `fvar`.
- Accept only the starts `00 01 00 00`, `OTTO` and `true`. A collection starts with `ttcf` and is refused with a message that says it is a font collection. Any other start is refused as not a font.
- The table count is at most 65,535 and comes from an untrusted file. Never read past the end of the bytes.
- The message says what is wrong in plain words and what to do: use one static file per weight. The caller adds the name of the file, so the message holds none.
- Callers: `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/font/FontBundleStep.kt` in `readDeclared`, where a `FontBundleException` already becomes a `StepException` that names the file, and `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/font/StartupFontBundles.kt` in `checkFont`, after the fingerprint check and before `isReadableFont`. In the producer the failure names the version, the family and the file, with the same action text as an unreadable font (`REPLACE_FONT_ACTION`).
- `core` runs on Android and the JVM. Use only common Kotlin. No `java.nio`.
- The file is public API of `core`. Run the API check of the repository if there is one and update its dump.
- Look for other places that take font files into a bundle: `git grep -n "requireFontFileSize"`. If one of them can write a bundle without going through `FontBundleStep`, add the check there too and say so in the report. If a place only copies a bundle that was checked before, leave it.
- Another run builds slice 2 (held fonts) at the same time on the same base and renames `StartupFontBundles.kt`. So keep your change in that file to the one call and its message.

# Files to change

The three files above and their tests: `core/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/font/FontBundleReaderTest.kt` or a new `StaticFontTest.kt` next to it, the test of `FontBundleStep` in `tooling/src/test`, and `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/font/StartupFontBundlesTest.kt`.

In `specs/001-consumer-catalog-bridge/contracts/font-bundle.md`, "Rules", add this bullet after the one that starts "A font file is untrusted input on the server":

> - A variable font, a file with an `fvar` table, is refused by `ssrFontBundle` and by the producer. The device can draw it at the asked weight, while the producer measures the file's default weight. A font collection is refused too, because one file must hold one face.

In `docs/limitations.md`, "Fonts and faces", add one sentence that says variable fonts and font collections cannot be bundled, with the workaround: one static file per weight.

# Proof

The five tests of the design's table for slice 3, each red first, and red again under its own break. Also:

| Test | Break |
|---|---|
| given bytes shorter than the table list they announce, when checked, then they are refused | Loop to the end of the bytes and accept |
| given no bytes, 4 bytes and 12 bytes with a count of 1, when checked, then each is refused | Read the count without looking at the size |
| given `fvar` as the last of 40 tables, when checked, then it is refused | Look only at the first tables |
| given a font whose table holds the letters `fvar` in its data and not as a tag, when checked, then it passes | Search the bytes for the letters |
| given a packaged variable font, when the server starts, then it fails naming version, family and file | Drop the producer's call |

The test fonts are small table lists that the test writes itself. The positive case also uses the real Roboto files that `StartupFontBundlesTest` takes from the test class path.

# Commands

- `./gradlew :core:jvmTest --tests '*Font*' :tooling:test --tests '*FontBundleStep*' :producer:test --tests '*StartupFontBundlesTest'`
- `./gradlew :core:check :tooling:check :producer:check`, on each code commit
- The full check of the common rules, once

# Out of scope

Holding fonts, sessions, `consumer`, `gradle-plugin` (its tasks call `FontBundleStep`), reading any other table, subsetting, naming the axes in the message.

# When stuck

If a font file that the repository already uses in a test or a sample is refused, stop and report which one.
