# Run report: #91 (T084) guard after a state change

## Result

The test is in and passes. Both breaks make it fail. No production code changed.

- Branch: `test/91/guard-after-state-change`, from `fb75ea90`.
- Last code commit: `8c0b5f9`, `test(producer): stop a screen that places another catalog's component later`.
- `main` moved past `fb75ea90` before the run. The branch was not rebased.

## Differences from the brief

- The test is in a new file, `ProducerSessionCatalogTest.kt`, in the same folder. Added to `ProducerSessionScreenTest.kt`, detekt failed with `ProducerSessionScreenTest.kt:86:7 Class ProducerSessionScreenTest is too large [LargeClass]` (exit 1). `@Suppress` is not allowed, and a new file moves no existing test.
- The new file has its own private `COMPONENT` and `OTHER_CATALOG`, because those in the old file are private.

## Commands

All Gradle commands used an extra `-I <temporary init script>`, see "Machine trouble".

| Command | Exit |
|---|---|
| `./gradlew :producer:test --tests "*ProducerSessionScreenTest" --tests "*ProducerSessionCatalogTest"` (final code) | 0 |
| same, with break A | 1 |
| same, with break B | 1 |
| `./gradlew detekt` (final code) | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `8c0b5f9` | 1, only the ignored test below |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The one failure of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which fails because the run is root.

## Red output

The test covers code that already exists, so its red runs are the two breaks. Each was undone and the production files matched the originals.

Break A, the `OtherCatalog` branch of `Conversation.handleFrame` does nothing. The reply assertion failed:

```
ProducerSessionCatalogTest > given a shown screen, when state places another catalog's component, then it stops and is disposed() FAILED
    app.cash.turbine.TurbineAssertionError: No value produced in 3s
    at ProducerSessionCatalogTest.kt:40  val reply = client.awaitReply()
25 tests completed, 2 failed
```

The other failure was the existing test for another catalog's component at open.

Break B, `screen.close()` removed from `Conversation.reject` and `transformWhile` in `OpenedScreen` ending in `true`. The disposal wait timed out:

```
ProducerSessionCatalogTest > given a shown screen, when state places another catalog's component, then it stops and is disposed() FAILED
    kotlinx.coroutines.TimeoutCancellationException: Timed out waiting for 5000 ms
    at ProducerSessionCatalogTest.kt:54  disposed.awaitCompleted()
25 tests completed, 5 failed
```

The other four failures were existing tests in `ProducerSessionScreenTest`.

## Machine trouble

Dependency downloads from the default repositories failed for a while with "Could not find" on files that exist, and Gradle cached the misses. A temporary init script outside the repository pointed Maven Central at Google's mirror, `maven-central.storage-download.googleapis.com`. The first passing run also used `--refresh-dependencies`. Nothing about this is in the repository.

## Skipped

Device and emulator checks, because the machine has none.

## Noticed and not changed

`ProducerSessionScreenTest` is close to the `LargeClass` limit, so the next test added there will hit it too.

## Open questions

- T084 in `tasks.md` still lists `ProducerSessionScreenTest.kt` and not the new file. Choice taken: only tick it and remove "Still open", as the brief says.
