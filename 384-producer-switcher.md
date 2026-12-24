Crew role: worker · Dispatched by: engineering-manager · Item: #384 (the producer half of T127)

# Goal and why

The design has a switcher: a region with several looks that the device changes with no round trip. `core` has the node, its checks and the message. Nothing produces one. After this brief a server screen can write `LocalSwitcher` and `switchTo`, and the producer composes and lays out every variant and sends a `Switcher` node with `Click.Local` clicks.

# Size and reason

Complex, about 550 changed lines, never more than 600, tests included. New public API, new layout and new read step.

# Skills

`build-and-verify`. `system-architecture` before you write code.

# Facts and decisions

Base: commit dd0199e9, the head of `feat/387/read-remote-clicks` on origin. Branch: `feat/384/producer-switcher`. It must hold `feat/387/read-remote-clicks`: `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ClickReading.kt` exists. Stop if it does not.

The design is accepted: `docs/adr/0018-local-switcher-for-interactions-without-a-round-trip.md` and `specs/001-consumer-catalog-bridge/design/R20-server-rendered-content.md`. Do not design it again.

The node, `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/DocumentNode.kt:100-129`:

```kotlin
public data class Switcher(
    override val id: Int,
    override val x: Float, override val y: Float, override val width: Float, override val height: Float,
    val selected: Int,
    val largestWidth: Float,
    val largestHeight: Float,
    val variants: List<List<DocumentNode>>,
) : DocumentNode
```

Its checks (`core/.../document/internal/SwitcherChecks.kt`): 2 to 16 variants, `selected` in range, `largestWidth >= max(width, every node.x + node.width in every variant)`, and the same for the height. A failed check throws `IllegalArgumentException`.

`core/.../document/Click.kt:25`: `Click.Local(val switcher: Int, val variant: Int)`. `switcher` is the node id. It has no label and no role. A `Local` click to a switcher or variant the document lacks fails decoding.

Public API, `design/R20-server-rendered-content.md` section "Public API" and `contracts/producer-api.md:65-70,78`:

```kotlin
@Composable
public fun LocalSwitcher(
    variants: Int,
    initial: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable LocalSwitcherScope.(variant: Int) -> Unit,
)

public interface LocalSwitcherScope {
    public fun Modifier.switchTo(variant: Int): Modifier
}
```

`switchTo` is a member extension, so that the contract's example `Modifier.switchTo(1 - variant)` compiles.

The reader, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScreenReader.kt`:

- `NodeReader.read` (line 139 on `main`) returns early for a node with `!node.layoutInfo.isPlaced`, with its subtree. So every variant must be placed, all at 0, 0. The producer never draws, so they may overlap.
- A node's `id` is its semantics id. A node with nothing to draw, no click and no semantics is folded into its parent.
- `NodeBox.placedIn(parent, density)` gives positions relative to a parent box. `readChildren(node, parent, level, inUnspacedSlot)` reads a node's children.
- `refuse(reason = NotSendableReason.X)` stops the screen. Reasons are in `NotSendableReason.kt`; `description` completes "The screen holds ...".

Decisions:

- `LocalSwitcher` keeps `selected` in `remember { mutableIntStateOf(initial) }`. `require` 2 to 16 variants and `initial` in range. It composes all `variants`, each under `key(variant)`, each in one wrapper layout with a semantics property that names its index. State in a hidden variant therefore stays on the server.
- Its own size is the size of the selected variant, measured with the incoming constraints. Read `selected` in the measure block.
- A semantics property on the switcher holds: the number of variants, the selected index, a token that identifies this switcher, and `select(variant: Int)`, which writes the state. A later brief calls `select` for `Switched`. Keep the property `internal`.
- `switchTo(variant)` requires `variant` in range. It adds `clickable` with an empty lambda, so that the node is sent, plus a semantics property with the switcher's token and the variant.
- The reader turns that property into `Click.Local(switcher = <node id of the token's switcher>, variant)` on a `Box` or a `Text`. It takes precedence over `Click.Remote`, so a node with `switchTo` and `clickable` sends the `Local` click only. A disabled node gets none, as for a remote click. A token whose switcher is not in the document gets no click. A switcher can be read before or after the clicks that name it, and a click can name an outer switcher from inside an inner one, so give each token its node id before reading (`SemanticsNode.id` is known from the start).
- `largestWidth` and `largestHeight` are the largest of: the switcher's width, each variant wrapper's width, and each sent node's `x + width` in each variant (height alike). Compute them from the same `Float` values the nodes are built with, so that rounding cannot make the check fail.
- An app component inside a variant, at any depth, stops the screen: new reason `ComponentInSwitcher(description = "an app component inside a LocalSwitcher variant, which the device never measures")`.
- The `modifier` of `LocalSwitcher` may size, pad and align it. The node holds no decoration, click, scroll or semantics. Any of these on the switcher stops the screen: new reason `SwitcherModifier(description = "a LocalSwitcher with its own background, border, scroll, click or semantics; put it in a Box")`.
- A nested switcher inside a variant is allowed.

# Files to change

Under `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`:

- add `LocalSwitcher.kt` (the public function and scope)
- add `internal/switcher/SwitcherSemantics.kt` (the properties and the variant layout)
- add `internal/reader/SwitcherReading.kt`
- change `internal/reader/ScreenReader.kt`, `internal/reader/ClickReading.kt`, `internal/reader/NotSendableReason.kt`

Under `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/`:

- add `internal/reader/SwitcherReaderTest.kt`, using `documentOf`, `readSceneOf`, `robotoStyle` and `withoutIds` of `testing/ReadScene.kt`

And the texts under "What could go stale".

# Exact text or example

```kotlin
documentOf {
    LocalSwitcher(variants = 2) { variant ->
        Box(modifier = Modifier.size(width = 100.dp, height = if (variant == 0) 20.dp else 60.dp).switchTo(1 - variant))
    }
}
```

Expected: one `Switcher` under the root, `selected = 0`, `width = 100`, `height = 20`, `largestHeight = 60`, two variants of one `Box` each, with `Click.Local(switcher = <the switcher's id>, variant = 1)` and `variant = 0`.

# Commands

```
./gradlew :producer:test --tests "*SwitcherReaderTest"
./gradlew :producer:test :producer:detekt :contract-tests:check
./gradlew build -x functionalTest --continue --configuration-cache
python3 .ai/scripts/check-links.py
python3 .ai/scripts/sync-agents.py --check
```

`:contract-tests:check` runs a test that no public signature shows an internal type. It must pass.

# Done

| Test | Break that must make it fail |
|---|---|
| given two variants of different size, when read, then both are sent and the box is the selected one's | compose only the selected variant |
| given a larger second variant, when read, then the largest size is its size | use the selected variant's size |
| given a node offset past its variant, when read, then the largest size holds it | leave the nodes out of the maximum |
| given `initial` 1, when read, then `selected` is 1 and the box is the second variant's | always start at 0 |
| given a `switchTo` box and a `switchTo` text, when read, then each has a local click with this switcher's id | emit no local click |
| given a nested switcher, when a click inside names the outer one, then it carries the outer id | use the nearest switcher |
| given `switchTo` and `clickable` on one node, when read, then the click is local | prefer the remote click |
| given a disabled `switchTo` node, when read, then it has no click | ignore `Disabled` |
| given an app component in the hidden variant, when read, then the screen is not sendable | check the selected variant only |
| given a switcher with a background, when read, then the screen is not sendable | ignore the decoration |
| given 1 or 17 variants, or a `switchTo` out of range, when composed, then it throws | remove the `require` |
| given a live screen, when `select(1)` is called, then the next document is selected 1 and content below it moved | read `selected` once, not as state |

For an app component in a test, see how `internal/reader/` tests place a hole. The last row uses a live screen as `internal/LiveScreenTest.kt` does, and calls `select` through the semantics property in a mutable snapshot.

Commits, each green alone:

1. `feat(producer): send a local switcher with every variant laid out`
2. `feat(producer): send a switchTo click as a local click` (with the texts)

# What could go stale

Under `specs/001-consumer-catalog-bridge/`: `contracts/producer-api.md` lines 42, 78 and 239 say the switcher is not built; say instead that the producer sends it, and that the device does not switch or report yet if your base has no consumer part. `contracts/messages.md:61`. `design/R20-server-rendered-content.md`, the list of refusals: add the reason of `SwitcherModifier`. `spec.md` FR-079, add nothing: it names components already. Do not tick T127.

# Out of scope

The session and `Switched`, `Conversation.kt`, `LiveScreen.kt`, everything under `consumer/`, `core/`.

# When stuck

If the unmerged semantics tree does not show the variant wrappers or their children when they overlap, stop and report what it shows. If a `switchTo` outside its own switcher's content can happen in a way this brief does not name, take the choice that sends no click and write it down.

# Report

As `common.md` says, on `crew/report-384-producer-switcher`.
