# Run report: item 78, slot state change test

Verdict: DONE.

## What was done

- Base: `fb75ea90`. Branch: `test/78/state-change-in-slot`.
- Commit and last code commit: `5c9c638 test(producer): send a new screen when state in a slot changes`.
- New `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/SlotsTest.kt`.
- Ticked T072 in `specs/001-consumer-catalog-bridge/tasks.md`.

## Commands

`MIRROR` is the temporary init script described under "Downloads". All Gradle commands ran with `LANG=C.UTF-8 LC_ALL=C.UTF-8`.

| Command | Exit |
|---|---|
| `./gradlew -I MIRROR :producer:test --tests '*SlotsTest' --configuration-cache` | 0 |
| The same, with a temporary print of the second frame's pending flag | 0 |
| The same, with the break applied | 1 |
| `./gradlew -I MIRROR :producer:test :producer:detekt --configuration-cache` | 0 |
| `./gradlew -I MIRROR build -x functionalTest --continue --configuration-cache` | 1 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The full check ran 6m 45s. The one failure was `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache, when unpacked, then the error names the home and property". It is the known failure when running as root.

## Red output

The behaviour already exists, so the test passed on its first run. The red run comes from the break in the brief, at `FrameNumbering.kt:63`: `last.document == document` changed to `last.document.root.id == document.root.id`.

```
SlotsTest > given text in a slot reading state, when the state changes, then a new screen holds the new text() FAILED
    app.cash.turbine.TurbineAssertionError at SlotsTest.kt:42
app.cash.turbine.TurbineAssertionError: No value produced in 3s
```

The test failed while waiting for the fourth frame. The break was undone with the reverse edit, and `git status` showed no change in product code.

The second frame was still pending, so both reports of the brief stay in the test.

## Downloads

Gradle could not resolve dependencies at first. One run showed HTTP 429 from Maven Central, and others reported existing files as not found. The runs above used an init script kept outside the repository. It listed Google's public Maven Central mirror, `maven-central.storage-download.googleapis.com`, before the Gradle plugin portal for plugin and dependency resolution. No build file changed. The first successful run also used `--refresh-dependencies`.

## Skipped

- `functionalTest`, as the common rules say.
- Device checks. There is no device, and the change is test code only.

## Noticed and not changed

- The T073 line in `tasks.md` says consumer slot cases wait for T072 and T074. Only T072 is ticked now.

## Open questions

None.
