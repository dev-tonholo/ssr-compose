UNFINISHED

# Second look at #82 (82-recheck-review)

Head `461c9d98`, base `b4d22e86a`.

## Full check on the head, so far

- `./gradlew build --continue --configuration-cache` exit 1. One failure: `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (root run). The 62 functional tests pass.
- `./gradlew -p build-logic test` exit 0.
- `python3 .ai/scripts/check-links.py` exit 0.
- `python3 .ai/scripts/sync-agents.py --check` exit 0.

The breaks and the per commit runs are still to do.
