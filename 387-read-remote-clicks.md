Crew role: worker · Dispatched by: engineering-manager · Item: #387 (part 1 of T126)

# Goal and why

The producer sends no click today. So a tap on a server node can never reach the server. After this brief a `clickable` node is sent with `Click.Remote` and an action ID, and `producer` has internal functions that find the lambda of an action ID and run it in a snapshot. A later brief connects them to `Trigger`. #387 is what the priority of the project waits for.

# Size and reason

Medium, about 400 changed lines. One new read step, one new runner, their tests, and two old tests that expect no click.

# Skills

`build-and-verify`. `system-architecture` before you judge a boundary.

# Facts and decisions

Base: `main` at `fb75ea90`. Branch: `feat/387/read-remote-clicks`.

The document type, `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/Click.kt:11-24`:

```kotlin
public sealed interface Click {
    public data class Remote(val action: ActionId, val label: String? = null, val role: NodeRole? = null) : Click
    public data class Local(val switcher: Int, val variant: Int) : Click
}
```

- `ActionId` is `value class ActionId(val value: String)` (`core/.../message/ActionId.kt:12`). It is unique inside a session and means nothing outside it.
- `DocumentNode.Box` and `DocumentNode.Text` have `click: Click? = null` (`core/.../document/DocumentNode.kt:38` and `:60`). `Scroll` and `Component` have no click.
- The reader builds nodes in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScreenReader.kt`: `readBoxIn` ends with `documentValue { sent.copy(decoration = decorated?.decoration, semantics = semantics) }`, and `readTextIn` returns `readText(...)`.
- `isSent()` in the same file already keeps a node that has `SemanticsActions.OnClick`.
- The reader walks `SemanticsNode.children` of the unmerged tree and skips a node with `!node.layoutInfo.isPlaced`, with its whole subtree.
- `Role.toNodeRole()` is private in `reader/NodeSemanticsReading.kt:23`. Make it internal and use it.
- Semantics ids are unique in the whole process and stay the same while the node lives (`producer/src/test/.../testing/ReadScene.kt`, KDoc of `withoutIds`). So the action ID is `ActionId("c<semantics id>")`. No map and no counter is needed. A node that Compose replaces gets a new ID, and a late tap on the old one finds nothing. That is wanted.
- The reader's ids must not change between two reads of the same node. A changing ID would make every read a new document and the screen would be sent again and again.

Rules (decisions of this brief, follow them):

- A node gets a click when its config holds `SemanticsActions.OnClick` and does not hold `SemanticsProperties.Disabled`.
- `label` is the label of the `OnClick` action. `role` is `SemanticsProperties.Role` mapped with `toNodeRole()`. `NodeSemantics.role` stays as it is today, so a button has the role in both places.
- A scroll node that also has a click keeps sending no click, since `Scroll` has no field for it. Write it in your report. Do not refuse the screen.

`research.md:290-294` (R10a): "the producer runs a callback's lambda so that what it writes to the screen's state is kept only when it finishes. If it throws, those writes are thrown away, the screen is not recomposed, the session carries on". "Not checked: that a dropped snapshot leaves the live composition untouched in every case". Your tests check the first part.

A caller may only run an action it offered to the app. Ids are sequential numbers, so an app can guess the ID of a lambda it was never sent. The finder therefore takes the set of offered IDs.

# Files to change

All under `producer/src/`:

- add `main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ClickReading.kt`
- change `main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScreenReader.kt`
- change `main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/NodeSemanticsReading.kt`
- add `main/kotlin/dev/tonholo/ssrcompose/producer/internal/action/RemoteClicks.kt`
- add `test/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ClickReadingTest.kt`
- add `test/kotlin/dev/tonholo/ssrcompose/producer/internal/action/RemoteClicksTest.kt`
- change `test/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScreenReaderTest.kt` (the test at line 567, "with no click yet")
- change `test/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ExampleOneReaderTest.kt`
- change `test/kotlin/dev/tonholo/ssrcompose/producer/testing/ReadScene.kt` (`withoutIds`)

And the texts under "What could go stale".

# Exact text or example

`reader/ClickReading.kt`:

```kotlin
internal fun SemanticsNode.clickAction(): AccessibilityAction<() -> Boolean>?
internal fun actionIdOf(nodeId: Int): ActionId
internal fun SemanticsNode.readClick(): Click.Remote?
```

`action/RemoteClicks.kt`:

```kotlin
internal sealed interface ActionRun {
    data object Ran : ActionRun
    data class Failed(val cause: Throwable) : ActionRun
}

/** The lambda of [action], or null when it was not offered or no placed node holds it now. */
internal fun findRemoteClick(roots: List<SemanticsNode>, action: ActionId, offered: Set<ActionId>): (() -> Unit)?

/** Runs [call] so that its state writes are kept only when it finishes. */
internal fun runInSnapshot(call: () -> Unit): ActionRun
```

`runInSnapshot` works like this. It takes `Snapshot.takeMutableSnapshot()`, runs `runCatching { snapshot.enter { call() }; snapshot.apply().check() }`, and disposes the snapshot in a `finally`. A `CancellationException` is thrown again. Every other failure gives `Failed`. Do not write a `catch (Throwable)`: detekt refuses it and `@Suppress` is not allowed. A click that writes a state which something else wrote while it ran cannot be kept: `apply()` then gives a failure, `check()` throws it, and the result is `Failed`. Never run the lambda a second time, because it may have done more than write state. The walk in `findRemoteClick` must not recurse without a bound you can defend: use an explicit stack, as `componentSlots` does in `internal/session/Measurements.kt`.

A test finds and runs like this: `openTestScene(spec, content).use { scene -> scene.render(); val call = scene.read { roots -> findRemoteClick(roots, id, offered) }; ... }`. Call the lambda outside `scene.read`. After a run, call `Snapshot.sendApplyNotifications()` and `scene.render()` before you read again. `openTestScene` is in `testing/SceneSession.kt` and `readWithNoReports` in `testing/ReadScene.kt`.

`withoutIds` must also set the action of a `Click.Remote` on a `Box` or a `Text` to `ActionId("")`, so that whole documents can still be compared.

`ExampleOneReaderTest`: give the card `.clickable(onClickLabel = "Add one", role = Role.Button) {}`. Expect on the card `click = Click.Remote(action = ActionId(""), label = "Add one", role = NodeRole.Button)` and `semantics = NodeSemantics(role = NodeRole.Button)`. Rename the test to end with "then it gives example 1's nodes".

# Tests

| Test | Break that must make it fail |
|---|---|
| `given a clickable box with a label and a role, when read, then it has a remote click with both` | drop the click from `readBoxIn` (the break T126 names) |
| `given a clickable text, when read, then the text has a remote click` | drop the click from `readTextIn` |
| `given a disabled clickable box, when read, then it has no click` | ignore `Disabled` |
| `given two clickable boxes, when read, then their action ids differ` | use a constant ID |
| `given a clickable box, when state changes and it is read again, then its action id stays` | build the ID from a counter that rises per read |
| `given an offered click, when run, then the screen reads the new state` | do not call `apply()` |
| `given a lambda that writes state and throws, when run, then the state and the document stay` | run `call()` with no snapshot |
| `given a state that is written elsewhere while the click runs, when the click ends, then the run fails and names it` | leave out the `.check()` after `apply()` |
| `given a lambda that changes, when the click is run, then the newest lambda runs` | keep the lambda found before the recomposition |
| `given an action that was not offered, when looked up, then nothing is found` | ignore `offered` |
| `given a click whose node left the screen, when looked up, then nothing is found` | find a node that is no longer placed, or keep a map of past lambdas |

For the last two rows of the recomposition kind, look the click up after the recomposition. If one break cannot be written for your implementation (for example because you keep no map), say so in the report and break the nearest line.

# Commands

From the repository root, after the two exports of `common.md`:

```
./gradlew :producer:test
./gradlew :producer:detekt
./gradlew build -x functionalTest --continue --configuration-cache
python3 .ai/scripts/check-links.py
python3 .ai/scripts/sync-agents.py --check
```

# Done

- Two commits, each green alone:
  1. `feat(producer): send the click of a clickable node as a remote click` (reader, old tests, texts)
  2. `feat(producer): run a remote click in a snapshot` (runner and its tests)
- Each test of the table was red first and fails under its break.
- The full check passes, except the one test `common.md` names.

# What could go stale

- `specs/001-consumer-catalog-bridge/contracts/producer-api.md`, the "Supported:" bullet: replace "The click of a `clickable` is not sent yet (T126)." with "A `clickable` that is enabled is sent as a remote click. A tap on it does nothing yet (T067, T068). A click on a node that also scrolls is not sent."
- `contracts/messages.md:61`: change "Not built yet (T126, T127): the producer sends no click and no switcher" so that it says the producer sends remote clicks, no local click and no switcher, and that a tap still does nothing.
- `contracts/messages.md:80`: change "Not built yet (T067): the producer assigns no action ID today." to "The producer assigns an action ID to each remote click on a server node. App component callbacks get none yet (T067)."
- `research.md` R10a, "Not checked": say that a test now checks that a failed run leaves the state and the document as they were.
- Do not tick T126 in `tasks.md`.
- Search `clickable` in `producer/src/test` and `contract-tests/src` for other expected documents.

# Out of scope

`LiveScreen.kt`, `ScreenOpening.kt` and `ProducerLimits.kt` (#486 is changing them), everything under `consumer/`, `Conversation.kt`, `Trigger` handling, events, component callbacks, `Click.Local`.

# When stuck

If the `OnClick` action of `clickable` does not run the lambda when called from the test, stop after the first commit and report what you saw. If a fact does not fit, take the choice that changes less and write the question in the report.

# Report

As `common.md` says. Report branch: `crew/report-387-read-remote-clicks`.
