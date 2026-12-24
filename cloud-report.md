# Triage of user story 3 (T060 to T069, T126)

Base: `main` at `fb75ea90`. Read only. Nothing was built or run, so every statement comes from reading code and documents.

## Result

- Four parts can start now. Their briefs are in `briefs/`.
- #387 cannot be finished yet. The producer part that connects `Trigger` waits for #486 (`LiveScreen.kt`). The consumer part that sends it waits for #343 (`ConsumerSession.kt`).
- #387 needs neither `Callback` (T065) nor an owner decision. A remote click has no arguments, so only the click part of T067 and a small part of T068 are needed.

## Tasks

Paths are short: `producer/...` is `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`, and the same for `consumer` (in `commonMain`), `compiler` and `catalog-model`. Sizes are changed lines, estimated.

| Task | Title | State | What exists | What is missing | Blocker | Files that change | Size |
|---|---|---|---|---|---|---|---|
| T060 #65 | Compile tests for callbacks | open | `catalog-model/.../model/Parameter.kt:33-45`; `compiler/producer/BridgeParameterMapping.kt:14` takes only a required `(String) -> Unit` | checker tests, bridge tests, conversion tests | checker part: none. Bridge part: T065 (`Callback`, question 1), #52 | `compiler-plugin/src/test/.../consumer/CallbackKindsTest.kt`, `producer/BridgeCallbacksTest.kt` | 600 |
| T061 #66 | Test actions on the producer | open | `ProducerSessionTest.kt:411` sends a `Trigger` and expects nothing | all tests; they go with T067's code | #486, T065 | `producer/src/test/.../ActionsTest.kt` | 500 |
| T062 #67 | Test callbacks on the consumer | open | `consumer/internal/read/ComponentCall.kt:12` holds `callbacks` | `placed.callback`, `CallbackTest.kt` | #343, question 2 | `consumer/src/commonTest/.../CallbackTest.kt` | 200 |
| T063 #68 | Contract test | open | `contract-tests/src/jvmTest/.../ContractSupport.kt` serves a real pair | `CallbackContractTest.kt` | T067, T068 | `contract-tests/src/jvmTest` | 150 |
| T064 #69 | Callback kinds in checker, fragment writer, renderers | partly done | the catalog files write callbacks (`catalog-model/.../bundle/mapping/ParameterMapping.kt:22`); `compiler/consumer/ParameterKindMapper.kt` rejects function types | checker (brief `69-describe-callbacks`), renderers | renderers: T068, #59. Checker: none | `compiler/consumer/` | 400 now |
| T065 #70 | Remote actions and `Callback` | partly done | `producer/RemoteAction1.kt:8`; `producer/ConsumerComponent.kt:27` has `actions: Map<String, RemoteAction1<String>?>` | four interfaces (brief `70-remote-action-types`), `Callback`, value readers, new `ConsumerComponent` | interfaces: none. The rest: question 1, and #52 for the bridge body it breaks | `producer/`, `producer/internal/hole/`, `compiler/producer/ir/` | 120 now, 500 later |
| T066 #71 | Callback parameters in bridge creation | open | one-text callback only (`compiler/producer/BridgeParameterMapping.kt:14`) | all kinds, conversion | T065, #52 | `compiler/producer/` | 600 |
| T067 #72 | The session's actions | open | `producer/internal/session/TriggerBudget.kt`; events in `producer/ProducerEvent.kt:33-46`; `producer/internal/session/Conversation.kt:158` ignores `Trigger`; `ScreenReader.kt:170` sends `callbacks = emptyMap()` | IDs, finding and running, events, limits, size limit | #486 (`LiveScreen.kt`); T065 for component callbacks; question 3 for the size limit. The snapshot run is in brief `387-read-remote-clicks` | `Conversation.kt`, `OpenedScreen.kt`, `LiveScreen.kt`, `producer/internal/measuring/MeasuringEventQueue.kt`, a new `session/Triggers.kt` | 700, in two parts |
| T068 #73 | Send triggers from the consumer | open | `core/.../message/ConsumerMessage.kt:47` has `Trigger` | sending, `callback` | #343 (`ConsumerSession.kt`, `ReportQueue.kt`); question 2 for `callback` only | `ConsumerSession.kt`, `SsrScreen.kt`, `PlacedComponentScope.kt` | 400 |
| T069 #74 | Extend the samples | open | catalog 1 samples | `CounterCard`, `NameField`, catalog 2, V2 screens | T066, T068, #49, #50, #52 | `samples/` | 500 |
| T126 #387 | Remote clicks on server nodes | open | `ScreenReader.kt` keeps a node with `OnClick` but sends no click; `core/.../document/Click.kt:11-24`; the consumer ignores `click` (`consumer/internal/document/DrawnDocument.kt`); T122 is done | reader, run, `Trigger`, drawing, sending, contract test | parts 1 and 2: none. Wiring: #486 and #343 | see "The way to #387" | 400 + 180 now, about 500 later |

## The way to #387

1. `briefs/387-read-remote-clicks.md`: the reader sends the click, and internal functions find and run it. Can start now.
2. `briefs/387-draw-remote-click.md`: the consumer draws it tappable. Can start now, in parallel with 1.
3. After #486 merges, and after 1: the session handles a `Trigger` with no arguments for a remote click. It takes one unit of `TriggerBudget` (else `TriggerDropped`), passes the ID to the open screen through `MeasuringEventQueue`, and the screen finds it on the scene thread among the IDs of the latest document it sent, runs it with `runInSnapshot`, and emits `TriggerIgnored` or `ActionFailed`. Arguments that are not empty give `TriggerRefused`.
4. After #343 merges, and after 2: `ConsumerSession` provides `LocalRemoteClick` through `SsrScreen` and sends `Trigger`.
5. After 3 and 4: the contract test (R20 example 1, tap, new revision). It settles T126.

Steps 3 and 4 do not share a file and can run at the same time.

## Briefs, in the order to start them

1. `briefs/387-read-remote-clicks.md`
2. `briefs/387-draw-remote-click.md`
3. `briefs/70-remote-action-types.md` (after 1, both edit `contracts/producer-api.md`)
4. `briefs/69-describe-callbacks.md`

1, 2 and 4 can run at the same time. 3 and 4 both edit different lines of `tasks.md` (T065 and T064).

## Questions for the owner

1. What is the public shape of `Callback` and its value readers? `producer-api.md` and `data-model.md` call it a sketch.
   - A. `class Callback(val arguments: List<ValueKind>, val convert: (List<DataValue>) -> () -> Unit)`, with readers as extensions on `List<DataValue>`: `text(index)`, `whole(index)`, `decimal(index)`, `flag(index)`, `entry(index)`, `bytes(index)`, `list(index)`, all `@InternalSsrComposeApi`.
   - B. The same class, with a receiver type of its own (`CallbackValues`) that holds the readers.
   - Advice: A. It matches the sketch and the list helpers in `ListValues.kt`, and it adds no type.
2. What is the shape of `placed.callback`? The contract shows only `placed.callback("onPayClick")` for no arguments, and T062 says an absent callback falls back to the composable's default.
   - A. One name per count of arguments (`callback`, `callback1` to `callback4`), each with an `OrNull` twin as the other kinds have.
   - B. One name, `callback`, overloaded by the number of type arguments. Whether Kotlin resolves this without ambiguity is not checked.
   - Advice: try B in a small experiment first, else A.
3. Rule 6 of `messages.md` refuses trigger arguments over 1 MB "without being decoded". `Conversation.decode` decodes the whole frame before anything knows it is a `Trigger`.
   - A. Check the size after decoding, and leave the guard before decoding to the frame limit (T088). Change rule 6.
   - B. The codec reads the message type first. This changes `core`.
   - Advice: A.
4. #486 holds `LiveScreen.kt`, and step 3 of the way to #387 needs it. Should #486 wait for step 3? Advice: no, #486 is already being built. Start step 3 as soon as it merges.
5. May an app mark an optional callback as `(() -> Unit)? = null`? It is common Compose code, and the catalog has no nullable callback. Choice taken in brief 69: it keeps failing. Advice: accept it later as `required = false`.
6. A node that both scrolls and is clickable has no field for its click. Choice taken in brief 387 part 1: the click is left out, as today. Advice: refuse such a screen, or give `Scroll` a click.
7. FR-004 of `spec.md` names plain values, choices and bytes as callback arguments, not lists. `catalog-bundle.md`, T060 and T066 allow lists. Choice taken in brief 69: allow lists, as the contract does.

## Lines of `tasks.md` and issues that are wrong or out of date

- T126 (and line 354): "depends on T067 and T122" should say it depends on the part of T067 that runs a trigger with no arguments, and on the consumer's sending of `Trigger`. It names no consumer drawing or sending. It should name `consumer/internal/document/` and T068.
- T064: "Add callback kinds to the ... fragment writer" is not needed. The fragment writer writes them already.
- T067: `<producer>/internal/Actions.kt` should be `<producer>/internal/session/Triggers.kt`, as `design/T051-producer-and-session.md:49` says.
- Issue #68 names `androidHostTest`. `tasks.md` says `jvmTest`, which is where the contract tests are.
- Issues #66 and #72 name observer callbacks (`onTriggerIgnored`, `onActionFailed`) and `internal/Session.kt`. Events are a flow (ADR 0034), and the file is `internal/session/Conversation.kt`. `research.md:178` also still says `onTriggerRefused`.

## Commands

| Command | Exit |
|---|---|
| `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs` | 0 |

No Gradle command ran, since this task only reads. No tests were written, so there is no red output. The GitHub API answered, so the issue texts were read.

## Noticed and not changed

- Semantics ids are sequential, so an app could guess the ID of a lambda it was never sent. Brief 387 part 1 makes the finder take the offered IDs, and step 3 must pass the IDs of the latest document.
