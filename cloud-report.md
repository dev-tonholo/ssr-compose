# Report: 79-nested-slot-consumer-test

Verdict: DONE. No device test ran.

## What was done

Added `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/SlotRenderingTest.kt`. It shows a whole desktop screen with a `Card` slot inside a `Section` slot and checks that the inner text is at left 20, top 42.

- Branch: `test/79/nested-slots-on-the-consumer`, from `fb75ea90`.
- One commit, also the last code commit: `test(consumer): draw a slot inside a slot at the producer's positions`.

## Commands

Gradle ran with `LANG` and `LC_ALL` set to `C.UTF-8`, and with `-I <mirror.init.gradle>` (see below).

| Command | Exit |
|---|---|
| `./gradlew :consumer:jvmTest --tests '*SlotRenderingTest' --configuration-cache` (first pass, run with `--refresh-dependencies`) | 0 |
| The same with break 1 | 1 |
| The same with break 2 | 1 |
| `./gradlew :consumer:jvmTest :consumer:detekt --configuration-cache` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only the known test below |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The one failure in the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". It fails because the run is root.

## Red output

The test covers behaviour that already works, so it passed on its first run. The red output comes from the two breaks. Both were undone and the tree was clean after each.

Break 1, `MeasuredTree.kt`, `component` lambda changed to `{ }`:

```
assertEquals(expected = EXPECTED_LEFT_PX to EXPECTED_TOP_PX, actual = position)
expected:<(20.0, 42.0)> but was:<null>
```

Break 2, `SlotContentBox.kt`, `place(x = 1, y = 0)`:

```
assertEquals(expected = EXPECTED_LEFT_PX to EXPECTED_TOP_PX, actual = position)
expected:<(20.0, 42.0)> but was:<(22.0, 42.0)>
```

## Skipped

Device tests. The machine has no device and the brief puts them out of scope.

## Noticed, not changed

- Downloads from `repo.maven.apache.org` failed at random on this machine. The same URL answered 200, 404 and 429. Gradle reported "Could not find" for artifacts that exist, and repeated retries did not get through.
- To get past it, an init script outside the repository pointed Maven Central at Google's public mirror, `maven-central.storage-download.googleapis.com`. No build file changed. Other cloud runs may need the same, or the common rules could name it.

## Open questions

- The brief gives slot sizes of 150 and 80, smaller than their components. The existing `withSlot` helper uses the component size, so the test builds `SlotContent` itself. Choice taken: follow the brief and leave the helpers unchanged.
