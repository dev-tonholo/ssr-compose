Crew role: worker · Dispatched by: engineering-manager · Item: #387 (part 2 of T126, consumer drawing)

# Goal and why

The consumer draws a server node with a `Click.Remote` as if it had no click. After this brief the node can be tapped, has the label and the role for accessibility, and reports the action ID to one composition local. A later brief provides that local from the session and sends `Trigger`. #387 is what the priority of the project waits for.

# Size and reason

Small, about 180 changed lines, most of them tests. One modifier and two call sites.

# Skills

`build-and-verify`.

# Facts and decisions

Base: `main` at `fb75ea90`. Branch: `feat/387/draw-remote-click`. It does not depend on the other #387 brief: tests build the document by hand.

- `Click.Remote(action: ActionId, label: String? = null, role: NodeRole? = null)` and `Click.Local(switcher, variant)` are in `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/Click.kt:11-24`. They are `@InternalSsrComposeApi`, which `consumer` already opts in to (`consumer/build.gradle.kts:17`).
- `DocumentNode.Box` and `DocumentNode.Text` have `click: Click?` (`core/.../document/DocumentNode.kt:38`, `:60`).
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/DrawnDocument.kt`, in `DrawnNode`:

```kotlin
is DocumentNode.Box -> PlacedNodes(
    nodes = node.children, width = node.width, height = node.height,
    modifier = modifier.decorated(decoration = node.decoration).nodeSemantics(semantics = node.semantics),
    drawing = children,
)
is DocumentNode.Text -> NodeBox(modifier = modifier) { DocumentText(...) }
```

- `NodeRole.toRole()` is private in `internal/document/NodeSemanticsModifier.kt:22`. Make it internal.
- Slot content is drawn with the same `DrawnNode` (`internal/measure/MeasuredTree.kt:54`). A composition local provided above `DrawnDocument` reaches it, so no parameter has to be passed down.
- The reconciler compares whole `Box` and `Text` values (`DocumentReconciler.kt`, `reconcileNode` and `reconcileBox`), so a changed click is already a changed node.

Decisions:

- Only `Click.Remote` is handled. `Click.Local` draws as today (T127).
- The indication is Compose's default. Do not add one.
- The local's default does nothing. Nobody provides it yet. So a tap still does nothing in an app.
- Do not change the signature of `DrawnDocument` or `DrawnNode`.

# Files to change

All under `consumer/src/`:

- add `commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/RemoteClick.kt`
- change `commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/DrawnDocument.kt`
- change `commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/NodeSemanticsModifier.kt`
- add `jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/DrawnClickTest.kt`

# Exact text or example

```kotlin
/** Hears the action of each remote click the user taps. */
internal val LocalRemoteClick = staticCompositionLocalOf<(ActionId) -> Unit> { {} }

@Composable
internal fun Modifier.remoteClick(click: Click?): Modifier
```

For a `Click.Remote` it returns `clickable(onClickLabel = click.label, role = click.role?.toRole()) { onRemoteClick(click.action) }`. For `null` and `Click.Local` it returns `this`.

Apply it on the `Box` branch after `nodeSemantics`, and on the `NodeBox` modifier of the `Text` branch, so that the tap area is the node's box.

The tests use `withDesktopScene` (`jvmTest/.../consumer/testing/DesktopScene.kt`), set `CompositionLocalProvider(LocalRemoteClick provides { tapped += it }) { DrawnDocument(document = document, fonts = rememberBundledFonts()) {} }`, render, and tap with `scene.sendPointerEvent` (a press and a release at the middle of the node). `withDrawnDocument` in `testing/DrawnScene.kt` shows the setup. `documentOf` is in `sharedTest/.../testing/DocumentBuilders.kt`.

# Tests

| Test | Break that must make it fail |
|---|---|
| `given a box with a remote click, when tapped, then its action is reported` | remove `remoteClick` from the `Box` branch |
| `given a text with a remote click, when tapped, then its action is reported` | remove `remoteClick` from the `Text` branch |
| `given a remote click with a label and a role, when drawn, then the node offers both` | drop `onClickLabel` and `role` |
| `given a box with no click, when drawn, then it offers no click` | make `null` clickable too |
| `given a shown click, when its action changes, then a tap reports the new one` | `remember { click.action }` with no key |

# Commands

From the repository root, after the two exports of `common.md`:

```
./gradlew :consumer:jvmTest
./gradlew :consumer:detekt
./gradlew build -x functionalTest --continue --configuration-cache
python3 .ai/scripts/check-links.py
python3 .ai/scripts/sync-agents.py --check
```

# Done

- One commit, `feat(consumer): make a server node with a remote click tappable`.
- Each test was red first and fails under its break.
- The full check passes, except the one test `common.md` names. You have no device, so say that nobody looked at it on one.

# What could go stale

Nothing in the contracts: `messages.md:61` says a tap does nothing, and that stays true. Do not edit it. Do not tick T126. If a test that counts layouts or recompositions under `consumer/src/jvmTest` fails, report it, do not change its numbers.

# Out of scope

`ConsumerSession.kt`, `ReportQueue.kt`, `PlacedNodes.kt`, `DocumentReconciler.kt`, `HandledEffect.kt` (#343 is changing them), `SsrScreen.kt`, sending `Trigger`, `placed.callback`, `Click.Local`, the producer.

# When stuck

If a tap from `sendPointerEvent` does not reach `clickable`, call the node's `SemanticsActions.OnClick` action instead (see `textLayoutOf` in `testing/DrawnScene.kt` for how an action is called), and say so in the report.

# Report

As `common.md` says. Report branch: `crew/report-387-draw-remote-click`.
