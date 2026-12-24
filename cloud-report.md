# Run report: #116 (T107)

Verdict: done. Six ADRs (0003 to 0008), six index rows and the links from R15.

Branch `docs/116/catalog-adrs`, last code commit `5cebae0` (`docs(adr): record the catalog and bridge decisions`), base `fb75ea90`.

## Commands

| Command | Exit |
|---|---|
| `python3 .ai/scripts/check-links.py` (313 links, 0 broken) | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

No tests and no Gradle build. The brief asks for documents only.

## Choices

- ADR 0003 is dated 2026-11-18, because it records the owner's decision of that day. The others are dated 2026-11-15.
- The sources state no cost for fetching during a build. ADR 0006 says the cost is a reading.

## Contradictions between sources and code

- R6 and the build tooling contract describe `ssrCatalogSync`. In `gradle-plugin` it is a stand-in that only logs a line. ADR 0006 says so.
- The catalog part, bundle and check steps of R4 are not built (T045, T047). ADR 0004 says so.
- The R11 table lists `consumer` as Android only and has no `core-testing` or `producer-text-layoutlib`. ADR 0007 follows the code.

## Noticed and not changed

- `docs/adr/README.md` still says `<project>` in its first paragraph.
