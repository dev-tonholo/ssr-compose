Crew role: worker · Dispatched by: engineering-manager · Items: #256 and #385 (T128, slices 6 and 7: one font resolver per scene, then accept the font versions the producer loaded)

# Goal and why

The producer already loads the packaged font bundles at start, lays a session out in the fonts of its version and follows a version change. But it still refuses every app that names a font version, because two things are missing.

- Every screen shares one Compose font resolver. A font that server code loads there stays for the life of the process and can change what another session measures with `TextMeasurer` (#256). The owner chose one resolver per screen scene, on the condition that it costs at most 30 KB more per session. It was measured on the reference server and costs nothing more.
- The admission gets an empty set of font versions. After this delivery it gets exactly the versions that are loaded.

# Size

Medium, two branches that become two pull requests. Part 1 is mostly deleted code, about 350 changed lines. Part 2 is about 300. If one part goes past 1,000 lines, stop at a commit that builds alone and report what is left.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the scene thread and for what a session owns.

# Base and branches

- `crew/256-scene-resolver`, made from `e966efef` on branch `crew/385-fonts-stack`. That base is `main`, then the open pull request about the size of an open screen, then slices 4, 9 and 5 of the fonts.
- `crew/385-admit-held-fonts`, made from the last commit of the first branch.

# Read first

`git show origin/crew/cloud-briefs:385/design.md`: "#256 and when a version's resolver is created" (option B is decided), "Slice 6: the resolver (#256)" variant B, "Slice 7: turn it on", "Text to land" and "New ADR". It is older than your base. Where this brief and the design differ, this brief wins.

# Part 1: one resolver per scene (#256)

- `ScreenScene.setContent` provides no `LocalFontFamilyResolver` any more. Compose creates an empty one for each scene.
- Delete what only served the shared one: `internal/font/RobotoFontResolver.kt`, `LoadedFontResolverTest`, `RobotoFacesLoadedFirstScreenTest`, the `robotoFacesLoadedTest` entry in `producer/build.gradle.kts`, and the memory scenario `HostsSharedFonts` with its function. Then search for what nothing uses any more, for example in `RobotoFace` or `bundledRobotoFaces`, and delete it only when this change left it unused.
- `ScreenSceneFontResolverTest` asserts the opposite of today.
- The new record is `docs/adr/0043-each-screen-scene-has-its-own-font-resolver.md`. Number 0042 is taken by another open branch, so do not use it and do not mention it. Take the text from the design, with the status `Accepted on 2026-12-22 by the owner (#256)` and the date 2026-12-22. The numbers of the run on the Linux reference server, 1,000 live screens, medians of five runs: 1,146 KB for each session with the shared resolver and 1,146 KB with one per scene (single runs 1,117 to 1,156). A screen that also measures one text with `TextMeasurer`: 1,359 KB, so 213 KB more. Say nothing about a load time, since none was measured.
- Mark ADR 0030 as replaced in part, the way ADR 0029 is marked, and add the row in `docs/adr/README.md`.
- `contracts/producer-api.md`, "Writing a screen", gets the bullet about `TextMeasurer` from the design. Add one sentence: never measure text outside the composition's own thread, because Compose's font cache has no lock (ADR 0021).
- The `system-architecture` skill in `.ai/skills/` says that a version has one resolver. Correct that line, and run `python3 .ai/scripts/sync-agents.py` if the check asks for it.

| # | Test | Break |
|---|---|---|
| 1 | given two scenes, when each composes, then each has its own resolver, and a popup has the one of its scene | Provide a shared resolver |
| 2 | given a screen that measured a foreign font with a glyph Roboto lacks, when another screen measures that glyph with `TextMeasurer`, then its width is as if it ran alone | The same |

Test 2 needs Linux and a font with a glyph that the system fonts lack. The design tells how to make it: Roboto with one `cmap` segment moved to U+E1A7, in memory. Skip it on macOS with an assumption, as other tests of the module do. If the test needs more than about 60 lines for the font, stop, leave it out and say so in the report.

# Part 2: accept the loaded versions (#385)

- An app that names a font version the producer loaded at start is accepted. One that names another version is refused, as today. An app that names none gets Roboto only, as today.
- The versions come from `HeldFonts`, the one place that knows what is loaded. `ProducerBuilder.build` fills `Registration.fontVersions` with them.
- After that, the loaded versions and the accepted versions are the same set by construction. `ProducerSession`, `ConversationSetup` and `FontChanges` carry `fontVersions` only because they could differ until now. Remove that parameter from the three when nothing needs it any more, with the test that proves the difference (`given fonts loaded for a version not admitted ...`). If you find a reason to keep it, keep it and write the reason in the report.
- In production the fonts come from the class path. Test through `Producer(...)` with injected `PackagedFonts`, and one test with a real packaged bundle if the module already has one on a test class path (look at `brokenPackagedFontsTest`). Do not add a new Gradle test task for it.

| # | Test | Break |
|---|---|---|
| 1 | given a packaged version, when an app names it, then it is accepted and its text is measured with it | Leave the set empty |
| 2 | given a packaged version, when an app names another one, then it is refused | Accept any version |
| 3 | given two packaged versions, when an app changes from one to the other, then the screen names the new one | Accept only the first |

In test 1, "measured with it" must fail when Roboto is used in its place: use a font with other widths, as `ProducerSessionFontChangeTest` does.

What could go stale: `docs/limitations.md` "Packaged font bundles" and what it says near the top about fonts, `contracts/producer-api.md` (the last sentence of the `fonts.family(name)` bullet, and the design's bullet about `remember(fonts)`), `contracts/font-bundle.md` "How the two sides agree at run time", `contracts/messages.md` rule 3e, the KDoc of `ConsumerFonts`, `data-model.md`. Say only what is true after this part: the server accepts a version, and the library's app side does not send one yet. Another run adds that at the same time, so change only the sentences about the server.

# Proof

Each new test is red first, and red again under its own break.

# Commands

- `./gradlew :producer:test --tests '*FontResolver*' --tests '*FontChange*' --tests '*Admission*' --tests '*ProducerStartup*'` while you work
- `./gradlew :producer:check :contract-tests:check` on each code commit
- The full check of the common rules, once, on the head of the second branch

# Out of scope

The public builder for fonts by hand (slice 8), the app side (`consumer`), `core`, a limit on the number of versions, memory measurements.

# When stuck

If a sendable text changes its size after part 1, stop: the design says that Layoutlib measures every one of them and that this cannot happen. Describe the text and report.
