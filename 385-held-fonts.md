Crew role: worker · Dispatched by: engineering-manager · Item: #385 (T128, slice 2: held fonts)

# Goal and why

The producer checks the packaged font bundles when it starts, and then throws them away. A server text in the app's own font needs them later. This slice reads each file once, checks it, loads it into the text engine and keeps what a session will need. No app with a font version is accepted yet, so nothing changes for an app.

# Size

Medium to large: one class grows into a loader, one new holder, two small functions, one seam. About 700 changed lines, never more than 1,200.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the module boundaries.

# Base

Branch `crew/385-fonts-base`, commit `47af3eb56f7dd163728aa3172bdc681a69dff976`. It is `main` plus the open pull request with slice 1. Your branch: `feat/385/held-fonts`.

# Facts and decisions

- The design is `git show origin/crew/cloud-briefs:385/design.md`. Read "Summary", "1. Boundaries", "3. Data flow" up to "A session", "4. Constraints and numbers", "5. Invariants", "7. Rejected alternatives" and all of "Slice 2: held fonts". It was written at an older commit. Check each path and name before you use it.
- The owner approved it with these points: Skia checks each file and Layoutlib loads it, and if one of the two refuses a file the server does not start. The question of who shares a Compose font resolver is still open, so build nothing that depends on it.
- `StartupFontBundles` (`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/font/StartupFontBundles.kt`) is what grows into `HeldFontsLoader`. Rename the file and its test with `git mv`, in a commit of its own that changes no behaviour, so that the history stays readable.
- `TextEngineRuntime.engine()` exists and returns the started engine. `TextEngine.loadFont` throws `IllegalArgumentException` for bytes it cannot read. `EngineFonts` keys its fonts by `sha256:<fingerprint>`, and `fingerprintedFont` in `internal/font/FingerprintedFont.kt` makes a Compose font with the same identity.
- Two callers use the seam today: `Producer.kt` and `ProducerStartupTest.kt` (`checkFontBundles = bundles::check`).
- The design's test 5 says that the packaged bytes are not kept: a Compose font of a held family reads its file again on demand, through the new overload of `fingerprintedFont` that takes `getData: () -> ByteArray`. That read has the same size cap as the first one.
- A producer that fails to start must not spoil the next one: the result is not kept in `TextEngineRuntime`.
- Another run builds slice 3 (refuse variable fonts) at the same time on the same base. It adds one call to `checkFont` in `StartupFontBundles.kt`, before the Skia check. Do not add it here.

# Files to change

In `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`: `internal/font/StartupFontBundles.kt` (becomes `HeldFontsLoader.kt`), new `internal/font/HeldFonts.kt`, `internal/font/FingerprintedFont.kt`, `internal/text/EngineFonts.kt`, `internal/text/ServerTextLayout.kt`, `Producer.kt`. In `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/`: `internal/font/StartupFontBundlesTest.kt` (becomes `HeldFontsLoaderTest.kt`), `ProducerStartupTest.kt`, and new tests next to what they test.

In `specs/001-consumer-catalog-bridge/contracts/font-bundle.md`, "Rules", replace the bullet that starts "A font file is untrusted input on the server" with exactly this text:

> - A font file is untrusted input on the server. It is pinned by its fingerprint and by the lock file, and reviewed when it is first saved, like a catalog. When the producer starts, it checks each file's size and fingerprint, checks that Skia reads it as a font, and loads it into Layoutlib, which measures server text with it. A file that fails any of these stops `Producer { }` and names the version, the family and the file. After the start, Skia reads a file again only when server code measures with `TextMeasurer`. The producer does not use a loaded bundle for a session yet (T128).

Update the KDoc of `Producer { }` only if its list of failures is no longer right.

# Proof

The five tests of the design's table for slice 2, each red first, and red again under its own break. Also:

| Test | Break |
|---|---|
| given a held family, when a face is read later, then it gives the bytes of its own file | Read the first file of the family |
| given a bundle whose files are loaded, when a producer is created, then an app that names that version is still refused | Admit the held versions |
| given two entries of one family, when loaded, then the family keeps the order of `fonts.json` | Sort or reverse the faces |

Test 1 of the design ("each face measures with its own file") uses the real engine and the font files that `StartupFontBundlesTest` already takes from the test class path (Roboto and Open Sans). If the real engine cannot run on your machine, say so, use a fake engine that returns another `TextFont` for each file, and name what stays unproven.

All existing tests of slice 1 must stay, moved from `check()` to `load()`, with the same assertions.

# Commands

- `./gradlew :producer:test --tests '*HeldFontsLoaderTest' --tests '*ProducerStartupTest' --tests '*EngineFontsTest' --tests '*ServerTextLayoutTest'`
- `./gradlew :producer:check :contract-tests:check`, on each code commit
- The full check of the common rules, once

# Out of scope

Admitting a font version, `ConsumerFonts`, sessions, `FontVersionChanged`, a font resolver, variable fonts, the public `fonts(version) { }` builder, `core`, `tooling`, `gradle-plugin`, `consumer`.

# When stuck

If the split between `HeldFonts` and `HeldFontsLoader` in the design does not fit the code, take the choice that changes less and say so. If a file cannot be loaded without keeping its bytes in the heap, stop and report it: that is a memory decision.
