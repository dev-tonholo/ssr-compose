Crew role: worker · Dispatched by: engineering-manager · Item: #116 (T107)

# Goal and why

`research.md` R15 lists decisions that become ADRs. Six of them have no record yet. T107 names them.

# Size and reason

Small to medium. Six documents, from decisions already taken.

# Skills

`system-architecture`.

# Facts and decisions

Base `main` at `fb75ea90`. Branch `docs/116/catalog-adrs`. Template `docs/adr/0000-template.md`: title `# NNNN. Short title`, then `Status`, `Date`, `Modules`, and the sections Context, Options (at least two, each with its cost), Decision, Consequences (Good, Bad, Follow-up). Numbers 0003 to 0008 are free. Status is `Accepted`. Date: 2026-11-15, the date of the design revision (`tasks.md:404`), unless the text you record names a later date for that decision.

All line numbers are of `specs/001-consumer-catalog-bridge/research.md`.

| File in `docs/adr/` | Source | Decision, in short | Turned down |
|---|---|---|---|
| `0003-compiler-created-bridge-per-catalog.md` | R1 line 11, R2 line 38, R9 line 249 | The compiler plugin creates one bridge for each held catalog, in the package the server developer names, reading the catalog's index. Its IR step runs before the Compose compiler; the Gradle plugin passes `-Xcompiler-plugin-order` and a guard stops the build. Created functions are internal to the module (owner, 2026-11-18), and only the names the module uses are created. | a source generator that writes Kotlin; one bridge from one chosen catalog |
| `0004-catalog-bundle-with-parts-and-manifest.md` | R4 line 56 | One fragment for each source file, one part for each module, one manifest for each catalog with each part's fingerprint. | the compiler writes the whole catalog; one file for the whole app |
| `0005-build-tool-plugins-over-shared-tooling.md` | R5 line 66, lines 74 to 86 | Two thin build-tool plugins, Gradle and Kotlin toolchain, over `tooling`. The toolchain plugin is not built (T101) and has an open risk. | read `design/R5-build-tool-plugins.md` |
| `0006-catalogs-fetched-at-sync-and-pinned.md` | R6 line 88 | `ssrCatalogSync` fetches, checks and saves in `ssr/catalogs/<version>/` and pins the manifest's SHA-256 in a lock file. Builds read saved copies only. `https` and file paths only by default; 16 MiB cap for each file. | fetching during a build: take its cost from the text, and say it is your reading |
| `0007-module-layout-and-targets.md` | R11 line 300, R17 line 459 | `catalog-model` is a JVM library for build time only; `core`, `consumer` and `producer` never depend on it. | catalog code in `core` |
| `0008-screens-per-catalog-version.md` | R10 line 265 | Screens are registered for each catalog version; a version with no screens is refused; each placed component carries its bridge's version and a mismatch is not sent. | one bridge and automatic adaptation; a run time `has` check (owner, 2026-11-15) |

Newer facts that win over R11's table (line 302), for 0007: `settings.gradle.kts:23-32` has `core`, `core-testing`, `catalog-model`, `consumer`, `producer`, `producer-text-layoutlib`, `compiler-plugin`, `tooling`, `gradle-plugin`, `contract-tests`. `consumer` targets Android and JVM desktop (ADR 0036). `toolchain-plugin` does not exist yet. The producer renders screens with Compose UI (ADR 0015).

# Files to change

The six files above, and six rows in the index of `docs/adr/README.md`, in number order.

# Tests

None.

# Exact text or example

Title of 0008: `# 0008. Screens are registered per catalog version`. Row: `| [0008](0008-screens-per-catalog-version.md) | Screens are registered per catalog version | Accepted |`.

# Commands

- `python3 .ai/scripts/check-links.py`
- `python3 .ai/scripts/sync-agents.py --check`

# Done

Both pass. Each ADR says only what the sources or the code say. Claim no experiment you did not read.

One commit: `docs(adr): record the catalog and bridge decisions`.

# What could go stale

`research.md:383-391` (R15) may link to the new files. Add those links in the same commit.

# Out of scope

Editing accepted ADRs, `research.md` R11, `tasks.md`.

# When stuck

If a source contradicts the code, write the ADR as the code is and report both.

# Report

Verdict, commit, commands with exit codes, contradictions found.
