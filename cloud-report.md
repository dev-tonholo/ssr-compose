PASS

# Review: #346 slice 3 repair

Head `2be7cf2`, base `fa3e2ce`, work branch `crew/346-part-3`. No critical, major or medium finding. Four minor findings. No phone and no emulator was used. All probes were throwaway code and were removed.

Paths start at `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/`.

## Findings

### 1. Minor, predates this change: a held document replaced by a pending one can still show in its old box

Where: `screen/PendingMeasure.kt:84` to `:102` (the slot is in use, so `precompose` gives nothing).

Case: a pending document is rejected and stays held. The next one is pending too and holds a card of 40 that an effect grows to 60. The host's layout composes and measures it, and the decision comes a frame later from the frame path. No written state is tracked there. If another thread takes the apply notification of the write, the decision uses the size of 40.

Proof: forced order (the card's effect starts a thread that calls `Snapshot.sendApplyNotifications()`, an apply observer sleeps 600 ms on it, the effect sleeps 100 ms).

| Order | Head `2be7cf2` | Base `fa3e2ce` |
|---|---|---|
| plain | report 60, `shown=false` | report 60, `shown=false` |
| forced | report 40, `shown=true` | report 40, `shown=true` |

The base does the same, so this delivery does not add it. I ran only the forced order, not a background loop on this path. It does mean that the new sentences in `design/R20-measuring-on-arrival.md` ("no decision and no report may depend on when a notification arrives") and in rule 3f ("The component is measured again first") do not hold on this path. Suggested: a follow-up item. By reading, the same slot in use also means that a pending document which directly follows a rejected one is not measured on arrival.

### 2. Minor: `ScreenApplied(shown = false)` can leave before its report

Where: `screen/PendingMeasure.kt:92` to `:95` and `:99` to `:103`.

Case: the sizes are dropped and no layout runs before the decision. With a host that is not measured this is every time: `[ScreenApplied(2, false)]`, and the report only when the host measures again. With a measured host and the background thread it happened in 1 of 3,000 rounds. Rule 3f says the consumer "sends what it measured and then `ScreenApplied`". By reading `producer/.../measuring/ReportApplier.kt`, a late report is still applied and the producer reads the screen again, so nothing stalls. The existing test "when a component grows from an effect" already expects this order. Suggested: one sentence in rule 3f.

### 3. Minor: the last off-screen tree is kept after its document is gone

Where: `screen/PendingMeasure.kt:47`.

Proof: after a confirmed pending document and then a settled one, `offScreen` still holds an `OffScreenTree` (read by reflection). It holds the old collector, its `AppliedDocument` and its sizes until the next pending document or the end of the screen. By reading, no decision uses it: `confirms` runs only after `canMeasure` and a slot with placeables, and dropping the sizes of a dead tree changes nothing. It is one tree, so the cost is memory only. Suggested: `offScreen = null` right after `release()` in `follow`.

### 4. Minor: no test fails without the live screen check in `confirms`

Where: `screen/PendingMeasure.kt:145` (`shown === this.shown`).

Proof: line removed, `./gradlew :consumer:jvmTest --rerun` exit 0. The same check in `canMeasure` is covered. Suggested: a test where the live screen changes during the two turns, or remove the line if it cannot happen.

## The five points

### 1. Old sizes, the earlier proofs on the head

"Without the rule" means the head with `forgetSizesBefore` switched off.

| Probe | Head | Without the rule |
|---|---|---|
| Forced order | `shown=false`, one report of 60 | report 40, `shown=true`, then 60 |
| Host that stopped measuring | `shown=false`, no report while gone, then 60 | report 40, later `shown=true`, then 60 |
| Background `Snapshot.withMutableSnapshot {}` loop, growing card, 3,000 rounds | 0 wrong, 0 reports of 40, 0 unanswered | 0 wrong, 0 reports of 40 |
| Same loop, matching card that writes state, 1,000 rounds | 0 wrong, 0 unanswered | 0 wrong |

My background loop does not reproduce the old fault even without the rule, so its zeros prove little. The forced order and the stopped host are the proofs that discriminate.

More paths, all right on the head:

- Two components, one writes state: both reported. With a host that is not measured, a matching document is answered `shown=false` and reported later.
- A component in a slot, two levels of slots, and a slot that the app measures but does not place: every component is reported again after its size was dropped. No component is lost.
- A component that grows only in its second measure: `shown=false` with 60.
- A frame rendered between the two turns (1, 2 and 3 renders): report 60, `shown=false`.
- A document replaced while the first is decided: covered by the existing test, which fails without `isPending`. The replaced held document is finding 1.

### 2. Order of the confirming size

Right. Confirmed on arrival with a report: size 40, `ScreenApplied(true)`, size 60. Confirmed with no report waiting (the card is shown and unchanged), grown before the draw and after the answer: `ScreenApplied(true)`, size 60.

### 3. Conflicts solved by hand

Nothing lost and nothing said twice. In `messages.md` and `SKILL.md` the added and removed lines are the same as on `crew/346-part-3-repair`. `SessionDocuments.kt` has one KDoc with both texts. `RecordingConnection.kt` keeps the `recorded` flow and `awaitRecorded` of slice 1 and adds only `screens` and `applied`. `messages.md:84` still says "after their reports leave" for the 2026-12-16 state and corrects it at the end of the paragraph.

### 4. `offScreen = null`

No use of a disposed tree that changes a result. It is kept: finding 3.

### 5. Cancellation inside `composeHeld`

Host not measured, with the action taken from the component's effect, at the first turn and one turn later: the screen leaves the composition, the screen becomes unavailable, the connection closes, a newer document arrives. In every case the component was disposed as often as it was created once the scene closed, and nothing threw. When the screen leaves or the connection closes, nothing is reported for the document.

## Checks

1. Item brief: the repair, both tests, the texts, the ADR move and the three groups are there. Groups in changed lines: 779 without the slice 2 commit (about 29 over the limit of the brief, the report says so), 1,177 and 206. Nothing outside the scope changed.
2. Callers and readers: followed through `follow`, `composeHeld`, `forgetSizesBefore`, the frame path of the collector and the producer's handling of the answer. See findings 1 and 2.
3. Probes: listed above.
4. Breaks, with `./gradlew :consumer:jvmTest --tests '*MeasureOnArrival*' --tests '*PendingMeasure*' --tests '*PendingHost*' --tests '*NotMeasured*' --rerun`. Each exited 1 with tests that match the break: `forgetSizesBefore` in `composeHeld` (1 test, live screen a frame behind), in `follow` (1, host stopped measuring), the `DisposableEffect` release (1), the `composeHeld` effect (2), no `yield()` (7), one `yield()` (1), no written state check (5), no `isPending` (1), always `subcompose` (10). The live screen check is finding 4.
5. Each commit, `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest --continue --no-build-cache --configuration-cache` with `--rerun` on the test tasks: `41d4217`, `e6250bb`, `ccf057e`, `e164629`, `a2095c1`, `0c07baa` and `2be7cf2` each exit 0.
6. Rules: no `!!`, wildcard import, `java.util.concurrent`, `synchronized` or `@Suppress` added. Commit messages are one line with no trailer.
7. Documents: the ADR paragraph is now under "Decision". The limits of the new sentences are finding 1.

## Commands on the head

| Command | Exit code |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (the run is root) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

Skipped: device tests and the phone run, `functionalTest`, and the 40 JVM runs of `ConfirmedShowContractTest`, which the review brief does not ask for.

## Open questions

- Should finding 1 block this delivery? Choice taken: no, the base behaves the same and only a forced order shows it.
