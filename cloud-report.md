UNFINISHED

# Review of three deliveries of texts (base fb75ea90)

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

### Checks

1. Item brief: six files with the asked numbers, titles, statuses and dates, six index rows in number order. The R15 links (`research.md:385-390`) are the brief's "what could go stale". Nothing else changed.
2. What the change makes wrong: nothing found. No other text lists the ADR numbers 0003 to 0008.
3. Statements against code: checked `-Xcompiler-plugin-order` (`gradle-plugin/.../SsrComposePlugin.kt:61`, `PluginOrder.kt:9`), internal bridges (`BridgeDeclarationGenerator.kt:51`), named components only (`NamedBridgeComponents.kt`), the sync stand-in (`SyncHook.kt`), module list (`settings.gradle.kts:23-32`), no `catalog-model` in `core`, `consumer` or `producer` (their `build.gradle.kts`), consumer targets (`consumer/build.gradle.kts:14,19`), refusal and guard (`Admission.kt`, `ScreenRegistry.kt`, `ComponentGuard.kt:14`, `Conversation.kt`). The rest holds.
4. New tests: none.
5. Commits: one, `docs(adr): record the catalog and bridge decisions`, owner as author and committer. Docs only, so no module build.
6. Writing rules: no em dash, no bold label, no line wrapped by hand.
7. Links: `python3 .ai/scripts/check-links.py` exit 0 (313 links, 0 broken). `python3 .ai/scripts/sync-agents.py --check` exit 0. The 11 `#anchor` links of the six ADRs resolve (checked with a throwaway script).

No command in these texts to run. The full check was not run, as the run brief says.
