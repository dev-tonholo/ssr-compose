Crew role: worker · Dispatched by: engineering-manager · Item: #80

# Goal and why

A screen with two levels of slots must reach the app with the same nesting and positions. The code exists. Only a contract test for one level exists. This task adds the two level case (T074).

# Size and reason

Small, about 200 lines, all test code.

# Skills

`build-and-verify`.

# Facts and decisions

Base: `main` at `fb75ea90`. Branch: `test/80/two-level-slot-contract`. `T` below is `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests`.

- `tasks.md:259`: "a screen with two levels of slots, each holding server content and an app component, reaches the consumer with the same nesting and positions."
- A slot with no reported space is sent with no nodes and `space = null` (`contracts/messages.md:59`). So each level appears one round after the app reports the level above.
- `T/ContractSupport.kt` gives `producer { }`, `withSession(producer, clock) { session -> }`, `awaitPending()`, `awaitShown()`, `CATALOG`.
- `ConsumerSession` has `reportMeasurements(revision, components)`, `reportHandled(revision, shown)` and `pendingDocument`.
- `T/FirstScreenContractTest.kt:96-159` drives the one level case with `clock = testScheduler.timeSource`. Follow it: for each pending document, report every app component in it, then `reportHandled(revision, shown = false)`, then await the next one with a higher revision.
- `Measurement(id, width, height, slots)` and `SlotSpace(maxWidth, maxHeight)` are in `core`.
- Contract tests call `ConsumerComponent` by hand. The module already opts in (`contract-tests/build.gradle.kts`).

# Files to change

- New `T/SlotContractTest.kt`
- `specs/001-consumer-catalog-bridge/tasks.md`: tick T074 (line 259)

# Exact text or example

The screen:

```
Box(padding 16.dp)
  Section, slot "content":
    Column(padding(start = 8.dp))
      ScaledBasicText "Outer text", height(20.dp)
      Card, slot "content":
        Column(padding(start = 4.dp))
          ScaledBasicText "Inner text", height(20.dp)
          Greeting
```

Write the texts as `FirstScreenContractTest.kt` writes `SLOT_TEXT`, with `LocalConsumer.current.fonts.default`.

Report sizes of your own choice as constants, for example Section 379.4 by 200 with a slot of `maxWidth` 347.4, Card 300 by 100 with a slot of `maxWidth` 280, Greeting 120 by 40.

Expected in the shown document, each position from its own slot's top left corner, written as constants in the test:

- Section at x 16, y 16
- in its slot: "Outer text" at x 8, y 0, then Card at x 8, y 20
- in Card's slot: "Inner text" at x 4, y 0, then Greeting at x 4, y 20

If a padded Column turns out to be a node of the document, stop and report the document you got. Do not copy positions from the output into the expected values.

| Test name | Break that must make it fail |
|---|---|
| `given two levels of slots, when the app measures them, then it shows the same nesting and positions` | in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/hole/SlotLayout.kt`, change `placeable.place(x = 0, y = 0)` to `placeable.place(x = 0, y = 1)` |

Also show a second break for the nesting: in `producer/.../internal/reader/ScreenReader.kt:202` change `nodes = slotNodes` to `nodes = slotNodes.filterNot { it is DocumentNode.Component }`. Undo both breaks by hand.

# Commands

From the repository root.

- `./gradlew :contract-tests:jvmTest --tests '*SlotContractTest' --configuration-cache`
- `./gradlew :contract-tests:jvmTest :contract-tests:detekt --configuration-cache`
- The full check of `common.md` once, on the last commit.

# Done

- One commit: `test(contract-tests): show two levels of slots as the server nested them`.
- Both breaks fail the test. Report each failure.

# What could go stale

Only the tick of T074.

# Out of scope

Product code. `ContractSupport.kt`. The other US4 test tasks.

# When stuck

A wait that never ends fails with the `runTest` timeout. Then report the revision and the components of the last pending document. If the test shows a real defect in product code, do not fix it: report it with the document.

# Report

As `common.md` says. Verdict: DONE, BLOCKED or DEFECT FOUND.
