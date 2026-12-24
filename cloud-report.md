# Briefs for the rest of #387 and for #384

Eight briefs are in `briefs/`. Base read: `main` at `fb75ea90`. Read only: no Gradle command ran, no test was written, no product code changed.

`feat/387/read-remote-clicks`, `feat/387/draw-remote-click` and the branch of #105 were not on origin when this run ended. The briefs use the names from their briefs and say that the code wins. `feat/486/scene-task-watch` and `perf/343/send-off-main` were on origin, and their diffs were read.

## Order and waiting

| # | Brief | Waits for | Size, estimated lines |
|---|---|---|---|
| 1 | `387-session-trigger` | #486, #105, `feat/387/read-remote-clicks` | 550 |
| 2 | `387-send-trigger` | `perf/343/send-off-main`, `feat/387/draw-remote-click` | 300 |
| 3 | `387-contract-test` (settles T126) | 1, 2 | 200 |
| 4 | `384-producer-switcher` | `feat/387/read-remote-clicks` | 550 |
| 5 | `384-consumer-draw` | `feat/387/draw-remote-click` | 500 |
| 6 | `384-session-switched` | 1, 4 | 500 |
| 7 | `384-send-switched` | 2, 5 | 300 |
| 8 | `384-contract-test` (settles T127) | 6, 7 | 200 |

1, 2, 4 and 5 can run side by side once their bases are there. 6 and 7 can run side by side.

A base that joins several branches does not exist by itself. Each brief names what the base must hold and how to check it. The prompt must name the commit.

## Files that two briefs share

All paths are under the module's `src/main` or `commonMain` package.

| Files | Briefs | Which goes first |
|---|---|---|
| `Conversation.kt`, `OpenedScreen.kt`, `LiveScreen.kt`, `MeasuringEventQueue.kt` | 1, 6 | 1 |
| `ConsumerSession.kt`, `SsrScreen.kt` | 2, 7 | 2 |
| `Measurements.kt`, `Conversation.kt`, `OpenedScreen.kt` | #105, 1 | #105 |
| `ScreenReader.kt`, `ClickReading.kt` | `387-read-remote-clicks`, 4 | the read brief |
| `DrawnDocument.kt`, `RemoteClick.kt` | `387-draw-remote-click`, 5 | the draw brief |

The briefs also edit nearby lines of `contracts/messages.md` and `contracts/producer-api.md`. Expect small conflicts there between 1, 2 and 4.

## What exists of the switcher

Built:

- `core`: the node (`core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/DocumentNode.kt:100-129`), its checks (`.../document/internal/SwitcherChecks.kt:7-30`, `DocumentTreeChecks.kt:9-18`), `Click.Local` (`.../document/Click.kt:25`) and `Switched` (`.../message/ConsumerMessage.kt:80`), each with codec tests.
- `consumer`, all under `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/`: draws the `selected` variant (`document/DrawnDocument.kt:78`), reconciles all variants (`document/DocumentReconciler.kt:80`, `:152`), checks them as measurable (`document/MeasurableDocument.kt:40`, `:85`), and counts only the selected one as drawn (`screen/PlacedProblems.kt:44`). One device test: `consumer/src/androidDeviceTest/.../document/DocumentSwitcherTest.kt:39`.
- `producer`: only walks over a `Switcher` it never builds (`internal/session/Measurements.kt:75`, `internal/measuring/ReportApplier.kt:241`).

Not built:

- `LocalSwitcher`, `switchTo`, reading them, and refusing an app component in a variant.
- The device's choice, `Click.Local`, and sending `Switched`.
- The session: `Switched` is ignored (`producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Conversation.kt:155-160`).
- A contract test.

## What in the design no longer fits, or was never said

The design here is ADR 0018 and the `Switcher` parts of R20.

| Sentence of the design | Against | Result |
|---|---|---|
| "drawn above the nodes after it" | The consumer places nodes in nested `PlacedNodes`, and order is only among siblings. | A switcher in a card is painted under what follows the card. Brief 5 raises the switcher and its ancestors. |
| "in a fixed box of the largest variant's size" | Each child gets the fixed size the producer gave it (`PlacedNodes.kt`, `measureLaidOut`). | No bigger box can be made without measuring again. The variant overflows the sent box instead. Whether Compose delivers taps there is not checked. |
| "a larger variant can cover the content below it" | A scroll clips at its viewport, and its content size is the producer's. An app component may clip its slot. | Overflow can be cut off until the new document arrives. |
| Same | Only rows near the viewport are placed (T141, `ScrollWindow`), from the sent boxes. | An overflowing row just outside that band might not be drawn. Not checked. |
| "The producer ... sends a new revision", "one round trip later" | One frame is in flight (ADR 0039). | The new document waits for the acknowledgement of the frame in flight. |
| Same | App components are measured on the device (ADR 0031). | A switcher inside a slot changes the size of the slot content, so the component is pending. It can take a second round. |
| "The device keeps its choice by switcher id across updates" | Ids are the producer's semantics ids. | A new conversation must drop the choices. The design does not say it. Brief 7 does. |
| "`Switched` counts against the trigger limit" | The budget is now shared with unreadable frames and font changes (`Conversation.kt:69-76`). | Still works. Held switches need a bound, so brief 6 holds only ids of the latest frame. |
| `LocalSwitcherScope.switchTo(variant): Modifier` (R20) | `Modifier.switchTo(variant)` (ADR 0018, `contracts/producer-api.md:65-78`) | They differ. Question 1. |

Confirmed sizes and "only the rows that changed" (#554) need no change to the design: a variant holds no app component, and a changed hidden variant only makes its switcher a new node.

## Questions for the owner

Each has the choice the briefs took.

1. What is the shape of `switchTo`? Taken: a member extension, `Modifier.switchTo(variant)` inside `LocalSwitcherScope`, as the contract's example writes it.
2. How far is "drawn above the nodes after it"? Options: siblings only, the switcher and its ancestors, or an overlay layer over the screen. Taken: ancestors. An overlay would leave the node tree and is a new design.
3. `Click.Local` has no label and no role, so a screen reader hears less than for a remote click. Advice: add both before the first release, while contract 1 may change in place (ADR 0019). Not in these briefs.
4. A node with both `switchTo` and `clickable`: taken, the local click wins. The other option is to refuse the screen.
5. A background, border, scroll, click or semantics on the switcher's own modifier: taken, the screen is refused, as for `TextWithDecoration`.
6. A hidden variant loses its scroll position on the device. Taken: accept it.
7. An unknown switcher or variant is reported as `MessageRefused`. Advice: keep it, and add an event only when somebody needs one.
8. Brief 1 renders the scene between two triggers also while a frame is in flight, so that the newest lambda runs. ADR 0039 says the producer renders only when it may send. Advice: accept it and add a line to the ADR.
9. What should a `CancellationException` thrown by the app's own lambda do? Today's plan throws it again, which may stop the screen with no report. Advice: report it as `ActionFailed` when the session itself is not cancelled. Brief 1 asks the worker to report what happens.
10. Rule 6 says oversized trigger arguments are refused "without being decoded". The codec decodes first. Advice from the triage: change the rule and leave the guard to the frame limit (T088). Brief 1 refuses any argument of a remote click.
11. Brief 2 keeps at most 32 taps waiting and loses the newest beyond that. Brief 1 refuses action IDs over 32 characters and queues at most 100 triggers. These three numbers are choices of this run.

## Out of date

- `design/R20-server-rendered-content.md` calls the event `onScreenNotSendable`. Events are a flow now (ADR 0034).
- `contracts/producer-api.md:83-85` still says `sceneTaskLimit` is not built. #486 changes that.

## Skipped and noticed

- Callbacks of app components (T065 to T068 beyond the click) have no brief, as asked.
- Two points rest on Compose behaviour nobody ran: that `render()` after `sendApplyNotifications()` recomposes between two triggers (brief 1), and that a child outside its parents takes taps (brief 5). Both briefs say to stop if not.

## Commands

| Command | Exit |
|---|---|
| `git fetch origin crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs` | 0 |
| `git fetch origin` | 0 |
| `git log fb75ea90..origin/feat/387/read-remote-clicks` (the branch is not there) | 128 |
| `git push` of this branch, after each group of briefs | 0 |
