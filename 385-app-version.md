Crew role: worker · Dispatched by: engineering-manager · Item: #385 (T128, slice 10: the app's font version follows the session)

# Goal and why

An app can already give its own font families to `SsrScreen`, and the producer can already lay a session out in the fonts of a version and follow a change. But the app never says which version it has. After this slice it sends the version in its introduction, sends each change, and draws each document with the fonts of the version that the document names. So a text is never drawn with fonts the producer did not measure.

# Size

Medium: about seven production files of `consumer` and their tests, at most 900 changed lines. If you go past that, stop at a commit that builds alone and report what is left.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for what the session owns and which thread it lives on.

# Base and branch

Your branch is `crew/385-app-version`, made from `e966efef` on branch `crew/385-fonts-stack`. That base is `main`, then the open pull request about the size of an open screen, then slices 4, 9 and 5 of the fonts.

# Read first

`git show origin/crew/cloud-briefs:385/design.md`: "The app", invariant 8, "Slice 10: the app's version follows the session" and "Text to land". Then rules 3c, 3d and 3e of `specs/001-consumer-catalog-bridge/contracts/messages.md`. The design is older than your base. Where this brief and the design differ, this brief wins.

# Facts and decisions

- `Introduction.fontVersion` and `ConsumerMessage.FontVersionChanged` exist. `ConsumerSession` leaves the first out and never sends the second.
- There is one owner, not two. The design has a holder in composition and a set in the session. Build only one, in the conversation, on the main thread: the `AppFonts` that this conversation announced, by version. A new conversation after a retry starts with a new one.
- `SessionState.Showing` and `PendingDocument` carry the `AppFonts?` their document is drawn with, in place of a version label. The session looks it up when the `Screen` arrives. `SessionDocuments.confirm` copies it. So the composition needs no lookup and cannot pick another version.
- A version is recorded before it is sent, so the producer can never name a version the session does not know yet.
- A `Screen` that names no version is always drawable. It has the bundled Roboto and no families, also when the app has fonts. A family in it is a mismatch, as today.
- A `Screen` that names a version this conversation never announced ends the conversation with `AnswerUnreadable`. It does not fall back to Roboto.
- The check for a missing family uses the families of the version the document names, not the latest ones.
- A change is sent the way `followDevice` sends one: through `launchSending`, only when the version differs from the last one sent, starting from the version of the introduction. So a change between the introduction and the acceptance is sent right after it, and a change to no fonts sends the message with no version.
- Equal `AppFonts` built again change nothing. The same version with other families is a mistake in the app: nothing is sent, the new families replace the old ones for the next documents, and the shown document stays as it is.
- `fonts` never becomes a key of the `remember` that makes the session.
- The shown and the pending document may name different versions, so each tree gets its own `AppComponents`. Today both share the one in `ScreenRendering`. The same `AppFonts` must give the same `AppComponents` instance across revisions, or every text recomposes for each new document.
- The state of the app's own composables is kept when the version changes.
- `stateLed.fontsChanged(next = message.fontVersion)` is already called for each screen. Keep it.

# Files to change

In `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/`: `SsrScreen.kt`, `AppFonts.kt` (KDoc), `internal/session/ConsumerSession.kt`, `internal/session/SessionState.kt`, `internal/session/PendingDocument.kt`, `internal/session/SessionDocuments.kt`, `internal/screen/PendingScreen.kt` and what hosts it, and one new small file for the announced versions if it does not fit in the session. Their tests in `commonTest`, `jvmTest` and `androidDeviceTest`.

# Proof

Each test is red first, and red again under its own break.

| # | Test | Break |
|---|---|---|
| 1 | given app fonts, when the session starts, then the introduction names their version | Leave it out |
| 2 | given a session, when the version changes, then `FontVersionChanged` is sent once and the session does not restart | Key the session on `fonts` |
| 3 | given a shown document of version 1, when the app switches to 2, then it is drawn with version 1 until a screen names 2 | Draw with the latest fonts |
| 4 | given versions 1, 2 and 3 announced in a row, when a screen naming 2 arrives, then it is drawn with 2 | Keep only the shown and the latest |
| 5 | given a change between the introduction and the acceptance, when accepted, then it is sent | Start from the current version |
| 6 | given a screen naming a version never announced, when it arrives, then the problem is `AnswerUnreadable` | Fall back to Roboto |
| 7 | given an app component with remembered state, when the shown version changes, then the state is kept | Wrap the document in `key(version)` |
| 8 | given a new revision with the same version, when shown, then unchanged texts do not recompose | Build the fonts for each revision |
| 9 | given a shown document of version 1 and a pending one of version 2, when both are on screen, then each is drawn with its own families | Share one `AppComponents` |
| 10 | given a family that only version 2 has, when a screen of version 1 names it, then the problem is `Mismatch` with that family | Check against the latest families |
| 11 | given fonts, when the app passes none, then a change to no version is sent | Send nothing for null |

"Drawn with" is checked by what is drawn or by the family the text gets, never by a value that the code under test gave you.

# Commands

- `./gradlew :consumer:jvmTest :consumer:detekt` while you work
- `./gradlew :consumer:check :consumer:compileAndroidDeviceTest :contract-tests:check`, on each code commit
- Ten runs of the new session tests in a row on the last commit, to find one that fails now and then
- The full check of the common rules, once

# What could go stale

- The KDoc of `SsrScreen`'s `fonts` says that a change draws the screen with the new families at once. After this slice the shown document keeps its fonts until the producer sends one for the new version.
- `contracts/consumer-api.md` "Showing a screen", `contracts/messages.md` rules 3c and 3e, `contracts/font-bundle.md` "How the two sides agree at run time", `research.md` "Consumer API", `data-model.md`, and `docs/limitations.md`. The design has the new text for most of them.
- An app that sends a version to a server that does not hold it is refused. Say it in `consumer-api.md`: publish the server with the new version first.

Another run changes the sentences about the server at the same time, so change only those about the app.

# Out of scope

`producer`, `core`, the build that makes `AppFonts` from the declared fonts (T055), the public builder, sending the version again on a retry in any other way than through the introduction, and any clean-up that your change does not need. No phone is available: the check on a phone is done later by someone else.

# When stuck

If one tree cannot get its own `AppComponents` without a second measuring of every app component for each document, stop there, describe what you measured and report.
