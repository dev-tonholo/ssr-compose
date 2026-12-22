Crew role: worker · Dispatched by: engineering-manager · Item: #385 (T128, slice 9: the app's fonts, repair after the review)

# Goal and why

The review of the app's font type asks for one correction and three small ones. An app developer reads the KDoc of `ScreenProblem.Mismatch` and looks for a component called `brand`, while `brand` is a font family. And nothing tells the developer that a problem stays on the screen when the app gives the missing family later.

# Size

Small: three texts and two tests, under 120 changed lines.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `crew/385-app-fonts-ported`, commit `87fbc8be` (four commits on `514969b1d1cf41c49452181541a4ea0674ee0c52`): `90970b9e` add the app's font type, `2f93f780` draw named server text with the app's families, `9c73890c` show a mismatch for a family the app lacks, `87fbc8be` describe the app's fonts and the mismatch for a family. Your branch: `crew/385-app-fonts-repair`.

Each repair is a commit with the message `fixup! <the full subject of the commit it repairs>` (`git commit --fixup=<sha>`). This is the one exception to the Conventional Commit rule. Do not fold them.

The review: `git fetch origin crew/report-385-app-fonts-review`, then `git show FETCH_HEAD:cloud-report.md`.

# What to do

1. `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/ScreenProblem.kt`, KDoc of `Mismatch`. New text: `The app received something it cannot draw. [component] names it: the component's name, or, for a server text, the name of the font family the app does not have. It should not happen.` Repairs `9c73890c`.
2. `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreen.kt`, KDoc of `fonts`. After `A change draws the screen with the new families and keeps the conversation.` add: `It does not clear a [ScreenProblem.Mismatch] for a family that was missing: the next screen of the server or a retry does.` Repairs `9c73890c`.
3. `specs/001-consumer-catalog-bridge/contracts/consumer-api.md`, line 50, after `A text whose family the new ones lack is then not drawn.` add: `A mismatch that is already shown stays until the server sends another screen or the user retries, also when the new fonts have the family.` The same fact in one sentence in `docs/limitations.md`, line 135, after `that text is not drawn.` Repairs `87fbc8be`.
4. A session test in the class that holds the other tests of missing families (`ConsumerSessionFontsTest`): given a screen refused for a family the app lacks, when the app gives fonts that have it and the server sends the next screen, then that screen is shown. It must fail when `decode` in `ConsumerSession.kt` reads the families once per conversation. Repairs `9c73890c`.
5. A session test that `fonts` is read on the session's own dispatcher and not on the decoding context. It must fail when `val families = ...` moves into the `withContext` of `decode`. If that needs more than 25 lines or a new helper class, leave it out and say so. Repairs `9c73890c`.

Check each quoted text against the base before you change it.

# Commands

- `./gradlew :consumer:jvmTest --tests '*AppFonts*' --tests '*MissingFamily*' --tests '*ConsumerSession*'`
- `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest --configuration-cache --continue`, on each of the four commits of the base with its own repairs folded in, in a throwaway worktree, because the branch moved to a new base since the review
- `./gradlew :consumer:compileAndroidDeviceTest`, once
- The full check of the common rules, once, on your head

If Maven Central answers 429, wait two minutes and run the same command again.

# Done

The branch is pushed, the red output of each new test and its break are in the report, and the four folded commits pass alone.

# What could go stale

`git grep -n "cannot draw for the placed"` must give nothing.

# Out of scope

Clearing the problem when the fonts change, sending the font version (slice 10), any other file.

# When stuck

If a test of the base fails before you change anything, stop and report its name and output.
