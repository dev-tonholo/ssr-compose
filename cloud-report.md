CHANGES REQUESTED

UNFINISHED

# Review of 384-producer-switcher, head 29f59e94, base dd0199e9

## Findings

1. Medium, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/switcher/SwitcherSemantics.kt:42`. `Modifier.clearAndSetSemantics {}` on `LocalSwitcher` removes the switcher property from the node. The screen is not refused. It is sent with no `Switcher` node: every variant is a plain `Box` drawn on top of the others, and each `switchTo` has no click. With `clearAndSetSemantics { contentDescription = "tabs" }` the result is one `Box` with that description holding all variants. The brief says semantics on the switcher stops the screen.
   Proof: a probe read `LocalSwitcher(2, modifier = that) { v -> Box(Modifier.switchTo(1 - v).size(10.dp, (10 * (v + 1)).dp).background(Color.Red)) }` and printed two boxes of height 10 and 20 at 0, 0, both with `click=null`.
   Fix (tried, then undone): `modifier = Modifier.semantics { this[SwitcherKey] = switcher }.then(modifier)`, take the box as in finding 2, and add `config.isClearingSemantics` to the refusal in `refuseSwitcherModifier`. The read gave `NotSendable(SwitcherModifier)`, and the 16 tests of `SwitcherReaderTest` passed.

2. Medium, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/SwitcherReading.kt:42`. A semantics modifier before `padding`, such as `Modifier.testTag("tabs").padding(8.dp)`, puts the padding inside the switcher box. The box is then not the size of the selected variant, which `DocumentNode.Switcher` and `messages.md` promise, and the right and bottom padding are missing from the largest size.
   Proof: variants of 10 x 10 and 10 x 20 dp at density 2.625 gave `x=0, width=25.9, height=25.9, largestHeight=28.19` and nodes at 8, 8. With `padding` before `testTag` the box is at 8, 8 and is 10 x 10. So a switch to the second variant would size the box to 28.19, without the bottom padding.
   Fix (tried, then undone): `val box = layoutInfo.coordinates.toNodeBox()` in place of `ownBox()`. Both modifier orders then gave `x=8, y=8, width=10, height=10`.
