CHANGES REQUESTED

# Review of 387-read-remote-clicks

Head `dd0199e9`, base `fb75ea90`, two commits. One medium finding. Everything else is minor.

## Findings

### 1. Medium: with two clickables on one node, the producer runs the wrong lambda

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ClickReading.kt:14-15`

Case: a server component adds its own click to the modifier it was given.

```kotlin
fun Card(modifier: Modifier) { Box(modifier.clickable { own() }.size(40.dp)) }
Card(Modifier.clickable { callers() })
```

Both modifiers are on one layout node. The merged semantics config keeps the outer `OnClick`. A tap hits the inner one first.

Proof, with real pointer events in an `ImageComposeScene` and then with the reader and `findRemoteClick`:

| Content | A tap in plain Compose runs | The producer sends and runs |
|---|---|---|
| the card above | `own` | `callers` |
| `clickable { outer }.padding(10.dp).clickable { inner }` | centre `inner`, ring `outer` | `outer` for the whole box |
| the same with the inner one disabled | centre nothing, ring `outer` | no click |
| the same with the outer one disabled | centre `inner`, ring nothing | no click |

The last two follow because one `Disabled` in the merged config removes the click of both.

Nothing reaches the server yet, so no user is hurt today. The part that connects `Trigger` would run the wrong server code.

Suggested fix: the reader already reads the inspected modifiers of a node. When a node has more than one click modifier, either refuse the screen, as `SeveralScrolls` does, or send the click of the innermost one and run that lambda. If neither is wanted now, send no click for such a node and say so in `docs/limitations.md`. Add a test for the card case.

### 2. Minor: the tap area differs from plain Compose when padding separates the click from the background

`ScreenReader.kt:275-284`

A box has one rectangle, and the decoration decides it. The click is now attached to it.

| Content | Plain tap area | Sent box with the click |
|---|---|---|
| `clickable {}.padding(16.dp).background(Red).size(20.dp)` | 52 x 52 dp | 20 x 20 dp at (16, 16) |
| `background(Red).padding(16.dp).clickable {}.size(20.dp)` | 20 x 20 dp | 52 x 52 dp |

The format cannot say both. Suggested fix: one line in `docs/limitations.md` (documentation rule 8).

### 3. Minor: work that a click starts in a coroutine is not undone

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/action/RemoteClicks.kt:22`

A lambda wrote `a`, launched on the screen's `rememberCoroutineScope`, and threw. The run was `Failed` and `a` stayed 0. The coroutine went on and its write after `delay` was kept (`b` was 7). The KDoc and `research.md` R10a speak only of state and of things outside snapshot state. This is a limit, not a bug in the runner. Say it where `Trigger` is connected (T067).

### 4. Minor: the KDoc of `ActionId` is now too narrow

`core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/ActionId.kt:7` says it names one callback of one placed component. It now also names a click on a server node. The worker noticed it and left it.

### 5. Nits

- `ClickReading.kt:19` calls `ActionId(...)` without the argument name (code style rule 4). The brief wrote it that way.
- No test fails when `snapshot.dispose()` is removed (`RemoteClicks.kt:36`). The code is right.

## Noticed, not from this change

`BasicText(modifier = Modifier.clickable {}.padding(16.dp))` is sent as a text at (0, 0), 40.5 x 51 dp, so the device draws it without its padding. The base gives the same box. It is worth an issue, since such a text is now tappable too.

## The points to look at first

1. The app is not trusted. An ID outside `offered` finds nothing, and the check is before the walk. A node that is not placed is skipped with its subtree. Semantics ids are unique in the process, so an ID of another screen or session cannot match a node here, and the caller's `offered` set stops it first. A long or non-numeric text is only compared. No function collects `offered` from a document yet; the next part must build it from the latest one.
2. Same screen, same bytes. Two reads of one scene gave the same encoded `Screen`. After a recomposition that changed one text, only that text differed.
3. A click that throws. Two writes and a throw left both states. A write that clashed gave `Failed` with `SnapshotApplyConflictException`. `CancellationException` went on. `StackOverflowError` gave `Failed` with the state unchanged, as the brief asks. The snapshot is disposed in a `finally`. For a coroutine of the screen's own, see finding 3.
4. Which click. Disabled: none. Inside a scroll: each row has its own, and its own lambda runs. `mergeDescendants` on a parent: the child's click is sent. Two nested nodes: each has its own, correct. Two modifiers on one node: finding 1. `toggleable` and `selectable` are sent with their roles.
5. Time to read 1,000 clickable rows, median of 300 reads, two runs each, base then head: 2.3 and 3.6 ms, 2.9 and 3.5 ms. The rows with no click moved as much (2.2 to 3.8 ms), so I see no difference above the noise. The JSON of the clickable screen grew from 291,051 to 349,515 bytes, about 58 bytes a row.
6. No clickable, no change. A screen with a background, a border, padding, texts, semantics and a scroll read the same on base and head. The existing reader tests pass.

## The checks of the task

1. Each line of the item brief is done, or the worker's report says why not. The extra files (`ActionRun.kt`, `docs/limitations.md`, the R20 design sentence) are explained and are reasonable. Nothing under "Out of scope" changed.
2. Callers: `readClick` is used by `readBoxIn` and `readTextIn`; `clickAction` also by `findRemoteClick`, which has no production caller yet.
3. Probes were throwaway test files, all removed. `:producer:test --tests` for each exit 0.
4. Each break of the brief's table fails its test. All undone.

| Break | Exit | The named test failed |
|---|---|---|
| no click in `readBoxIn` | 1 | yes |
| no click in `readTextIn` | 1 | yes |
| ignore `Disabled` | 1 | yes, and the disabled after offered test |
| constant ID | 1 | yes |
| ID from a rising counter | 1 | yes |
| no `apply()` | 1 | yes |
| `call()` with no snapshot | 1 | yes |
| no `.check()` | 1 | yes |
| keep the first lambda found | 1 | yes |
| ignore `offered` | 1 | yes |
| walk unplaced nodes | 1 | yes |
| no rethrow of `CancellationException` | 1 | yes |
| no `dispose()` | 0 | no test, see the nits |

The newest lambda test uses `semantics { onClick }` for the reason the worker gives.

5. `b55bbfd6` alone: `:producer:test :producer:detekt` exit 0. `dd0199e9`: covered by the full check.
6. One line commit messages, no trailer. No `!!`, wildcard import, `java.util.concurrent`, `synchronized`, em dash or long line in the added lines.
7. `messages.md`, `producer-api.md`, `research.md` and the R20 sentence match the code, apart from findings 2 and 4. `tasks.md` is unchanged, as asked.

## Commands on `dd0199e9`

| Command | Exit |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The only failed test is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which fails because the machine runs as root. `producer:test` ran 814 tests and `contract-tests:jvmTest` 25, with no failure.

Gradle used `-I` with an init script outside the repository that adds the Google mirror of Maven Central.

## Skipped

No phone or emulator. Nothing on a device changes yet.
