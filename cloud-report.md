# Run report: 80 slot contract test (T074)

Verdict: DONE.

## What was done

- One commit: `9a7e0d94600ea6ea854dc8b43721d9e6de381e15` `test(contract-tests): show two levels of slots as the server nested them`.
- Branch `test/80/two-level-slot-contract`, from `fb75ea90`. Its last code commit is `9a7e0d94`.
- New `SlotContractTest.kt` and the tick of T074.
- The padded Columns are not nodes of the document. Each slot has exactly two nodes.

## Commands

The plain Gradle runs could not download dependencies (see below). The passing runs added `-I <mirror init script>`.

| Command | Exit |
|---|---|
| `./gradlew :contract-tests:jvmTest --tests '*SlotContractTest' --configuration-cache` (no mirror, several tries) | 1, dependency download |
| same command with `--refresh-dependencies` and the mirror | 0 |
| same command with the mirror, break 1 | 1, expected |
| same command with the mirror, break 2 (twice) | 1, expected |
| `./gradlew :contract-tests:jvmTest :contract-tests:detekt --configuration-cache` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1 |

The full check ran 62 tests in `:producer-text-layoutlib:test` with one failure: `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". It is the failure the common rules allow for a root user. No other task failed.

## Red output

The product code already existed, so the test passed on its first run. The breaks are the red evidence. Both were undone by the reverse edit.

Break 1, `SlotLayout.kt`, `place(x = 0, y = 1)`:

```
java.lang.AssertionError: Outer text
assertEquals(expected = y, actual = node.y, message = text)
expected:<0.0> but was:<0.2>
```

(1 px is 0.2 dp at the test density of 5.)

Break 2, `ScreenReader.kt`, `nodes = slotNodes.filterNot { it is DocumentNode.Component }`:

```
kotlinx.coroutines.test.UncompletedCoroutinesError: After waiting for 1m, the test body did not run to completion
```

No assertion is reached, because the screen is never shown. The last pending document was revision 3. It holds one component, `Section` (id 4, x 16, y 16, 379.4 by 200, `measured = true`). Its `content` slot holds only the text "Outer text" at x 8, y 0. `Card` is missing, so the app can never measure it. The document was captured with a temporary print that was removed before the commit.

## Dependency downloads

`repo.maven.apache.org` answered `429 Too Many Requests` to this machine. Gradle then kept reporting some artifacts as not found. The runs used an init script outside the repository that resolves Maven Central through `https://maven-central.storage-download.googleapis.com/maven2/`, Google's public mirror. No build file was changed.

## Skipped

- Device and emulator checks: none available. The change is test code only.

## Noticed and not changed

- A nesting defect like break 2 shows up as a timeout with no detail, not as a readable assertion.

## Open questions

- None.
