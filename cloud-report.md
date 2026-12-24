CHANGES REQUESTED

# Review of 384-producer-switcher, head 29f59e94, base dd0199e9

## Findings

1. Medium, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/switcher/SwitcherSemantics.kt:42`. `Modifier.clearAndSetSemantics {}` on `LocalSwitcher` removes the switcher property from the node. The screen is not refused. It is sent with no `Switcher` node: every variant is a plain `Box` drawn on top of the others, and each `switchTo` has no click. With `clearAndSetSemantics { contentDescription = "tabs" }` the result is one `Box` with that description holding all variants. The brief says semantics on the switcher stops the screen.
   Proof: a probe read `LocalSwitcher(2, modifier = that) { v -> Box(Modifier.switchTo(1 - v).size(10.dp, (10 * (v + 1)).dp).background(Color.Red)) }` and printed two boxes of height 10 and 20 at 0, 0, both with `click=null`.
   Fix (tried, then undone): `modifier = Modifier.semantics { this[SwitcherKey] = switcher }.then(modifier)`, take the box as in finding 2, and add `config.isClearingSemantics` to the refusal in `refuseSwitcherModifier`. The read gave `NotSendable(SwitcherModifier)`, and the 16 tests of `SwitcherReaderTest` passed.

2. Medium, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/SwitcherReading.kt:42`. A semantics modifier before `padding`, such as `Modifier.testTag("tabs").padding(8.dp)`, puts the padding inside the switcher box. The box is then not the size of the selected variant, which `DocumentNode.Switcher` and `messages.md` promise, and the right and bottom padding are missing from the largest size.
   Proof: variants of 10 x 10 and 10 x 20 dp at density 2.625 gave `x=0, width=25.9, height=25.9, largestHeight=28.19` and nodes at 8, 8. With `padding` before `testTag` the box is at 8, 8 and is 10 x 10. So a switch to the second variant would size the box to 28.19, without the bottom padding.
   Fix (tried, then undone): `val box = layoutInfo.coordinates.toNodeBox()` in place of `ownBox()`. Both modifier orders then gave `x=8, y=8, width=10, height=10`.

3. Minor, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScreenReader.kt:88`. `switcherIds` walks the whole tree on each read, also on a screen with no switcher.
   Proof: see point 2 below. Median 3.05 to 3.10 ms per read on the base, 3.36 to 3.41 ms on the head, 3.11 to 3.12 ms with a lazy map.
   Fix (tried, then undone): hold `lazy { root.switcherIds(density) }`, and read `.value` in `readClick` only when the node has a `SwitchTargetKey`.

4. Minor, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/SwitcherReading.kt:49` and `:54`. No test covers the wrapper size in the largest size.
   Proof: with both `wrappers.maxOf` lines deleted, `:producer:test` exits 0.
   Fix: add a test where a variant is larger than every node sent in it, for example padding after the last node.

5. Minor, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/LocalSwitcher.kt:31`. Two `switchTo` on one node are accepted, and one wins with no error.
   Proof: `Modifier.switchTo(1).switchTo(2)` sent `Local(variant=1)`.
   Fix: refuse it, or say in the KDoc which one wins.

6. Nit, `LocalSwitcher.kt:52-59`. The clamp happens only on read. Select variant 2 of 3, set `variants = 2`, then 4: the screen shows 1 and then jumps back to 2. The state of the removed variant is new by then.

7. Nit, `LocalSwitcher.kt:21`. `switchTo` on a scroll container gives no click and no error. The KDoc names `Box` and `BasicText` only.

8. Nit, `specs/001-consumer-catalog-bridge/contracts/producer-api.md:42`. The new sentence ends with the colon that introduced the example.

## The points to look at first

1. Checks of `core`: no screen made them throw. Probes: densities 2.625 and 2.975, nodes left of and above the switcher, an empty variant, both empty, a scroll with 5,000 dp of content, `requiredSize` larger than the switcher, a switcher in a vertical scroll, in a horizontal scroll with right to left, in a slot, an offset of 200,000 dp (`NotSendable(OutOfBounds)`), and 600 random nested layouts at six densities (0 failures). A switcher in inline text content is refused as `SeveralStyles`, so its id is never used.

2. Cost: 1,000 clickable rows, each with a box and a text, no switcher, in a vertical scroll. 2,000 warm up reads, then 10 batches of 500 reads, three runs each, base and head in turn. Medians: base 3045, 3049, 3101 us, head 3357, 3407, 3403 us. That is about 0.31 to 0.36 ms more per read (about 10%), or about 20 ms of CPU each second at 60 reads. See finding 3.

3. Joined with `c223a77a`: the code merges, and `producer-api.md` and `R20-server-rendered-content.md` conflict. `SwitcherReaderTest` then fails 2 of its tests: "switchTo and clickable on one node" and "a disabled switchTo node" both give `NotSendable(SeveralClicks)`, because `switchTo` counts as a `clickable`. By the same count `switchTo` with `toggleable` is refused too (not probed). The local click should win, as the brief says. Whoever joins the two can write `if (SwitchTargetKey !in node.config) modifiers.refuseSeveralClicks()`. With that line `SwitcherReaderTest` and `ClickRefusalTest` passed. It leaves finding 5 as it is. This is not a fault of this head on its own base, but it must not be missed at the join.

4. State: a probe selected variant 2 and wrote state in variants 0 and 2 of one keyed switcher. The state stayed after the selection, the swap, the shrink to 2 and the growth to 4, except for the removed variant 2. See finding 6.

5. Nested, keyed and swapped switchers: each click named its own switcher before and after the swap, and the selection moved with the key. Clicks in an inner switcher that use the outer scope named the outer one.

6. API: the names match the design. The errors of the three `require` calls name the value and the range. See findings 5 and 7. `select` takes any value; the brief that handles `Switched` must check it.

7. No switcher, same bytes: the CBOR of the `Screen` message for the 1,000 row screen is 285,487 bytes with SHA-256 `35d7c5c2...d90` on base and head.

## Checks

1. Brief: each decision is done, apart from findings 1 and 2. `docs/limitations.md` is outside the listed texts and is right to change. Nothing changed in `core/` or `consumer/`.

2. What the change makes wrong: findings 1, 2, 3 and 6.

3. Proofs: each finding was probed, apart from the nit 8. All probes and breaks were removed. The two extra worktrees were removed.

4. Tests: I broke the code 15 ways. Each of these failed `SwitcherReaderTest` in the test named for it: only the selected variant, no nodes in the largest size, the box size as largest size, start at 0, no local click, prefer remote, ignore disabled, check the selected variant only, ignore decoration, no variant count check, no target check, read `selected` without observation, keep the token, no clamp. Removing only the wrapper size failed nothing (finding 4).

5. Commits: `:producer:test :producer:detekt` exits 0 on `e8533719` and on `29f59e94`, each checked out alone.

6. Rules: one line commit messages with no body, the owner as author and committer. No `!!`, `synchronized`, `java.util.concurrent` or `@Suppress` in added lines.

7. Documents: the lines the brief names are updated. See nit 8.

## Commands

| Command | Exit |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` on `29f59e94` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (runs as root) |
| `./gradlew :producer:test :producer:detekt` on `e8533719` and `29f59e94` | 0, 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

`:contract-tests:check` ran as part of the full build. Maven Central did not serve some files, so an init script outside the repository pointed Gradle at the Google mirror. Nothing ran on a device or an emulator.

## Open questions

- Should a `switchTo` together with another click modifier be allowed, with the local click winning? I took yes, as the brief says.
