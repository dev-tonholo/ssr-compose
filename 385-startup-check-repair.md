Crew role: worker · Dispatched by: engineering-manager · Item: #385 (T128, slice 1), repair after the review

# Goal and why

The server now checks its packaged fonts when it starts. The review found one case where a good server would not start, three sentences in the documents that become false, and a missing test for the public function. Fix these, so the change can become a pull request.

# Size

Small to medium: one small rule in `StartupFontBundles`, clearer error messages, about five tests and four texts.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `feat/385/check-fonts-at-start`, head `e2e358a902df3fda1140a3f498c687df74d43d25`. Your branch: `crew/385-startup-check-repair`, made from that head and then rebased on `origin/main` at `8cc24efb` or newer. Name the commit of `main` you used. Do not push to `feat/385/check-fonts-at-start`.

# Read first

The review: `git fetch origin crew/report-385-startup-check-review` and `git show FETCH_HEAD:cloud-report.md`.

# What to do

1. One index seen twice must not stop the start. `ClassLoader.getResources` asks the parent and the child, so one jar can come back twice with the same URL. Count results with the same `location` text once. Compare the text and never two `URL` objects, because their `equals` can ask the network for a host name. Two different locations still stop the start, also when their bytes are the same: the owner decided that.
2. Every message must say what to do, in one short sentence at its end:
   - for a broken or missing file: `Run ssrFontResources again and rebuild the server.`
   - for two indexes: `Keep only one of them.`
   Check that `ssrFontResources` is the real task name in `gradle-plugin` before you use it.
   Every message about a file that was found also gives its `location`. A message about a missing file keeps the version, the family and the file.
3. The KDoc of the public `Producer { }` in `Producer.kt`: say in its `@throws IllegalStateException` that more than one font versions index also stops the start.
4. Correct these texts, which `main` changed after your base:
   - `docs/limitations.md`, "Fonts and faces": "The producer loads no font bundle yet, so it also refuses an app that sends a font version". It must agree with the section this branch adds a few lines later. Say once that the producer checks the packaged bundles at start and cannot use them yet, and remove the repeated part.
   - `specs/001-consumer-catalog-bridge/contracts/font-bundle.md:49`: "The producer's loading and these checks at start are not built yet (T128)." The checks of packaged bundles are built. The loading for a session is not.
   - The same file, "Not built yet (T128): loading a bundle in the producer": still true for a session. Change it only if it now reads as wrong.
   - `specs/001-consumer-catalog-bridge/contracts/producer-api.md:81`: "`Producer { }` has no `fonts` block, loads no font bundle and refuses every `fontVersion`." It now checks the packaged bundles and keeps none of them.
5. The nits: no double blank lines in `StartupFontBundlesTest.kt`, private helpers after the tests, and take out "given a producer failed on a broken bundle, when another has good resources, then it starts" if no realistic change can make it fail.

# Tests

Write each one first and keep its red output.

- A parent and a child `URLClassLoader` over one jar: the check passes.
- A parent with one jar and a child with a copy of it: the check stops and the message names both.
- The message of a changed font holds the location and the action.
- The public `Producer { }`, not the internal one, stops on a broken packaged index. The module already runs some test classes alone (`aloneInItsJvmTestClasses` in `producer/build.gradle.kts`). Add one task like that, whose class path has one more folder with a broken `ssrcompose/font-versions.json`. The review found that replacing `StartupFontBundles()::check` in the public function with an empty function fails no test, so this is the break your test must catch.
- With the thread's context class loader set to one that holds a broken index, the public `Producer { }` still starts. The owner decided that fonts are read through the library's own class loader. If this fits in the same task as the test before, put it there. If it needs more than about 30 lines, leave it out and say so.

# Commits

Fold every fix into the commit that wrote the line, so the branch reads as if it was right from the start: `git commit --fixup=<commit>` and then `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash origin/main`. A new test may be its own commit. Each commit builds and passes `./gradlew :producer:test :producer:detekt` alone.

# Commands

- While you work: `./gradlew :producer:test --tests '*StartupFontBundlesTest' --tests '*ProducerStartupTest'`
- `./gradlew :producer:check :contract-tests:check`
- The full check of the common rules, once, on the last commit
- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`

# Done

- The two medium and the two minor findings are fixed, each with its red output or the corrected text.
- `git grep -n "loads no font bundle\|not built yet (T128)\|Not built yet (T128)" -- docs specs`: every hit is true, and the report lists each with one word why.

# Out of scope

Using a font version in a session, the public `fonts(version) { }` builder, `core`, `tooling`, `gradle-plugin`, `consumer`, `tasks.md`, and whether two copies with the same bytes should pass.

# When stuck

If the test for the public function needs a change in production code, stop there, keep the rest, and say in the report which change it would need.

# Report

As in the common rules. Add the total size of the branch: `git diff --shortstat origin/main...HEAD`.
