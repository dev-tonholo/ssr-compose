PASS

# Review of the repair of 387-read-remote-clicks

Head `4ba842fc`, base `dd0199e9`, one commit. No critical, major or medium finding. The repair does what was decided: a node with more than one click modifier stops the screen with `SeveralClicks`.

## Findings

### 1. Nit: the limitations page names only `clickable`

`docs/limitations.md:112`

The code counts `clickable`, `combinedClickable`, `selectable`, `toggleable` and `triStateToggleable`. The page says "more than one click modifier" and gives `clickable` as the example. A developer with `selectable` and `clickable` on one node may not know that both count. Suggested fix: name the five.

## Noticed, not from the repair

These behave the same way without the repair commit, or are outside its decision. They do not block.

- Minor: `Box(Modifier.semantics { onClick { a(); true } }.clickable { b() })` is sent, and the lambda the producer runs is `a`. A tap in plain Compose runs `b`. Proof: a probe with `findRemoteClick` printed `semantics`. That a tap runs `b` follows from `semantics` adding no pointer input; I did not send a pointer event for this case. It is an override of the accessibility action, not a click modifier, so the decision does not cover it. Worth a look when `Trigger` is connected.
- Note: the desktop `Modifier.onClick` (experimental) adds no `OnClick` semantics. Alone on a node, no click is sent and the screen read gives no box for it. Next to `clickable`, a pointer tap ran the `clickable` lambda in both orders, so the producer and plain Compose agree.
- Note: one click modifier on an app component's own node is dropped without a report, while two stop the screen. The worker's report already says a component sends no click.

## The points to look at first

1. Finding 1 of the earlier review. All four rows give `SeveralClicks`: the card, padding between the two, the inner one disabled, the outer one disabled. So do both disabled, three clicks, a text, a scroll node and an app component node.
2. No click modifier is missed. I searched the sources of `foundation-desktop` 1.13.0. The only public modifiers that add `OnClick` are the five in the list, all through `AbstractClickableNode.applySemantics`. Each was read alone (sent, one click) and next to a `clickable` (refused). This covers the default overload and `interactionSource` with and without a value, each with `indication` null, an `IndicationNodeFactory` and an old `Indication`. The old `Indication` with no source goes through `composed` and is still counted once.
3. Nothing is refused that should be sent. These are sent: a `clickable` followed or preceded by `semantics { onClick(label = ...) }` with no action, a clickable parent with a clickable child, a clickable box inside an app component's slot, one click on an app component, and the `Box` workaround of `docs/limitations.md`. The screens in `samples/server` have no click modifier. The composables of `samples/app` run on the device, and each chain has one.
4. The words match the code. The two rows behind the padding sentence give a box at (16, 16) of 20 x 20 dp and a box at (0, 0) of 52 x 52 dp, both with the click. `producer-api.md`, the R20 sentence and the KDoc of `ActionId` are right. See finding 1.
5. Finding 2 (the sentence in `docs/limitations.md`), finding 4 (the KDoc) and the first nit (`value =`) are done. Finding 3 waits, as said.

## The checks of the task

1. The decision is done. Nothing outside it changed. The innermost click is not asked for.
2. The only new call is `refuseSeveralClicks` in `NodeReader.read`, after the check for an unplaced node. The root and slot nodes do not pass through it, and both are nodes of the library.
3. Probes were throwaway test files, all removed. `:producer:test --tests '*ZzProbeTest'` exit 0 in its final form. An earlier run exit 1 because my probe put an old `Indication` into `LocalIndication`, which Compose refuses.
4. Each break of the new tests fails them. All undone.

| Break | Exit | Failed |
|---|---|---|
| no call to `refuseSeveralClicks` | 1 | all three tests |
| count only enabled modifiers | 1 | the disabled test |
| `combinedClickable`, `selectable`, `toggleable` or `triStateToggleable` out of the list, one at a time | 1 | the other kinds test |
| `clickable` out of the list | 1 | all three tests |

5. The repair is one commit, so the head checks cover it. `:producer:test :producer:detekt` exit 0, 817 tests, 0 failures.
6. One line commit message, no trailer. No `!!`, wildcard import, `java.util.concurrent`, `synchronized` or em dash in the added lines.
7. I searched for `SeveralScrolls` and "several scroll" for other lists of reasons. R20 is the only one and it is updated.

## Commands on `4ba842fc`

| Command | Exit |
|---|---|
| `./gradlew :producer:test :producer:detekt --configuration-cache` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The only failed test of the full build is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which fails because the machine runs as root.

The first Gradle run got 429 from Maven Central (exit 1). All later runs used `-I` with an init script outside the repository that adds its Google mirror.

## Skipped

No phone or emulator.
