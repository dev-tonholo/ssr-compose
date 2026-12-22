Crew role: worker · Dispatched by: engineering-manager · Item: #385 (T128, repair of slice 4, the fonts of a session)

# Goal and why

Slice 4 gives each session the fonts of the version its app introduced. The review found the production code right in every probe, and two tests that stay green when the code they are about is broken. Make those two tests fail for the reason in their names, and settle one case that the slice left open.

# Size

Small, about 60 changed lines, mostly tests.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for what a session owns.

# Base and branch

Your branch is `crew/385-session-fonts-repair`, made from `f63bcd9b4caff9f5ec135c6dc2917f0facf03c77` (branch `crew/385-session-fonts-ported`). It holds the four commits of slice 4 on top of slices 2 and 3, moved there without a conflict. Nobody has built them there yet, so build the base first:

| Commit | Subject |
|---|---|
| `ae4a4c13` | feat(producer): give consumer fonts the families of one font version |
| `4060cf04` | feat(producer): read a text in a family of the session's font bundle by its name |
| `02221d6d` | feat(producer): name the font version of each screen it sends |
| `f63bcd9b` | feat(producer): give each session the fonts of the version its app introduced |

A repair of one of these commits is its own commit with the message `fixup! <the full subject of the commit it repairs>` (`git commit --fixup=<sha>`). This is the one exception to the Conventional Commit rule. Do not fold them. Never push to `crew/385-session-fonts-ported` or `feat/385/session-fonts`.

The review with its proofs: `git fetch origin crew/report-385-session-fonts-review`, then `git show FETCH_HEAD:cloud-report.md`.

# What to repair

1. `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/BundleFamilyReadingTest.kt:46`, "given a text in the bundled Roboto and a session with a bundle, when read, then it names no family". Give the bundle of the test a family that equals the default one, `FontFamily(bundledRobotoFaces())`, so that a lookup in the bundle would find it. The break that must turn it red: in `TextReading.kt` change `if (family == fonts.default)` to `if (family == fonts.default && fonts.nameOf(family) == null)`. Repairs `4060cf04`.
2. `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/ProducerSessionFontTest.kt`: a new test that opens a session with `VERSION_2`, uses `family("other")` in the weight its file has, and asserts the name that is written and the version of the message. Name it by the rule given/when/then. The break that must turn it red: in `Conversation.kt`, `consumerFonts`, take the families of the first held version in place of the asked one. Repairs `f63bcd9b`.
3. `Conversation.kt`, `HeldFonts.consumerFonts`: a version that was admitted and is not held gives a session with Roboto only and no version, and `family("brand")` then says that the app declares no font, which is false. Admission and the held fonts disagree only through a mistake inside the producer, so the session must fail and say so: `checkNotNull(familiesOf(version = asked)) { ... }` with a message that names the version and says that it was accepted but its fonts were not loaded. No version stays Roboto only. Test first: a session with an admitted version that is not held ends with that error and sends no screen. If a test or a helper of today admits a version without holding fonts for it, give it held fonts, and list each one in the report. Look at how a failure in the setup of a conversation reaches the server's developer and the app today, and say it in the report: the app must get the same end as for any other fault inside the producer, and the message must not be sent to the app. Repairs `f63bcd9b`.
4. The sentence about when a frame is sent: "it sends a frame only when its document or `pending` differs from the last one sent" in `specs/001-consumer-catalog-bridge/design/R20-server-rendered-content.md`, section about threads, and the same rule in `design/T125-app-components.md` if it speaks of today's code. The font version counts now too. Change only the words that need it. `git grep -n "differs from the last one sent"` lists the places. Repairs `02221d6d`.
5. The refusal for a family that is neither the bundled Roboto nor in the bundle gives the developer no hint in a screen with many texts. Look at what `NotSendable` details other refusals of a text give today. If one of them already names the text or the node, do the same here with a test. If none does, change nothing and say so.

Leave the other nits of the review as they are, with one line of reason each in the report.

# Commands

- `./gradlew :producer:check :contract-tests:check --configuration-cache --continue` on the base, before your first change
- `./gradlew :producer:test --tests '*BundleFamilyReadingTest' --tests '*ProducerSessionFontTest'` for the red and the green runs
- `./gradlew :producer:check :contract-tests:check --configuration-cache --continue` on each of the four commits with its fixups folded in, in a throwaway worktree (`GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 4e9eb273c5742ffd2e84cd68f15c128ffbf69726`)
- The full check of the common rules, once, on the head

If Maven Central answers 429, wait two minutes and run the same command again.

# Done

- The report has the output of each red run, with the break that caused it, for repairs 1, 2 and 3.
- The folded commits build alone, and the folded head has the same files as your branch.

# What could go stale

`docs/limitations.md`, `contracts/font-bundle.md` and the KDoc of `ConsumerFonts`, if repair 3 makes a sentence there wrong.

# Out of scope

`consumer`, the font resolver of a scene (slice 6), the admission of a font version (slice 7), and any other text.

# When stuck

If repair 3 breaks a session test in a way that needs a design choice, leave repair 3 out, keep the others, and describe the choice with the exact test.

# Report

`crew/report-385-session-fonts-repair`, made from the head of your work branch, as the common rules say.
