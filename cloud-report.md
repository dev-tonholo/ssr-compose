CHANGES REQUESTED

# Review of 387-remote-clicks

Head `32d54e64`, base `637c34cb`, ten commits. No worker report exists for the whole branch. The order of taps and device changes holds in every case I ran. One major and one medium finding block.

## Findings

### 1. Major: two commits are red on their own

`ec42ad5` `test(producer): keep the order of a tap and a device change`, and `5052904` on top of it.

The new test in `DeviceChangeTest.kt` expects `[Light, Dark]`. The behaviour it needs arrives only in `32d54e6`, so the second tap still sees the light theme. The commits go to `main` as they are.

Proof: `:producer:test --tests '*DeviceChangeTest' --rerun` exits 1, three times of three on `ec42ad5` and once on `5052904`, with `given a tap that ran, when the theme changes and it is tapped again, then each tap sees its own theme() FAILED`. The full `:producer:test` on `ec42ad5` ran 876 tests with that one failure.

Fix: fold `ec42ad5` into `32d54e6`, which already replaces the test.

### 2. Medium: nobody says that a click lambda must not block

`docs/limitations.md:236-240`, `specs/001-consumer-catalog-bridge/contracts/producer-api.md:86`.

This change is the first that runs server code on a tap. The lambda runs on the one scene thread (`LiveScreen.runClick`). A developer who writes `clickable { repository.save() }` stops every screen of every session until it returns. Both documents speak only of composables and effects, and the workaround they give does not say what to do in a click. Documentation rule 8 asks for the limit in the same pull request.

Proof: read from the code, plus one probe. A screen whose lambda sleeps 500 ms could not be cancelled until the running lambda returned (`cancelAndJoin` took 402 ms, started 100 ms into the sleep). I did not time a second screen.

Fix: say in both places that a click lambda runs on the scene thread and must not block, and that slow work goes to a coroutine of the screen (`rememberCoroutineScope` with `withContext(Dispatchers.IO)`). Say too that work started that way is not undone when the lambda throws.

### 3. Minor: the three pull requests do not fit the 1,200 line limit

The parts are the producer up to the queue (`49bfda7..03ab60a`, 662 lines), the producer that runs clicks (`c4141e5`, 839 lines), and then the consumer with the contract test. What is left after `c4141e5` is `728f66c..32d54e6`: 1,133 added and 160 removed, 1,293 lines. It also ends with a producer change (`32d54e6`), which a reader of a consumer pull request does not expect.

Fix: make four pull requests, with `ec42ad5` and `32d54e6` folded into one as the last.

About single commits: `03ab60a` adds `offerTrigger` and `takeTriggers` with no caller, and `32d54e6` removes both. It reads as a step, but its two unrelated cleanups (`isOverBound`, `keepLatest`) are what stays of it.

### 4. Minor: no test holds that a device change makes an earlier report stale

`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/LiveScreen.kt:253-258`.

The order does matter. With `applier.apply` moved above `takeInputs`, the whole `:producer:test` still passes, and a report measured on the old device sizes the component under the new one.

This test passes on the head. With that move it fails with `expected: <0.0> but was: <300.0>`.

```kotlin
@Test
fun `given a report and then a device change, when both wait, then the report is stale`() = runTest {
    // Arrange
    val screen = testLiveScreen(options = LiveScreenTestOptions(window = SendWindow())) {
        ConsumerComponent(catalogVersion = SESSION_CATALOG, name = "Card")
    }
    val setup = liveSetup()
    screen.frames().test {
        val first = awaitItem()

        // Act
        screen.reportUnmeasured(frame = first)
        screen.resize(setup = setup.copy(device = setup.device.copy(theme = Theme.Dark)))
        screen.applied(revision = first.sent().revision, shown = false)

        // Assert
        assertEquals(expected = 0f, actual = awaitItem().component(name = "Card").width)
    }
}
```

### 5. Minor: an ignored trigger costs a full read of the screen

`LiveScreen.kt:344`. `takeInputs` sets `readOwed` for every tap, also when the action was not offered and nothing was rendered.

Proof: 100 triggers for an unknown ID on a screen of 1,000 texts gave 100 reads and no frame, 356 ms in all on this machine. At the default limit one app can hold about a third of the shared scene thread this way. A valid click that writes nothing costs the same, so the fix helps only with unknown IDs.

Fix: let `runTap` say whether it rendered or ran something, and owe a read only then.

### 6. Minor: reports about a long action ID have no limit

`internal/session/Triggers.kt:20-22`. The length check comes before `tryTake()`. 1,000 triggers with a 40 character ID gave 1,000 `MessageRefused` events. Memory is bounded, since the flow keeps 64 and drops the oldest, but one app can push the events of other sessions out of it. Rules 5a and 5b report within the limit of rule 7b.

Fix: take from the budget first, and report only when it gives.

### Nits

- `tasks.md:353` still says that T129's click case waits for T126. T126 is ticked now.
- `LiveScreenTriggerTest.kt:63` is 121 characters. detekt leaves tests out.
- No test fails when `takeInputs` drops the answer of `applySetup` (`readOwed = applySetup(...) || readOwed`), or when `offered` collects the IDs of every frame sent. So the contract test about a replaced node does not fail under the break its brief names ("accept any id the producer ever sent", tried on the offered set only), since the check for a placed node covers it.

## The points to look at first

1. Order. A model test with 300 random runs on a test dispatcher (taps, theme and width changes, reports, acknowledgements, random turns, long pauses): 32,111 accepted taps, 5,691 dropped by the limit of 100, no tap lost, doubled or out of order, and each saw the theme and width of the last setup before it. On the real scene thread: 10,911 accepted taps, 10,911 run, none waited 5 s. I found no lost wake in `awaitWork`: each offer writes the state before it signals, and `takeAll` clears the signal before it reads.
2. While a lambda runs, a tap or a setup waits in the queue and keeps its place (the model). On close, the running lambda ends and the waiting taps are dropped with no event (1 of 10 ran). A screen whose composition throws after a tap sends `ScreenUnavailable` and `ScreenStopped`, later taps do nothing, and the session opens the next screen. While a new `OpenScreen` waits, taps still go to the old screen, as the brief decided (read only).
3. 200 rounds on `Dispatchers.Default` with 2,000 taps, 500 setups and a taker: the taken taps were exactly the accepted ones, in order, never more than 100 in one take, and the last setup was never lost.
4. No rule or ADR orders reports and acknowledgements against taps. Rule 5 orders triggers and `DeviceChanged` only, and rule 14 says only that messages are taken while the window is full. A tap can now run on the layout from before a report of the same pass. I do not think it matters: that is closer to what the device showed when the user tapped. A report that was sent before a device change is now stale, also when it arrived first (finding 4).
5. Finding 4.
6. Throws: the writes are dropped, `ActionFailed` is emitted, no frame is sent. A `CancellationException` does the same, and the screen stays open. Blocks: finding 2, and `SceneThreadHeld` is emitted after `sceneTaskLimit` (read only). Opens another screen: there is no server call for it, a lambda can only change what its screen shows, and a later tap on the old node gives `TriggerIgnored`. Writes state its node reads: the next frame shows it under the same ID (contract test). Node gone: `TriggerIgnored`. The library writes no log, only events. Other screens are touched only through state they read.
7. A click inside a clickable node: only the inner action; on the ring around it, the outer one. A clickable node under a later sibling with no click, box or text: the sibling lets the tap through. Two quick taps: two triggers. Enter, Space and the accessibility click: one trigger each. While the next screen is pending: the action of the shown node, ignored by the producer if the newest frame no longer offers it (read only). A node that also scrolls: nothing, the producer sends no click for it (read only; documented).
8. An app from before this change: the `click` field was already part of the format, so it draws the node and sends no `Trigger` (read only, no old build run). 1,000 unknown triggers: at most 100 wait, at most 100 per second pass the budget, events are capped at 64. Time: finding 5.
9. Rules 5, 5b, 7a, 7b, `quickstart.md` and the T095 and T126 lines agree with the code. Gaps: finding 2 and the first nit.
10. Findings 1 and 3.

## Security rules

1 and 2, encryption: not touched. 3, validation of documents: decoding is unchanged. 4, versions: no wire change. 5, sessions: a trigger reaches only the open screen of its own session, and only an action of its latest frame. 6, unknown action ID: ignored and the session goes on. 7, handshake values: not touched. 8, logging: the library logs nothing, and events carry the action ID and the screen name. 9 and 10: no secret and no personal name in the added code.

## Checks of the task

1. The six briefs are covered by the diff. I found nothing outside their scope.
2. Callers followed: `resize`, `trigger`, `measured`, `applied`, `takeNewestSetup`, `DrawnNode`.
3. All probes were throwaway files and are removed.
4. Breaks on the head with `:producer:test :contract-tests:jvmTest`, each undone:

| Break | Failed |
|---|---|
| taps before setups | four `DeviceChangeTest` tests |
| collapse setups across a tap | themes test, queue "setups around taps" |
| full queue drops the setup | queue "one more and a setup" |
| `takeNewestSetup` drops taps | queue "newest setup" |
| read while a setup waits | "setup arrives while a tap runs" |
| no `yield` | "setup arrives while a tap runs", "starts other work" |
| no rise of the measuring context | seven device and resize tests |
| lambda with no snapshot | failing lambda test, contract "lambda that throws" |
| no render before a tap | disabled, effect and captured value tests |
| answer of `applySetup` dropped | none |
| `offered` accumulates | none |
| no click in the reader (contract only) | all four contract tests |
| each action runs once (contract only) | three contract tests |

5. Each commit, its changed modules' tests and detekt: all exit 0 except `ec42ad5` (finding 1). `5052904` changes only contract tests, which pass, and inherits the red producer test.
6. One line messages, no body or trailer, author and committer are the repository owner. No `!!`, wildcard import, `java.util.concurrent`, `synchronized`, `@Suppress` or em dash in the added lines.
7. Finding 2 and the first nit.

## Commands

`-I mirror.init.gradle` is an init script outside the repository that points Maven Central at its Google mirror.

| Command | Exit |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, a download from Maven Central failed |
| the same with `-I mirror.init.gradle` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (expected as root) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `:contract-tests:jvmTest --tests *RemoteClickContractTest --rerun`, 20 times | 0 each time |

Skipped: everything that needs a device or an emulator, so TalkBack and the tap indication were not looked at. The 20 loop is shorter than the 50 the contract brief asked of its worker.

## Open questions

1. Is finding 2 medium? I took yes, because documentation rule 8 asks for it and the harm reaches every session.
