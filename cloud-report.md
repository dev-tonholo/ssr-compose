CHANGES REQUESTED

`docs/116` CHANGES REQUESTED (one finding, one sentence in ADR 0003)
`docs/118` PASS
`docs/115` PASS

Base `725bf09b2`, which is `main`. Heads: `docs/116/catalog-adrs` 7f3f417, `docs/118/registry-and-build-skill` dd23344, `docs/115/editor-setup` 0359bf9. Each has one commit.

# docs/116: finding

Medium. `docs/adr/0003-compiler-created-bridge-per-catalog.md:26`. "The enum entries are added through compiler internals" reads as something that is built today. It is not.

- The sentence is in the present tense, under "Consequences". The only limit the ADR states is "Choice parameters are not built yet (T048)" (line 27). A reader can take it that the enums exist and only the parameters are missing.
- The producer side of the compiler plugin creates no enum. `BridgeComponent.kt` has four parameter kinds, none of them a choice, and `BridgeParameterMapping.kt` turns every other shape down.
- No open `feat/49`, `feat/50`, `feat/51` or `feat/52` branch adds enum creation in `compiler-plugin/src/main`.
- `tasks.md` on `feat/52/scalar-and-list-kinds` says "Still open: choice parameters and their enums".

The ADR cannot be corrected after the merge. Suggested fix, on line 27: "Choice parameters and their enums are not built yet (T048)." It stays true with both branches that are on their way to `main`, and it matches what `docs/115` says. The repair brief gave the shorter sentence, and the repair report raised this as an open question.

The case against this finding: an ADR states its decision in the present tense, and a careful reader can infer that enums wait for choice parameters. I still ask for the change, since it costs a few words now and cannot be made later.

# Are the other points done

- `docs/116`: findings 1 to 6, 8 and 10 are done as the repair brief words them. 7 is left, and the date of 9 is left, both on purpose. The sentence that 9 asked for is there. The enum part of 10 is the finding above.
- `docs/118`: findings 1 to 5 are done. 6 is left on purpose.
- `docs/115`: findings 1 to 4 are done. 5 is left on purpose.

# The changed sentences

`docs/116`, all six ADRs, 0003 to 0008 (the run brief says five). Read against the code and the record. Apart from the finding, nothing is wrong today.

- ADR 0003: created functions are internal (`BridgeDeclarationGenerator.kt:51`), only named components are created (`NamedBridgeComponents.kt`), the Gradle plugin passes the order flag (`SsrComposePlugin.kt`, `runBeforeComposeCompiler`).
- ADR 0004: fragments are the only built step. The follow-up says so. T045, T047, T105 and T114 are open in `tasks.md`.
- ADR 0005: `tooling` and `catalog-model` count as the compiler plugin deliverable in the constitution. The constitution says nothing may work only through Gradle.
- ADR 0006: `ssrCatalogSync` is a stand-in that logs a line, wired to IDE sync through `idea-ext` (`SyncHook.kt`). The `https`, path and 16 MiB rules match `contracts/build-tooling.md`.
- ADR 0007: the module list matches `settings.gradle.kts`. `core`, `consumer` and `producer` do not depend on `catalog-model`. ADR 0036 is dated 2026-12-07.
- ADR 0008: refusal at the introduction (`Admission.kt`), "screen cannot be shown" with the session kept (`Conversation.kt`, `open`), and `ComponentFromOtherCatalog` with no screen sent (`ComponentGuard.kt`, `Conversation.kt`, `reject`). No user document states the repeated layout cost.

`docs/118`: the three extra producer tasks are the ones `producer:test` leaves out and `check` adds (`producer/build.gradle.kts`). `consumer` and `contract-tests` have `androidHostTest` folders. The libraries in the module table that I looked up are in the build files. I ran no Gradle command, not even a dry run.

`docs/115`: issues #51, #52 and #74 are open and are the catalog tasks, the bridge parameter kinds and the sample work. The index is read when the plugin registers (`BridgeExtensionRegistration.kt`, and R16). The five points of "Known behaviour" match R16. The advice on opening the registry and restarting the IDE was not tried.

# Commands

Each in a clean worktree of the branch head.

| Command | `docs/116` | `docs/118` | `docs/115` |
|---|---|---|---|
| `python3 .ai/scripts/check-links.py` | 0 (313 links, 0 broken) | 0 (358, 0 broken) | 0 (292, 0 broken) |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | 0 | 0 |

No build, as the run brief says. No new tests in these branches.

# Noticed, not blocking

- ADR 0004 and ADR 0006 say the part, bundle, check and sync steps are not built yet. That is true on `main` today. Open `feat/49`, `feat/50` and `feat/51` branches work on those tasks. If they merge first, read the two follow-ups again before `docs/116` goes in. Merging `docs/116` first avoids it.

# Open questions

- None that changes a verdict.
