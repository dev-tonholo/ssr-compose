PASS

# Review of 387-draw-remote-click

Head `21caefdd`, base `fb75ea90`, one commit. No critical, major or medium finding.

## Findings

### 1. Minor, partly a question: a clickable text has two semantics nodes with a role

`consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/DrawnDocument.kt:65-70`

The click sits on `NodeBox` and `nodeSemantics` sits on the inner `DocumentText`. A `Text` with a remote click and semantics becomes two nodes. A `Box` becomes one.

The case is likely once the producer sends clicks: `readSemantics` takes `SemanticsProperties.Role` from the same config that `clickable(role = ...)` writes, so `click.role` and `semantics.role` will both be set.

Probe, with `click.role = Switch`, `semantics.role = Tab`, a description and a heading:

| Node | Unmerged tree |
|---|---|
| `Box` | one node: Role=Tab, OnClick "Go", description, heading |
| `Text` | parent: Role=Switch, OnClick "Go". Child: Role=Tab, description, heading, text |

The merged tree has one role on each. So the two kinds also disagree on which role wins: `semantics.role` for a `Box`, `click.role` for a `Text`. With equal roles, which is what the producer would send, the disagreement cannot show. I could not check what TalkBack says for the two-node case (no device). Treat that part as a question.

Suggested fix: when the `Text` has a `Click.Remote`, apply `nodeSemantics` on the `NodeBox` modifier before `remoteClick`, and not on `DocumentText`. Or check it with TalkBack when T126 makes the producer send clicks.

### 2. Nit: the indication paints outside rounded corners

`DrawnDocument.kt:61-62`. Probe: a 100 dp box with a 40 dp corner radius. At pixel (2, 2) alpha is 0.00 idle and 0.30 while pressed. Plain Compose `background(shape).clickable` does the same, the document says nothing about clipping, and the brief asked for the default indication. No change asked.

## Note for the next brief

`LocalRemoteClick` is a `staticCompositionLocalOf`. The session must provide a remembered function. A new lambda on each recomposition would recompose everything under the provider.

## The points to look at first

1. Tap area. A 100 dp box took taps at (101, 101) and (199, 199) and not at (99, 150) or (201, 150). A 50 dp box with a 200 dp child did not take a tap on the overflow, the same as plain Compose. With a touch pointer, a 20 dp box also takes a tap 5 dp outside it and not 20 dp outside, which is Compose's minimum touch target. A document has no padding field, so padding is already part of the box. Corner shape: see finding 2.
2. Screen reader. Merged tree: one click label and one role per node, and child texts are read with a clickable box. Unmerged tree: see finding 1.
3. No click. `remoteClick` returns the same modifier, so there is no new modifier or layout. There is one more small composable call per `Box` and `Text`.
4. Default. The local does nothing by default. The producer sends no click today (`ScreenReader.toBox` sets none), so shown screens do not change. `Click.Local` returns early.
5. Only the click changes. The probe counted 13 composable bodies for `a` to `b`, `a` to none and none to `a`, with 5 rows and with 40 rows. Only the root and the changed box ran `DrawnNode`. An equal document ran none.
6. Scope. `git diff --stat fb75ea90..21caefdd` shows three source files and one test file, all under `consumer/internal/document/`.

## The checks of the task

1. Each line of the item brief is done. Signatures of `DrawnDocument` and `DrawnNode` are unchanged. Nothing outside the scope changed.
2. Callers of `DrawnNode` are `DrawnDocument`, `DrawnChildren` and `MeasuredTree.SlotNode`. All pick up the local from the composition. Slot content and a click inside a scroll have no test, as the worker said. I did not run them either.
3. Probes were a throwaway `ZzProbeTest.kt`, removed afterwards. `:consumer:jvmTest --tests '*ZzProbeTest'` exit 0.
4. `:consumer:jvmTest --tests '*DrawnClickTest'` once per break, each undone, each exit 1:

| Break | Tests that failed |
|---|---|
| no `remoteClick` on `Box` | box tapped, label and role, action changes |
| no `remoteClick` on `Text` | text tapped |
| no `onClickLabel` and `role` | label and role |
| `null` clickable | no click, label and role |
| `remember { click.action }` | action changes |

5. There is one commit, so the full check on the head covers it. It includes `:consumer:detekt`.
6. One line commit message, no trailer. No `!!`, no wildcard import, no `java.util.concurrent`, no line over 120 characters, no em dash. The two comments are short KDoc.
7. `contracts/messages.md` still says a tap does nothing, which stays true. I found no document, ADR or task that this change makes wrong.

## Commands on `21caefdd`

| Command | Exit |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The only failed test is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which fails because the machine runs as root. `consumer:jvmTest` ran 704 tests, `consumer:testAndroidHostTest` 515 and `contract-tests:jvmTest` 25, with no failure.

Maven Central answered 429 on the first run. Every later Gradle command used `-I` with an init script outside the repository that adds the Google mirror.

## Skipped

No phone or emulator. Nobody looked at the indication, a tap or TalkBack on a device.
