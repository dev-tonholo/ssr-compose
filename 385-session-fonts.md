Crew role: worker · Dispatched by: engineering-manager · Item: #385 (T128, slice 4: a session uses the fonts of its version)

# Goal and why

The producer holds the font bundles of the server since slice 2, and no session uses them. After this slice a session lays out, reads and names the fonts of the version its app introduced: `LocalConsumer.current.fonts.family("brand")` gives the family, a text in it is sent with the name `brand`, and each `Screen` names the font version it was laid out with. No app can reach it yet, because the admission still refuses every font version until slice 7. So it is tested with an injected `Registration` and injected `HeldFonts`.

# Size

Medium: about ten files of `producer` and their tests, at most 1,100 changed lines.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the module boundaries.

# Base

Branch `feat/385/held-fonts`, commit `f00e7a0d` (`git fetch origin feat/385/held-fonts`). Your branch: `feat/385/session-fonts`. Another run repairs small things in slice 2 at the same time: `LayoutlibTextEngine.kt`, the tests of the loader and the start, and `HeldFonts.versions`, which it removes. Do not touch those and do not use `HeldFonts.versions`.

# Facts and decisions

- The design is `git show origin/crew/cloud-briefs:385/design.md`. Read "1. Boundaries", "3. Data flow", "5. Invariants" and "Slice 4: session binding". Check each path and name before you use it. Where this brief and the design differ, this brief wins.
- `HeldFonts.familiesOf(version)` gives the families of a version by name, in the order of its `fonts.json`, or null. `ProducerEnvironment.heldFonts` already exists with an empty default.
- `Conversation` builds `Consumer` in its constructor from `setup.admitted.introduction`. `introduction.fontVersion` is null when the app declares no font. Then the session gets Roboto only and names no version.
- `ConsumerFonts` gets this shape. `family` fails with `IllegalStateException` that names the family, the version, and the names that version has, or says that the app declares no font when there is no version.

```kotlin
@Immutable
public class ConsumerFonts internal constructor(
    public val default: FontFamily = bundledRobotoFamily(),
    internal val version: FontBundleVersion? = null,
    private val families: Map<String, FontFamily> = emptyMap(),
) {
    public fun family(name: String): FontFamily

    internal fun nameOf(family: FontFamily): String?
}
```

- `Consumer.fonts` becomes state, like `Consumer.device`: `public var fonts: ConsumerFonts by mutableStateOf(...)` with `internal set`. Slice 5 writes it. In this slice nothing does.
- `ScreenFrame.Sent` gets `val fontVersion: FontBundleVersion?`, and `FrameNumbering.frameToSend(read, fontVersion)` compares it with the last frame: a new version is a new frame with a new revision, also when the document is equal. `FrameNumbering.deviceShowed` copies the last frame, so the version stays with it. `Conversation.sendScreen` copies the version from the frame, never from the session.
- `LiveScreen` takes `fonts: () -> ConsumerFonts` and reads it on the scene thread, right after the read of the same frame. The families the reader checks and the version of the frame must come from one and the same `ConsumerFonts` value.
- `readScreen` takes the `ConsumerFonts` in place of the global Roboto checks in `TextReading.kt`. The bundled Roboto is checked first and gives no name. Another family gives the name that `nameOf` finds. A family it does not find is `UnknownFontFamily`, as today. No family and `FontFamily.Default` stay `NoFontFamily`.
- Two names of one version can hold the same files. Their families are equal in Compose. The first name in the order of `fonts.json` is written.
- A document can hold thousands of texts and a version many families. Finding a name must not walk every family for every text.
- The face check looks for the exact weight and style in the text's own family: Roboto's four faces for Roboto, the files of the family for a bundle family. The detail names that family, as `brand, weight 500 italic`. Today it always says `Roboto`.
- Two texts of `NotSendableReason` name only Roboto. New texts:
  - `UnknownFontFamily`: `a text in a font family that is neither the bundled Roboto nor in the session's font bundle`
  - `UnavailableFontFace`: `a text in a weight or italic that its font family has no file for`
- Both texts are also in `specs/001-consumer-catalog-bridge/research.md` near lines 1672 and 1784, or are described there. Change them only where they quote the old text. The new home of long designs is `specs/001-consumer-catalog-bridge/design/`, which is on the current `main` and not on your base, so do not add new sections to `research.md`.
- The text is measured by Layoutlib through the fingerprint of its file, since slice 2 (`ServerTextLayout`, `EngineFonts`). You change nothing there.

# Files to change

In `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`: `ConsumerFonts.kt`, `Consumer.kt`, `internal/ScreenFrame.kt`, `internal/LiveScreen.kt`, `internal/measuring/FrameNumbering.kt`, `internal/reader/ScreenReader.kt`, `internal/reader/TextReading.kt`, `internal/reader/NotSendableReason.kt`, `internal/session/Conversation.kt`, `internal/session/ScreenOpening.kt`.

Tests that call what changes: `ConsumerFontsTest`, `LiveScreenTest`, `LiveScreenHoldTest`, `ScreenReaderHoleTest`, `ScreenReaderRefusalTest`, `ScreenReaderTest`, `TextFaceRefusalTest`, `TextLocaleAndFeatureRefusalTest`, `MeasurementsAcknowledgementTest`, `ProducerSessionScreenTest` (line 249 quotes a reason), `memory/MemorySessions.kt`, `testing/ReadScene.kt`, `testing/ShownTextTest.kt`. Give new parameters no default in production code when a caller could forget them. Test helpers may have one.

New tests: a session test next to `ProducerSessionScreenTest` for the table below.

# Documents

- The KDoc of `ConsumerFonts`, `Consumer.fonts` and `readText`. Say what is true after this slice. An app that names a font version is still refused.
- `specs/001-consumer-catalog-bridge/contracts/font-bundle.md` and `docs/limitations.md` say what a user of the library can do, and that does not change here. Change a sentence there only if your change makes it false, and name it in the report.

# Proof

The six tests of the design's table for slice 4, each red first, and red again under its own break. Also:

| Test | Break |
|---|---|
| given a screen whose document does not change, when the fonts of the consumer change to another version, then a new revision names it | Compare documents only in `FrameNumbering` |
| given a pending frame of version 1 that the device showed, when the same document is read again, then no frame is sent | Drop the version in `deviceShowed` |
| given two names with the same files, when a text uses the second, then the first name is written | Keep the last name |
| given a text in the bundled Roboto and a session with a bundle, when read, then it names no family | Look Roboto up in the bundle |
| given a family of version 1 kept by a screen, when the fonts of the consumer have no such family any more, then the text is refused as an unknown family | Return the default family |

The first and the last set `consumer.fonts` directly in the test, on the scene's own thread or before the next frame. The session tests use real font files from the test class path, as `HeldFontsLoaderTest` does (Roboto and Open Sans), so that a test can compare a width of one family with the other. If the real text engine cannot run on your machine, use the fake that `HeldFontsLoaderTest` uses and name what stays unproven.

# Commands

- `./gradlew :producer:test --tests '*ConsumerFontsTest' --tests '*FrameNumbering*' --tests '*LiveScreen*' --tests '*ScreenReader*' --tests '*TextFaceRefusalTest' --tests '*ProducerSession*'`
- `./gradlew :producer:check :contract-tests:check`, on each code commit
- `./gradlew :producer:compileTestKotlin`, after each change of a signature
- The full check of the common rules, once

# What could go stale

`git grep -n "not the bundled Roboto"` and `git grep -n "that the bundled Roboto has no file for"` must give no old sentence. `git grep -n "bundledRobotoFamily"` must give only `ConsumerFonts`, the font package and tests.

# Out of scope

`FontVersionChanged` (slice 5), the font resolver (slice 6), admitting a version (slice 7), `consumer`, `core`, `TextMeasurer`, the files that the repair of slice 2 changes.

# When stuck

If the version and the families of one frame cannot come from one value without a larger change of `LiveScreen`, stop there, describe the two ways you see and report.
