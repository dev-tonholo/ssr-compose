# Run report: #115 (T106)

Verdict: done. `docs/editor-setup.md` has the setting, the known behaviour, the check list and what is not checked, and `README.md` links to it next to "Limitations".

Branch `docs/115/editor-setup`, last code commit `bd3b5a2` (`docs: describe the editor setup`), base `fb75ea90`.

## Commands

| Command | Exit |
|---|---|
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only the known `LayoutlibRuntimeUnpackTest` failure |

The Gradle run used a local init script, kept outside the repository, that reads Maven Central through Google's public mirror, since Maven Central rate limited the machine (HTTP 429).

## Skipped

- Every IDE check, since there is no IDE. The page says which checks wait for the owner.
- No tests, as the brief says.

## Noticed

- The registry key has the same name everywhere in the repository.
