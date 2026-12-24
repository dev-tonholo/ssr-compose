Crew role: worker · Dispatched by: engineering-manager · Item: #387 (the contract test that settles T126)

# Goal and why

The producer and the consumer each have their part of a remote click. No test joins them. This brief proves the whole way on a real pair, with example 1 of the design, and then T126 is done.

# Size and reason

Small, about 200 changed lines. Tests and texts only.

# Skills

`build-and-verify`.

# Facts and decisions

Base: commit 472abfa2e, the head of `crew/base-387-contract` on origin. It joins the coming `main` with #486, #105, the reading of remote clicks, the server side trigger, the drawing and the sending. Your work is the one commit after it. Branch: `test/387/remote-click-contract`. It must hold both parts. Check first and stop if one is missing:

- `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Triggers.kt` exists.
- `git grep -n "fun trigger" consumer/src/commonMain` finds `ConsumerSession.trigger(action)`.

All paths below start at `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/`.

- `ContractSupport.kt`: `producer(content)` and `withSession(producer) { session -> }` serve a real `Producer` to a real `ConsumerSession` over an in-memory pair. `session.awaitShown()` and `session.awaitShownAfter(revision)` give `SessionState.Showing`, with `revision` and `document`.
- No UI draws in these tests. So the test says `session.reportHandled(revision = shown.revision, shown = true)` itself, or the producer sends no next screen. And "tap" means `session.trigger(action)` with the action of the received document. The consumer's UI test already proves that a real tap calls it.
- `ScrollContractTest.kt` shows the form of a test.

Example 1 of `specs/001-consumer-catalog-bridge/design/R20-server-rendered-content.md`: a card with a background, `clickable(onClickLabel = "Add one", role = Role.Button)`, holding the text "Tapped 2 times", and a second text "Served by the producer". A text must name a font family: use the one `LocalConsumer.current.fonts.default` gives.

# Files to change

- add `RemoteClickContractTest.kt`
- the texts under "What could go stale"

# Exact text or example

The screen keeps `var taps by remember { mutableIntStateOf(0) }` and shows "Tapped $taps times". The test reads `shown.document.root`, finds the one `DocumentNode.Box` with a `click`, casts it to `Click.Remote` with `assertIs`, checks `label` "Add one" and `role` `NodeRole.Button`, triggers, and awaits the next shown revision.

# Commands

```
./gradlew :contract-tests:jvmTest --tests "*RemoteClickContractTest"
./gradlew :contract-tests:check
./gradlew build -x functionalTest --continue --configuration-cache
python3 .ai/scripts/check-links.py
python3 .ai/scripts/sync-agents.py --check
```

Run the new class 50 times in a loop once and report the failures.

# Done

| Test | Break that must make it fail |
|---|---|
| given example 1 on a real pair, when its card is tapped, then the consumer shows one more tap | drop the click from the producer's reader (the break T126 names) |
| given a shown screen, when the same card is tapped twice with each screen handled, then it shows two more | run the action only once for each id |
| given a lambda that throws, when tapped, then nothing changes and the next good tap still works (watch `producer.events` for `ActionFailed`) | call the lambda with no snapshot and no catch |
| given a click that replaces its own node, when the old action is triggered again, then `TriggerIgnored` is emitted and the screen stays | accept any id the producer ever sent |

For the last row, wrap the box in `key(taps)` so that each tap makes a new node. Make each break in the product code, run, and undo it with the reverse edit.

One commit: `test(contract): tap a remote click on a real pair`.

# What could go stale

Under `specs/001-consumer-catalog-bridge/`:

- `tasks.md`: tick T126 and add at the end of its line that `RemoteClickContractTest` settles it and that T129's other examples stay with T129. Leave T067, T068 and T129 open.
- `tasks.md`, the T129 line: "with example 1's click left out until T126 adds it" is no longer needed.
- `contracts/messages.md` (the `Trigger` row, line 61, rules 4, 5, 7a, 7b) and `contracts/producer-api.md` (the `clickable` bullet and the lambda bullet): no text may still say that a tap on a server node does nothing. Keep "not built yet" for callbacks of app components.
- `README.md` status and `docs/limitations.md`: search `tap`, `click`, `Trigger`.

The join already changed the `Trigger` row and the "A `click` is" paragraph of `messages.md`, and removed "the consumer does not send `Trigger` yet" from `docs/limitations.md`. Check them and correct only what is still wrong.

# Out of scope

Product code. A contract test of callbacks (T063). Examples 2 and 3.

# A test of #103 that belongs here too

T095 (issue #103) still misses one test: a trigger and a `DeviceChanged` sent one after the other are handled one at a time, in the order they arrive (FR-054). Add it to `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/DeviceChangeTest.kt`, which has the other tests of T095: a screen whose click lambda writes down the theme it reads from `LocalConsumer.current.device`. Send a trigger, then a device with the other theme, then the same trigger. The lambda saw the old theme first and the new theme second. The break: apply the device change before the triggers that arrived earlier. If the product applies the newest device before a waiting trigger by design (read rule 5 and 5b of `contracts/messages.md` and `LiveScreen.awaitWork`), do not change product code: write the test for what the rules say, and report the difference. Commit of its own: `test(producer): keep the order of a tap and a device change`. Then `tasks.md` T095 loses its last sentence about the trigger ordering case.

# When stuck

If the pair shows that a tap does not reach the lambda, do not change product code. Report the failing assertion and where the way stops.

# Report

As `common.md` says, on `crew/report-387-contract-test`.
