Crew role: worker · Dispatched by: engineering-manager · Item: #384 (the contract test that settles T127)

# Goal and why

Each side has its part of the switcher. No test joins them. This brief proves it on a real pair, and then T127 is done.

# Size and reason

Small, about 200 changed lines. Tests and texts only.

# Skills

`build-and-verify`.

# Facts and decisions

Base: the commit your prompt names. Branch: `test/384/switcher-contract`. It must hold both parts, check first and stop if one is missing:

- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Switches.kt`
- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/PendingSwitches.kt`

All paths below start at `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/`.

- `ContractSupport.kt`: `producer(content)`, `withSession(producer) { session -> }`, `session.awaitShown()`, `session.awaitShownAfter(revision)`. No UI draws here, so the test calls `session.reportHandled(revision, shown = true)` after each screen.
- A choice is made through what the send brief added to `ConsumerSession` (the function `LocalSwitched` is bound to). Read it in `SsrScreen.kt`.
- The test must decode through the consumer's reader, so a `Switcher` that fails a check of `core` ends the session as unreadable. That is part of the proof.

# Files to change

- add `SwitcherContractTest.kt`
- the texts under "What could go stale"

# Exact text or example

A `Column` with a `LocalSwitcher(variants = 2)` and a text "Below" after it. Variant 0 is a box 20 dp high with a text "Show" and `switchTo(1)`. Variant 1 is a box 60 dp high with a text "Hide" and `switchTo(0)`. Expect: the first document has both variants, `selected = 0`, `largestHeight = 60`, and "Below" at y 20. After the choice of 1: `selected = 1`, the switcher 60 high, "Below" at y 60.

# Commands

```
./gradlew :contract-tests:jvmTest --tests "*SwitcherContractTest"
./gradlew :contract-tests:check
./gradlew build -x functionalTest --continue --configuration-cache
python3 .ai/scripts/check-links.py
python3 .ai/scripts/sync-agents.py --check
```

Run the new class 50 times in a loop once and report the failures.

# Done

| Test | Break that must make it fail |
|---|---|
| given a switcher on a real pair, when the second variant is chosen, then a screen places it and what follows | the producer ignores `Switched` |
| given a variant chosen and then the first again, when both are handled, then the document ends on the first | the consumer keeps the first waiting value |
| given a switcher whose variants hold offset nodes, when opened, then the consumer reads the document | the producer leaves the nodes out of the largest size |
| given a choice, when the server screen changes for another reason, then the new document keeps the chosen variant selected | the screen loses the selected state on recomposition |

One commit: `test(contract): switch a variant on a real pair`.

# What could go stale

Under `specs/001-consumer-catalog-bridge/`: tick T127 in `tasks.md`, naming `SwitcherContractTest`. In `contracts/messages.md` (rows `Switched`, line 61, rules 4a and 7b) and `contracts/producer-api.md` (lines 42, 78, 239) no text may still say the switcher is not built. Search `README.md` and `docs/limitations.md` for `switch`.

# Out of scope

Product code. A look on a device: say in the report that somebody must still tap a switcher on one.

# When stuck

If the pair shows a fault, do not change product code. Report the failing assertion and where the way stops.

# Report

As `common.md` says, on `crew/report-384-contract-test`.
