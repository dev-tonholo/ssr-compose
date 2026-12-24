All findings are done except those named as left. Three branches, one commit each on `725bf09b2`, pushed with `--force-with-lease`.

# Heads

| Branch | Before | Now | Commit message |
|---|---|---|---|
| `docs/116/catalog-adrs` | `5cebae0` | `7f3f417` | `docs(adr): record the catalog and bridge decisions` |
| `docs/118/registry-and-build-skill` | `bb47abd` | `dd23344` | `docs: list the library modules in the agent build files` |
| `docs/115/editor-setup` | `bd3b5a2` | `0359bf9` | `docs: describe the editor setup` |

This report branch starts at the head of `docs/115/editor-setup`.

# Row 1, ADRs

1. ADR 0006 follow-up now names `(T046, T047)`.
2. ADR 0008 follow-up: "the spec states this cost. The user documentation does not yet."
3. ADR 0005 option 1: "two more artifacts (`tooling` and `catalog-model`), part of the compiler plugin deliverable."
4. ADR 0005: "both build tools will share one implementation of the catalog steps."
5. ADR 0004: "Each module's part is meant to be cached on its own, which is not checked yet (T114)."
6. ADR 0008: "and reports a `ProducerEvent`."
7. Left as it is. The review says the follow-up line, which says the sync is not built, is enough for a decision record.
8. ADR 0006 Decision: added "The sync also runs on IDE import."
9. Date left. ADR 0007: "[ADR 0036] made the desktop target part of the library later."
10. ADR 0003 follow-up: added "Choice parameters are not built yet (T048)." and nothing else, as the brief says.

# Row 2, agent files

1. Registry: added `:consumer:testAndroidHostTest` and `:contract-tests:testAndroidHostTest`. Skill: new step 3 for Android host tests, also for `core` and `core-testing`.
2. Registry Build row: added `./gradlew -p build-logic test`. I also added it to the skill (step 4 and "Verify"), since `build` does not run it.
3. Skill step 1: says which three tasks `:producer:test` leaves out and that `:producer:check` runs them.
4. Registry: `ANDROID_SERIAL=<serial>` before `:consumer:connectedAndroidDeviceTest`.
5. Skill step 5 is now "A faster run without the Gradle TestKit tests", and "Verify" says "Run these before you report. Step 5 does not replace `./gradlew build`."
6. Left, as the brief says: the module commands stay in the registry, the skill, `testing.md` and `guidelines.md`.

# Row 3, editor setup

1. First paragraph, "What is not checked" and the text before the check list say the choice enums are not built yet (#52). Before the list: "Until #52 is done, item 1 covers only the bridge functions and item 3 waits."
2. The list waits for the catalog tasks (#51), the choice enums (#52) and a sample that uses a created bridge (#74). I read the three issues: all open, with those subjects.
3. Item 2: "A new catalog component that the code names resolves after `ssrCatalogSync` and a Gradle sync."
4. Added "To open the registry, use Help, then Find Action, and type `Registry`." and "for example by restarting the IDE". Neither was tried in an IDE, and the repository does not record them. The first is common IDE knowledge. The second is inferred from the plugin being kept in memory.
5. Left, as the brief says.

# Commands

| Command | Where | Exit |
|---|---|---|
| `python3 .ai/scripts/check-links.py` | each branch head | 0, 0, 0 (313, 358, 292 links, 0 broken) |
| `python3 .ai/scripts/sync-agents.py --check` | each branch head | 0 |
| `python3 .ai/scripts/lint-roles.py .ai/agents` | each branch head | 0 |
| `./gradlew :contract-tests:testAndroidHostTest :consumer:testAndroidHostTest` | row 2 | 0 |
| `./gradlew -p build-logic test` | row 2 | 0 |
| `./gradlew build --dry-run`, `./gradlew :producer:test --dry-run` | row 2 | 0, 0 |

`sync-agents.py` wrote nothing, so there are no generated copies to add.

The Gradle commands ran with an init script outside the repository that reads Maven Central through the Google mirror. Without it the first run failed to resolve dependencies.

The dry runs show that `build` runs the four host test tasks, `functionalTest` and the three extra producer tasks, and not the `build-logic` tests. `:producer:test` alone runs none of the three extra tasks.

# Skipped

The full check (`./gradlew build -x functionalTest`) was not run: there is no code commit. No new tests, so no red output. Nothing that needs a device or an IDE was run.

# Noticed and not changed

- `specs/001-consumer-catalog-bridge/research.md` R10 (line 282) says the repeated layout cost is "stated in the spec and in the user documentation". The user documentation does not state it.
- `specs/001-consumer-catalog-bridge/spec.md` line 391 says "the documentation says so plainly". No user documentation says it yet.
- `research.md` R10 (line 278) says the producer "calls the observer". It emits a `ProducerEvent` (ADR 0034).
- `specs/001-consumer-catalog-bridge/design/R5-build-tool-plugins.md` line 34 counts `tooling` and `catalog-model` as additions to the four deliverables. The constitution says they are part of the compiler plugin deliverable.
- `.ai/guidelines.md` QA table gives only `:contract-tests:jvmTest` for the library modules, with `./gradlew build`.
- ADR 0003 still says "The enum entries are added through compiler internals". No enum is created today. The new follow-up line covers choice parameters only.

# Open questions

- ADR 0003 cannot be changed after the merge. Should its follow-up also say that the choice enums are not built yet? I kept the one sentence the brief gives.
