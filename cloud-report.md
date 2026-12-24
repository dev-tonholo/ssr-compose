CHANGES REQUESTED

# Review of three deliveries of texts (base fb75ea90)

All three rows need changes. Row 1 has four medium findings, row 2 has one, row 3 has two. `main` has moved to 725bf09 since the base; the review is of the heads named below.

## Row 1: 116-catalog-adrs, `docs/116/catalog-adrs` at 5cebae0

Verdict: CHANGES REQUESTED

An accepted ADR is not rewritten (`docs/adr/README.md`, Rules), so a wrong sentence has to be fixed before the merge.

### Findings

1. Medium. `docs/adr/0006-catalogs-fetched-at-sync-and-pinned.md:26`. The follow-up names T045 and T047 for the sync. T045 is the part, bundle, check and dump steps (`specs/001-consumer-catalog-bridge/tasks.md:194`). The sync and the lock file are T046 (`tasks.md:195`). A reader who follows T045 finds nothing about the sync. Fix: `(T046, T047)`.
2. Medium. `docs/adr/0008-screens-per-catalog-version.md:27`. "The spec and the user documentation state this cost." The user documentation does not. `grep -rniE "repeat|two versions|each catalog version|per catalog version|versioned screen" docs/*.md README.md` finds nothing about it. Only `spec.md:391` states it, and it says the documentation will. The sentence reads as done, so nobody will write it. Fix: "The spec states this cost. The user documentation does not yet."
3. Medium. `docs/adr/0005-build-tool-plugins-over-shared-tooling.md:13`. "two libraries beyond the constitution's four deliverables (`tooling` and `catalog-model`)". The constitution says both are part of the compiler plugin deliverable (`.specify/memory/constitution.md`, II: "one shared tooling library. They count as part of the compiler plugin deliverable", and "`catalog-model`, part of the compiler plugin deliverable"). The sentence comes from `design/R5-build-tool-plugins.md:34`, which is stale. The worker did not report the contradiction. Fix: "two more artifacts (`tooling` and `catalog-model`), part of the compiler plugin deliverable".
4. Minor. `docs/adr/0005-...md:23`. "Good: both build tools share one implementation of the catalog steps." Not true today. There is one build-tool plugin, and of the catalog steps only the index step is built (`tooling/.../CatalogIndexStep.kt`, `tasks.md:197`). Line 24 says the toolchain plugin is not built. Fix: "will share".
5. Minor. `docs/adr/0004-...md:23`. "Each module's part can be cached on its own." The part step is not built, and `research.md` / `design/R4-fragments-and-manifest.md` list the build cache for the part and bundle steps as not checked (T114). Fix: say it is not checked.
6. Minor. `docs/adr/0008-...md:21`. "tells the observer". The producer has no observer. It emits `ProducerEvent.ComponentFromOtherCatalog` on `Producer.events` (`producer/.../Producer.kt:30`, `internal/session/Conversation.kt`, `handleFrame`; ADR 0034). The word comes from `research.md` R10. Fix: "reports a `ProducerEvent`".
7. Nit. `docs/adr/0006-...md:18-20` states the sync in the present tense ("fetches", "saves", "Only `https` addresses..."). None of it exists for catalogs. Line 26 says so, which is enough for a decision record.
8. Nit. `docs/adr/0006-...md:25`. "The sync on IDE import" appears here for the first time. The Decision never says that the sync runs on IDE import (`gradle-plugin/.../SyncHook.kt:wireIdeaAfterSync`).
9. Nit. `docs/adr/0007-...md:4` is dated 2026-11-15 but records the desktop target of ADR 0036, dated 2026-12-07.

10. Medium, found while reviewing row 3. `docs/adr/0003-compiler-created-bridge-per-catalog.md:25-26` (and line 21). It reads as if choice parameters and enums work: "a wrong component name, parameter or choice fails to compile at the caller's line" and "The enum entries are added through compiler internals". The plugin creates no enum today, and a component with a choice parameter is a compile error (`compiler-plugin/.../producer/BridgeParameterMapping.kt:13-22`, `BridgeComponent.kt:16-22`, `BridgeCatalogRefusalTest.kt` `REFUSED_PARAMETERS`; `tasks.md`, T048: "Still open: value, choice (per-module enums) and list parameters"). The ADR has no follow-up that says so. Fix: add to the follow-up that choice, list and most value parameters are not built yet (T048).

### Checks

1. Item brief: six files with the asked numbers, titles, statuses and dates, six index rows in number order. The R15 links (`research.md:385-390`) are the brief's "what could go stale". Nothing else changed.
2. What the change makes wrong: nothing found. No other text lists the ADR numbers 0003 to 0008.
3. Statements against code: checked `-Xcompiler-plugin-order` (`gradle-plugin/.../SsrComposePlugin.kt:61`, `PluginOrder.kt:9`), internal bridges (`BridgeDeclarationGenerator.kt:51`), named components only (`NamedBridgeComponents.kt`), the sync stand-in (`SyncHook.kt`), module list (`settings.gradle.kts:23-32`), no `catalog-model` in `core`, `consumer` or `producer` (their `build.gradle.kts`), consumer targets (`consumer/build.gradle.kts:14,19`), refusal and guard (`Admission.kt`, `ScreenRegistry.kt`, `ComponentGuard.kt:14`, `Conversation.kt`). See the findings for what does not hold.
4. New tests: none.
5. Commits: one, `docs(adr): record the catalog and bridge decisions`, owner as author and committer. Docs only, so no module build.
6. Writing rules: no em dash, no bold label, no line wrapped by hand.
7. Links: `python3 .ai/scripts/check-links.py` exit 0 (313 links, 0 broken). `python3 .ai/scripts/sync-agents.py --check` exit 0. The 11 `#anchor` links of the six ADRs resolve (checked with a throwaway script).

No command in these texts to run. The full check was not run, as the run brief says.

## Row 2: 118-agent-files, `docs/118/registry-and-build-skill` at bb47abd

Verdict: CHANGES REQUESTED

### Findings

1. Medium. `.ai/registry.md:14,20` and `.ai/skills/build-and-verify/SKILL.md`, step 2. The Android host tests are left out. `./gradlew :contract-tests:jvmTest :consumer:jvmTest --dry-run` lists no `testAndroidHostTest`, yet `contract-tests/src/androidHostTest` has 9 test files and `consumer/src/androidHostTest` has 7. A worker who changes one of them runs the command of the row, sees green and never ran the change. `.ai/rules/testing.md` (table, "Contract tests") and `.ai/guidelines.md` name `:contract-tests:testAndroidHostTest`, so the files already disagree. Fix: add `./gradlew :contract-tests:testAndroidHostTest` and `:consumer:testAndroidHostTest` to the two rows, and one step for host tests (`core` and `core-testing` have the task too). Both commands exit 0 on this head.
2. Minor. `.ai/registry.md:26`. The Build area gives `./gradlew build` for `build-logic`. That does not run the tests of `build-logic` (`build --dry-run` lists none). CI runs `./gradlew -p build-logic test` (`.github/workflows/pull_request.yml:181`), which exits 0 here. Fix: add it.
3. Minor. `./gradlew :producer:test` leaves out `skikoRegisteredTest`, `brokenPackagedFontsTest` and `loadHarnessTest`, which `check` runs (`producer/build.gradle.kts`, `aloneInItsJvmTestClasses` and `tasks.check`). Step 1 calls it the fast loop, so say that `./gradlew :producer:check` runs all.
4. Minor. `.ai/registry.md:14`. `:consumer:connectedAndroidDeviceTest` has no `ANDROID_SERIAL=<serial>`. Step 6 of the skill and the PoC rows have it. Without it the tests run on every attached device, the owner's phone included.
5. Nit. "Verify" repeats step 3, and it differs from "the full check of the crew" in step 4. A reader cannot tell which one to run before the report.
6. Nit. The module commands now live in the registry, the skill, the table of `testing.md` and `guidelines.md`. Finding 1 is where they already differ. `testing.md` is for part 2 of the item.

### Checks

1. Item brief: both files name the ten modules, `poc/` rows and steps are under their own heading. Nothing else changed.
2. What the change makes wrong: the `Security`, `Architecture`, `Specs` and `Docs` rows moved to the root area table, which is right. Nothing else found.
3. Statements against code: module list matches `settings.gradle.kts:23-32`. Both common failures were reproduced: the root one in the full build, and `LANG=POSIX LC_ALL=POSIX ./gradlew --no-daemon :compiler-plugin:test --tests '*BridgeLimitsTest' --rerun` exits 1 with `NoClassDefFoundError`.
4. New tests: none.
5. Commits: one, `docs: list the library modules in the agent build files`, owner as author and committer.
6. Writing rules: no em dash, no bold label, no line wrapped by hand in the new text.
7. `check-links.py` exit 0 (358 links), `sync-agents.py --check` exit 0.

### Commands of the texts, on bb47abd

Gradle ran with an init script outside the repository that reads Maven Central through the Google mirror, also in the TestKit home. Without it every command failed on downloads.

| Command | Exit |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only the known `LayoutlibRuntimeUnpackTest` |
| `./gradlew build --continue` | 1, only the known failure. `./gradlew build` as written first ran before the TestKit home had the mirror |
| `./gradlew :<module>:test` for `catalog-model`, `producer`, `compiler-plugin`, `tooling`, `gradle-plugin` | 0 |
| `./gradlew :producer-text-layoutlib:test` | 1, only the known failure |
| `./gradlew :<module>:jvmTest` for `core`, `core-testing`, `consumer`, `contract-tests` | 0 |
| `./gradlew :consumer:compileAndroidDeviceTest` | 0 |
| `./gradlew :gradle-plugin:functionalTest` | 0 |
| `./gradlew help --task` for `:producer:scaleTest`, `:producer:loadTest`, `:consumer:connectedAndroidDeviceTest` | 0 |
| `./poc/gradlew -p poc build detekt`, `:server:test`, `:protocol:test`, `:app:testDebugUnitTest`, `:app:assembleDebug` | 0 |
| `./poc/gradlew -p poc :server:run`, then `kill $(lsof -ti tcp:8787 -sTCP:LISTEN)` | listened, stopped |
| README "Run the sample": publish, server `run`, `assembleShowcaseDebug` | 0, listened on 8788, 0 |

Not run: `scaleTest` and `loadTest` themselves (as the item brief allows), and every step that needs a device, `adb` or the `android` CLI.

## Row 3: 115-editor-setup, `docs/115/editor-setup` at bd3b5a2

Verdict: CHANGES REQUESTED

### Findings

1. Medium. `docs/editor-setup.md:3` and `:22`. "The compiler plugin creates the bridge functions and choice enums of a catalog" and "The choice enums, which the plugin creates with a workaround". The plugin creates no enum today. `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/producer/BridgeParameterMapping.kt:13-22` turns down a choice parameter, `BridgeComponent.kt:16-22` has no such kind, and `tasks.md` (T048) says "Still open: value, choice (per-module enums) and list parameters". A reader declares a component with a choice and gets a compile error. Fix: say the choice enums are not built yet (#52), in the first line, under "What is not checked" and before check list items 1 and 3.
2. Medium. `docs/editor-setup.md:27`. "for a sample that uses a created bridge (#52)". Issue #52 is T048, the bridge creation for value, choice and list parameters. It is not a sample. The sample server task, T057 (#61), uses a hand-written bridge. The first sample task that declares a bridge package is T069 (#74). The owner who follows #52 would think the check can start when it closes. The item brief gave "(#51, #52)", and the report does not question it. Fix: the list waits for the catalog tasks (#51), the choice enums (#52) and a sample that uses a created bridge (#74).
3. Minor. `docs/editor-setup.md:30`. "A new catalog component is seen after `ssrCatalogSync` and a Gradle sync." The plugin creates only the components that the code names (`NamedBridgeComponents.kt`), so a new component that no code names is not seen. Fix: "A new catalog component that the code names resolves after ...".
4. Nit. `docs/editor-setup.md:7,23`. A reader is not told how to open the IDE registry, or how to load the plugin again.
5. Nit. "Known behaviour" repeats R16. It will need a second edit when T119 (#182) changes the first point.

### Checks

1. Item brief: the setting, the known behaviour, the check list and what is not checked are there, and `README.md` links the page after "Limitations". `docs/limitations.md` is unchanged, as asked.
2. What the change makes wrong: nothing. `contracts/build-tooling.md:179` and `research.md` R13 say the same about the setting.
3. Statements against code and record: the registry key is spelled the same everywhere, and the five points of "Known behaviour" match R16. The owner's IDE results cannot be checked here.
4. New tests: none.
5. Commits: one, `docs: describe the editor setup`, owner as author and committer.
6. Writing rules: no em dash, no bold label, no line wrapped by hand.
7. `python3 .ai/scripts/check-links.py` exit 0 (292 links), `python3 .ai/scripts/sync-agents.py --check` exit 0. The `#anchor` links resolve.

Could not follow: the setting and the check list need an IDE. `ssrCatalogSync` is a stand-in today (`gradle-plugin/.../SyncHook.kt`), and the page says the list waits for the catalog tasks.
