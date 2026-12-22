Crew role: worker · Dispatched by: engineering-manager · Item: #385 (T128, repair of slice 2 and port of slice 3)

# Goal and why

Two deliveries came back from review. Slice 2 (the producer loads each packaged font when it starts) needs one real fix: a broken font file can stop the server with a bare `IndexOutOfBoundsException` that names no version, family or file. Slice 3 (refuse variable fonts) passed, with small text fixes, and must now sit on top of slice 2. At the end there are two branches, one on top of the other, ready to become two pull requests.

# Size

Small. About 80 changed lines on slice 2, and a port of 4 commits with about 30 changed lines on slice 3.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the seam between `producer` and `producer-text-layoutlib`.

# Base and branches

- Slice 2 is `feat/385/held-fonts`, head `f00e7a0d`, 4 commits on `47af3eb56f7dd163728aa3172bdc681a69dff976`: `e7888d5e`, `c79403bd`, `95995929`, `f00e7a0d`.
- Slice 3 is `feat/385/refuse-variable-fonts`, head `a6fbd400`, 4 commits on the same base: `5bc3fb08`, `1d741f98`, `0e7b5a06`, `a6fbd400`.
- Your first branch: `crew/385-held-fonts-repair`, made from `f00e7a0d`.
- Your second branch: `crew/385-variable-fonts-ported`, made from the head of your first branch once that is done.
- Never push to the two `feat/385` branches.
- Fetch the two reviews too. They hold the evidence and a ready test: `git show origin/crew/report-385-held-fonts-review:cloud-report.md` and `git show origin/crew/report-385-variable-fonts-review:cloud-report.md`.

A repair of an existing commit is its own commit with the message `fixup! <the full subject of the commit it repairs>` (`git commit --fixup=<sha>`). This is the one exception to the Conventional Commit rule. Someone else folds them later. Do not fold them yourself.

# Part 1: slice 2

## 1. The engine keeps its promise

`TextEngine.loadFont` documents `IllegalArgumentException` "when [bytes] are empty or not a font the engine can read" (`producer-text-layoutlib/src/main/kotlin/dev/tonholo/ssrcompose/producer/text/layoutlib/TextEngine.kt`). `LayoutlibTextEngine.loadFont` (line 32 of `LayoutlibTextEngine.kt`) lets an `IndexOutOfBoundsException` of Layoutlib through. `HeldFontsLoader.loadIntoEngine` catches only `IllegalArgumentException`, which is right. So the fix goes into the engine: it turns that error into an `IllegalArgumentException` with the original as its cause.

Test first, in `LayoutlibTextEngineRefusalTest`, with the real engine. Finding 1 of the slice 2 review has a mutation of Roboto that gives such a file. Make it smaller first: find the fewest changed bytes that still give the error, and write the test with those, so that its name and its Arrange part say what is broken in the file. If no small change gives the error, use the mutation of the review as it is.

Before you choose what to catch, run a throwaway probe over at least 20,000 mutations of two different Roboto files and count the exception types `loadFont` throws. Name each type you find in the catch. Do not catch `Exception`, `RuntimeException` or `Throwable`. If the JVM itself dies on a file, stop there, keep the bytes that did it out of the repository, and put the way to make them in the report.

This is a normal commit of its own: `fix(producer): refuse a damaged font with the documented error`.

Then one test in `HeldFontsLoaderTest`, with the real engine only if the class already has one, that a packaged file the engine refuses this way fails with an `IllegalStateException` that names the version, the family and the file. If an existing test with the fake engine already proves that for `IllegalArgumentException`, no new one is needed. Say which it is.

## 2. The fonts reach the text layout

`Producer.kt:80` gives the held fonts to the text layout and no test fails without it. Finding 2 of the slice 2 review has the whole test, built on `LocalServerTextLayout.current`. Put it into `ProducerStartupTest` or `ServerTextLayoutProvisionTest`, whichever already has the helpers it needs. Use named arguments for `ScaledTextMark`. It must fail when line 80 of `Producer.kt` says `textLayout = textLayout,` in place of `textLayout = textLayout.withFonts(fonts = heldFonts.engineFonts),`. Repairs `f00e7a0d`.

## 3. Small things

- `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/font/FingerprintedFontTest.kt:42` has 121 characters. Make it at most 120. Repairs `c79403bd`.
- `HeldFonts.versions` has no caller. Remove it. Repairs `f00e7a0d`.
- `ProducerStartupTest`, the test that starts with "given a failed load": its `assertTrue(actual = configured)` cannot fail. Two other tests in the file have the same line and keep it. Remove it and whatever only served it. Repairs `f00e7a0d`.
- `specs/001-consumer-catalog-bridge/contracts/font-bundle.md`, section "How the two sides agree at run time": the sentence "Not built yet (T128): loading a bundle in the producer, `ConsumerFonts` on `SsrScreen`, ..." must become "Not built yet (T128): serving a session with a loaded bundle, `ConsumerFonts` on `SsrScreen`, ..." with the rest of the sentence unchanged. Repairs `f00e7a0d`.
- `specs/001-consumer-catalog-bridge/research.md`, the line that says a font file is "checked again by the producer at start, and parsed only by Skia": change the end to "checked again by the producer at start, and parsed only by Skia and by Layoutlib, which measures server text with it". Repairs `f00e7a0d`.

# Part 2: slice 3 on top

Cherry-pick the four commits in order onto the head of part 1. `StartupFontBundles.kt` and its test are now `HeldFontsLoader.kt` and `HeldFontsLoaderTest.kt`. The call to `requireStaticFont` goes into `HeldFontsLoader.loadFont`, after the fingerprint check and before `isReadableFont`, so a refused file never reaches the engine. In `font-bundle.md` keep slice 2's bullet about untrusted input and add slice 3's bullet about variable fonts after it.

Then the fixes, each as a fixup of the commit it repairs:

1. The producer's message has a double period: "... file per weight.. Replace this font in the app". Make it one period, for example with `removeSuffix(".")` on the text of the cause. A test that starts from a packaged variable font must fail when the double period comes back. Repairs `0e7b5a06`.
2. In `core/.../font/internal/StaticFont.kt` the text "It is not a font." is wrong for a WOFF2 file. Make it "It is not a TTF or OTF font." Update the tests that read it. Repairs `5bc3fb08`.
3. The KDoc of `FontBundleReader.requireStaticFont`: `@throws FontBundleException when [bytes] are a variable font, a font collection, too short for a table list, or do not start as a TTF or OTF font.` Repairs `5bc3fb08`.
4. `font-bundle.md`, at the end of the bullet about variable fonts, add: "Both read only the file's header and table list for this check, before Skia or Layoutlib sees the file." Repairs `a6fbd400`.
5. `research.md`, the same line as in part 1: after "which measures server text with it" add "; before that, our own code reads only its header and table list". Repairs `a6fbd400`.
6. `specs/001-consumer-catalog-bridge/contracts/build-tooling.md`, the row of `ssrFontBundle`: after the sentence "Fails when the `fonts.json` would be over the size cap the reader allows." add "Fails also on a variable font, a font collection and a file that is not a TTF or OTF font." Repairs `a6fbd400`.

# Files to change

Part 1: `LayoutlibTextEngine.kt`, `LayoutlibTextEngineRefusalTest.kt`, `HeldFonts.kt`, `FingerprintedFontTest.kt`, `ProducerStartupTest.kt` or `ServerTextLayoutProvisionTest.kt`, maybe `HeldFontsLoaderTest.kt`, `font-bundle.md`, `research.md`.

Part 2: the files of the four commits, `build-tooling.md` and `research.md`.

# Commands

- `./gradlew :producer-text-layoutlib:test --tests '*LayoutlibTextEngineRefusalTest'`
- `./gradlew :producer:test --tests '*HeldFontsLoaderTest' --tests '*ProducerStartupTest' --tests '*FingerprintedFontTest' --tests '*ServerTextLayoutProvisionTest'`
- `./gradlew :core:jvmTest --tests '*Font*' :tooling:test --tests '*FontBundleStep*'`
- `./gradlew :gradle-plugin:functionalTest --tests '*Font*'`, once, on the head of part 2
- `./gradlew :core:check :tooling:check :producer:check :producer-text-layoutlib:check :contract-tests:check --configuration-cache --continue`, on the head of part 1 and on the head of part 2
- The full check of the common rules, once, on the head of part 2

If Maven Central answers 429, wait two minutes and run the same command again.

# Done

- Both branches are pushed, the second one starts at the head of the first.
- `git diff f00e7a0d..crew/385-held-fonts-repair` holds only part 1.
- The report has the red output of each new test and the break that makes it fail, the table of exception types from the probe, and `git range-diff 47af3eb5..a6fbd400 crew/385-held-fonts-repair..crew/385-variable-fonts-ported` with one line for each difference.

# What could go stale

`git grep -n "It is not a font"` and `git grep -n "parsed only by"` must give no old sentence at the head of part 2. `git grep -n "StartupFontBundles"` must give nothing.

# Out of scope

Finding 3 of the slice 2 review (a font file that changes after the start is measured with a fallback and nothing reports it). It is settled with slice 4. Also sessions, `consumer`, the font resolver, and any other text.

# When stuck

If the cherry-pick needs a choice this brief does not make, take the one that keeps slice 2's structure and say so in the report.

# Report

`crew/report-385-fonts-repair`, made from the head of the second branch, as the common rules say.
