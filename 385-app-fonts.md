Crew role: worker · Dispatched by: engineering-manager · Item: #385 (T128, slice 9: the app's font type)

# Goal and why

An app cannot give its own fonts to `SsrScreen` today, and a server text in a family the app does not know is drawn as nothing, with no word about it. After this slice an app can hand over its families, a text that names one is drawn with it, and a family the app lacks shows the problem screen with a clear reason. The app does not send its font version to the server yet. That is slice 10.

# Size

Medium: one public type, one parameter, one check on each document. About 600 changed lines, never more than 1,200.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the module boundaries. For the Compose part follow the coroutine and Compose rules in `common.md`.

# Base

Branch `crew/346-stack-review`, commit `0cd96999`. It holds open pull requests that change the same session code, so build on it and not on `main`. Your branch: `feat/385/app-fonts`.

# Facts and decisions

- The design is `git show origin/crew/cloud-briefs:385/design.md`. Read "The app's font type", "Who sees what", "The app" (steps 1 to 5), "Slice 9: the app's font type" and "Slice 10" (to know what is not yours). It was written at an older commit. Check each path and name before you use it.
- The owner decided the name `AppFonts` (not `ConsumerFonts`, which the server already uses), and that the fonts are optional in `SsrScreen`: null means the app declares no font.
- `SsrScreen` in `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreen.kt` takes `fonts: AppFonts? = null` after `modifier` and before `unavailable`. It is not a key of the `remember` that creates `ConsumerSession`, so a change of fonts never restarts the session.
- `AppFonts` has `version: FontBundleVersion` and `families: ImmutableMap<String, FontFamily>`, is `@Immutable`, and compares by value, because apps build it inside a composable. Its constructor refuses the family name `default`, which `font-bundle.md` reserves. `consumer` does not have the immutable collections library yet: add `api(libs.kotlinx.collections.immutable)` where the module declares its common dependencies. The version catalog already has it. Read `.ai/skills/add-dependency/SKILL.md` first.
- `DocumentFonts` (`internal/document/DocumentFonts.kt`) answers a family by name. A null name is the bundled Roboto. `rememberBundledFonts()` gives that one today. `appFonts(bundled, families)` answers null with the bundled one and a name with the app's family.
- The check runs in `ConsumerSession`, in the decoding context, off the main thread, before or right after `DocumentReconciler.reconcile`. The session reads the families on the main thread first. A document can hold 8 MiB, so the walk is one pass over it and stops at the first missing family. A frame nests at most 128 levels (`MAX_NESTING_DEPTH` in `core`), so recursion per level is safe.
- The walk covers boxes, scrolls, the slots of components and every variant of a switcher, also the ones not selected. It returns the first missing family in draw order.
- When a family is missing, the session holds the document the way it holds any other, then at once calls `reportMismatch(revision, family)`. So the existing path shows `ScreenProblem.Mismatch(component = <family>)` and sends `ScreenApplied(shown = false)` exactly once. Do not add a second path.
- The document must not be drawn or measured before the problem replaces it, not even for one frame. Holding and reporting happen in the same step on the main thread.
- When `fonts` changes while a document is shown, the document is drawn with the new families. If the new ones lack a family that the shown document names, the shown text is not drawn, as today. Write that down in the report as a gap for slice 10, which keeps the fonts of each version.
- Fonts are compared by value, so passing equal fonts again recomposes no text.
- `Introduce.fontVersion` stays absent. An app that passes fonts sends the same bytes as before.

# Files to change

- `consumer/build.gradle.kts`
- In `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/`: new `AppFonts.kt`, `SsrScreen.kt`, `internal/document/DocumentFonts.kt`, new `internal/document/MissingFamily.kt`, `internal/session/ConsumerSession.kt`
- Tests: `Harness.kt` in `internal/session` gets the new parameter with a default, and new tests next to what they test
- The API dump of `consumer`, if the repository has one, and the license or dependency list, if the build asks for it
- `docs/limitations.md`: the sentence "A text with an unknown font family is not drawn; the mismatch for it is not built yet" is no longer true. Say what is true now.
- `specs/001-consumer-catalog-bridge/contracts/consumer-api.md`: the bullet "Text with no family is drawn with the library's own Roboto. Not built yet (T128)", the bullet about `Mismatch` ("the font case is not built yet, T128") and the list under "What is public". Keep "not built yet" for sending the version, `FontVersionChanged` and drawing by version.
- `specs/001-consumer-catalog-bridge/contracts/font-bundle.md`, "How the two sides agree at run time": `ConsumerFonts` becomes `AppFonts` in the bullets about the app, and stays in the one about the producer.

# Proof

The five tests of the design's table for slice 9, each red first, and red again under its own break. Also:

| Test | Break |
|---|---|
| given an unknown family, when a pending screen arrives, then the problem is `Mismatch` and nothing is measured | Check only documents that are not pending |
| given a mismatch for a family, when the next screen names known families, then it is shown | Keep the problem |
| given two unknown families, one in a slot before the other, when checked, then the first in draw order is named | Walk the slots after the children that follow |
| given app fonts with a family called `default`, when created, then it is refused | Accept every name |
| given fonts passed to `SsrScreen`, when the app is introduced, then the introduction has no font version | Send the version |
| given new fonts, when the caller recomposes, then the session does not restart | Key the session on `fonts` |

# Commands

- `./gradlew :consumer:jvmTest --tests '*AppFonts*' --tests '*MissingFamily*' --tests '*ConsumerSession*'`
- `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest`, on each code commit
- `./gradlew :consumer:compileAndroidDeviceTest`, once
- The full check of the common rules, once

# Out of scope

Sending the font version, `FontVersionChanged`, `Screen.fontVersion`, fonts per version, the producer, the build that would create `AppFonts` (T055), samples.

# When stuck

If the check cannot run in the decoding context without reading Compose state there, take the choice that keeps the read on the main thread and say so. If `reportMismatch` right after holding a document sends two acknowledgements or none, stop and report it with a failing test.
