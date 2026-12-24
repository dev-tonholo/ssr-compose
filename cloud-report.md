PASS

# Second look at #82 (82-recheck-review)

Branch `fix/82/name-every-required-slot`, head `461c9d98`, base `b4d22e86a` (still the tip of `main` when this was written).

## Findings

None of these blocks.

- minor, question, `specs/001-consumer-catalog-bridge/spec.md:265`: the second commit edits FR-036. The item brief does not list `spec.md`, and `.ai/agents/system-architect.md:36` says product requirements belong to the owner. The new words match what the code does. If the owner did not approve this line, take it out of the commit.
- nit, `specs/001-consumer-catalog-bridge/spec.md:265`: "says why it is not supported yet" replaced "says why the slot is not supported yet". "It" now reads as the composable. Suggested: "says why such a slot is not supported yet".
- nit, `crew/report-82-name-every-required-slot`: the worker's report still names head `2c7fb14` and base `fb75ea90`. It does not cover the changed test source or the `spec.md` line.

## The three points

1. The medium finding is fixed. With `accepts == SlotAccepts.Producer -> BridgeParameterKind.ActionOfText` added to the slot branch of `BridgeParameterMapping.kt`, `BridgeSlotsTest` fails at `BridgeSlotsTest.kt:46` (exit 1). With the brief's break, `-> null`, it fails too (exit 1). On the head it passes.
2. The words now say "each such slot" in `research.md:207`, `research.md:227`, `producer-api.md:99` and `spec.md:265` (see the findings). `spec.md:141` still says "the composable and the slot"; it is the owner's line and is not a finding.
3. With one slot the message is word for word what it was. The old and new string parts join to the same text. `UnplaceableExpectation.kt`, `UnplaceableComponentTest` and `UnplaceableBridgeRunTimeTest` are unchanged and pass. Changing the single form to "slots 'x' receive" makes them fail (exit 1).

## Check

1. Brief: two commits with the asked messages, the two tests and the two documents. The added test for two slots uses the brief's text. `tasks.md` is unchanged. The one file outside the brief is `spec.md`.
2. Readers of the change: `UnplaceableComponent.messageOf` is used by `UnplaceableBridgeMarker.kt` and `BridgeBodyGenerator.kt`, which only pass the text on. With no required slot with arguments it still returns null. A throwaway compile test with two such slots gave "its required slots 'header' and 'body' receive arguments" on both the call and the reference (exit 0, test removed).
3. No suspected fault needed more proof than the above.
4. Breaks, each undone, each `./gradlew :compiler-plugin:test --tests ...`:
   - `ActionOfText` for a producer slot: exit 1, `BridgeSlotsTest` fails.
   - `null` for a producer slot: exit 1, `BridgeSlotsTest` fails.
   - `.take(n = 1)`: exit 1, both `UnplaceableMessageTest` cases fail.
   - single form written as plural: exit 1, `UnplaceableComponentTest` and `UnplaceableBridgeRunTimeTest` fail.
   The expected messages are written by hand in the tests.
5. `./gradlew :compiler-plugin:test :compiler-plugin:detekt --configuration-cache` exit 0 on `33f9c851` and on `461c9d98`. On the head it was run again with `--rerun` on both tasks, exit 0.
6. Both commit messages are one line with no trailer. No finding on names, imports or comments.
7. See the findings. No other text in `specs/`, `docs/` or `.ai/` is made wrong by the change; `quickstart.md:163` speaks of one slot and stays true for one.

## Full check on the head

| Command | Exit | Failed tests |
|---|---|---|
| `./gradlew build --continue --configuration-cache` | 1 | `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (known, the run is root) |
| `./gradlew -p build-logic test` | 0 | none |
| `python3 .ai/scripts/check-links.py` | 0 | none |
| `python3 .ai/scripts/sync-agents.py --check` | 0 | none |

The 62 functional tests passed in that build.

Earlier tries of the build failed on dependency downloads (404 and 429 from Maven Central, also through the plugin portal). The passing run used an init script outside the repository that puts Google's mirror of Maven Central and Google Maven first. It was placed in the Gradle user home and in the TestKit home, which is `gradle-plugin/build/tmp/functionalTest/work/.gradle-test-kit`. No file of the repository changed.

No device or emulator check ran: there is none here, and no rendering changed.
