PASS

Review of `382-send-patches-session`: `feat/382/send-patches` at `069a158`, base `b83e9bb`. No critical, major or medium finding in the delivery.

## Read this before the join lands

Point 8 does not pass. On `crew/join-patches` at `baa92f3`, `./gradlew :contract-tests:check --rerun-tasks --no-build-cache --configuration-cache` exits 1, twice out of two, with 26 tests and 6 failed. `:producer:check` and `:consumer:check` exit 0 there.

The cause is in the test fixtures, not in the producer or the consumer. `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/RecordingConnection.kt:77` records a sent screen only for `ProducerMessage.Screen`, so the tests never see a patch. With a temporary change that puts each patch on the last recorded screen and records the result as a screen, `:contract-tests:jvmTest --rerun --no-build-cache` exits 0 with 26 tests and 0 failed. The change was undone. The contract tests are outside this item, so the task that writes them has to carry this before the join can be green.

| Class | Red test on the joined branch |
|---|---|
| `ChangingScreenContractTest` | given a shown screen, when a component enters while another always changes, then it is shown |
| `ChangingScreenContractTest` | given a shown screen, when a component changes once while another always changes, then it is shown |
| `ConfirmedShowContractTest` | given a slot component that grows from an effect, when its value changes, then content below is under it |
| `DeclinedUpdateContractTest` | given a ticker that changes size on every update, when the consumer declines, then one correction is shown |
| `UpdateWindowContractTest` | given a report held on a shown frame, when it is handled, then the acknowledgement follows the report |
| `UpdateWindowContractTest` | given a producer that changes faster than a slow frame clock, when frames flow, then two never wait |

Do not trust a later green run of that command without `--rerun-tasks`. After a failed run and a probe run, the same command with the original sources printed `BUILD SUCCESSFUL` with `:contract-tests:jvmTest FROM-CACHE`, and the restored XML results still held the 6 failures.

## Findings

Minor, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/ScreenOutbox.kt:31`. The waiting whole screen is encoded with `held.base`. A device that sends `PatchNotApplied(2)` and then `ScreenApplied(2, shown = true)` while the patch is still leaving gets `ScreenPatch(revision=2, base=2, nodes=[], lists=[])` in place of the whole screen. Proof: a probe that holds the first patch, sends both messages, then releases it. The next change came as a patch from 2. Only a device that breaks the rules can do this and only its own picture is wrong, but the design says the whole `Screen` follows. Fix: `encodeWaiting` passes `base = null` to the encoding, with one test for this order.

Nit, `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/internal/session/ProducerSessionPatchTest.kt`, the ten changes test. `assertContains(patch.toString(), "$counter")` can match a node id, a revision or a size. Compare the text of the `Text` node in the patch. From reading, not proven.

Nit, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/LiveScreen.kt`, KDoc of `measured`: "the latest revision the session gave a `Screen`" now also covers a `ScreenPatch`. The brief keeps `LiveScreen` unchanged, so this can wait.

## The points to look at first

1. The base is what the device shows. A throwaway test drove the real session with a simulated device: shows, declines, problems, a lost document, late, repeated and unknown revisions, reopen with either of two screens, viewport, device and font changes, app components with slots and reports, keyed rows that are added, removed and reordered, and a held connection. It checked each patch base against the shown revision, each patched and whole document against the frame of the scene, slot order included, and that a change still arrives at the end. 400 seeds of 100 steps passed (in three of four seeds a step could also process one more frame): 6,074 patches, 3,832 whole screens, 803 rightful `PatchNotApplied`. Not covered by it: scroll and switcher nodes, and the real consumer.
2. Order of events. No order was found in which the whole screen waits for ever, goes out twice, goes out for a closed screen or overtakes another message. `waitingWhole` is set only by an input, `encodeWaiting` runs after each input while `sending == null`, and screen events are read only after that. `OpenScreen`, `reject` and a second `OpenScreen` through `latestOpenWhileSending` all clear it first. `unheldVersion` ends the loop before it is sent, which is right. The one odd order is the minor finding.
3. Reports after the whole screen apply. Probe: patch r3, `PatchNotApplied`, whole r3, a report for r3, `ScreenApplied(3)`, then a patch from 3 with the reported height. The wait ends.
4. Hostile device. 5 patches with 6,000 `PatchNotApplied` each, for the patch in flight and another revision, gave 5 whole screens. 30,000 messages took 0.6 s in the test, client side included. Each one costs a decode and two constant time checks. At most one whole screen follows each patch.
5. Threads. `outbox` is used only by functions of `Conversation` that the `run` coroutine calls in turn: `receive`, `open`, `handleFrame`, `reject` and the loop. The only other coroutines there are the task watch and `connection.send`, and neither touches it. A temporary print showed encoding on the session's test dispatcher, not on the scene thread.
6. Memory. No state holds three documents. `HeldDocument` holds at most the base and the sent one. `waitingWhole` points at the same document object as the sent one, and the base is null then. It lasts only while the patch is leaving.
7. No test is needed for the call of `openingScreen` in `Conversation.open`, and none can be written that checks behaviour. A new `LiveScreen` has new node ids, so `changesBetween` returns null at the root. `waitingWhole` is always null when `open` runs. With `outbox.openingScreen()` replaced by `measurements.openingScreen()` there, `:producer:test` exits 0. What the call saves is memory: the old base would be held until the new screen is shown. The same holds for `forget()` in `clearScreen`.
8. Failed, see above.

## The checks of the review brief

1. The item is done. The ten tests exist, there are three commits, no session test assertion changed, and nothing outside the scope changed. `refusalFor` became private, which the worker's report does not mention.
2. Callers of each changed function were followed. See the points above.
3. Probes are described above. All were removed.
4. Each break below was run against `ProducerSessionPatchTest` and undone.

| Break | Result |
|---|---|
| no base | 9 tests red |
| `acknowledged` ignores `shown` | declined patch red |
| `patchNotApplied` drops `isPatch` | once, and whole or other revision, red |
| revision comparison dropped | whole or other revision red |
| waiting screen sent while `sending` runs | still leaving, and waiting screen, red |
| `PatchNotApplied` dropped while `sending` runs | still leaving red |
| `openingScreen` keeps the waiting screen | waiting screen red |
| `openingScreen` keeps the base | opened again red |
| patch bytes not added | size rule, and over the limit, red |
| window always has room | ten changes red |
| `latest` stays a patch after `PatchNotApplied` | green, no visible effect, as the worker says |
| `clearScreen` keeps the base | green, memory only, see point 7 |

5. Each commit alone: `./gradlew :producer:check --rerun-tasks --no-build-cache --configuration-cache` at `60a0a4f`, `5649dc0` and `069a158` exit 0. detekt is part of it.
6. Commit messages are one line with no trailer. No `!!`, no wildcard import and no `java.util.concurrent` in the difference.
7. The status line of the R20 design still says that no producer sends a patch. The texts are outside this item.

## Commands

Every Gradle command used an init script outside the repository for the Maven Central mirror.

| Command | Exit |
|---|---|
| `:producer:check` on each of the three commits | 0, 0, 0 |
| `:producer:test --tests '*ProducerSessionPatchTest' --rerun`, 20 times on `069a158` | 0, 20 times |
| `:contract-tests:check :producer:check :consumer:check --configuration-cache` on `baa92f3` | 1 |
| `:contract-tests:check --rerun-tasks --no-build-cache` on `baa92f3`, twice | 1, 1 |
| `:contract-tests:jvmTest --rerun --no-build-cache` on `baa92f3` with the fixture change | 0 |
| `:producer:check :consumer:check --rerun-tasks --no-build-cache` on `baa92f3` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |

The full build was not run, as the prompt says. Nothing ran on a device.
