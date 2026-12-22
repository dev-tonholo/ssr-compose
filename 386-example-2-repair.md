Crew role: worker · Dispatched by: engineering-manager · Item: #386 (example 2 as a contract test: two comments of the review bot)

# Goal and why

Pull request #481 runs example 2 of R20 through the producer and the consumer. The review bot found two places where the test does not hold the example. Both are right. Fix the test so it fails when the example and the code part ways.

# Size

Small: one test file.

# Skills

`build-and-verify`, before the first Gradle command.

# Base

Branch `test/386/example-two`, head `d6f3a20f`, two commits on `main` at `32636dd5`:

- `9d80a15f` `test(contract): run the one-component example through both sides`
- `d6f3a20f` `docs(spec): give the example components the height they are offered`

Your branch: `crew/386-example-2-repair`, made from that head. Fold the fix into the first commit with `git commit --fixup=9d80a15f` and `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 32636dd5`. It ends with the same two commits and messages.

# Facts

- The test: `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/FirstScreenContractTest.kt`, `given R20 example two, when the consumer measures the component, then the text below it moves into place`, and the composable `ExampleTwo` in the same file.
- The example: `specs/001-consumer-catalog-bridge/research.md`, "Example 2: a screen with one app component". The screen is 411.4 by 843.4 dp with a padding of 16 dp, so what is inside is offered 379.4 by 811.4 dp. The `Component` has `maxWidth` 379.4 and, after your base's second commit, `maxHeight` 811.4. The `Text` has x 16.0, y 152.0, width 379.4, height 20.0.
- `ExampleOne` in the same file gives its text `Modifier.fillMaxWidth()`.

# What to change

1. `ExampleTwo`: its `ScaledBasicText` gets `modifier = Modifier.fillMaxWidth()`. The test asserts the width of the shown text: 379.4 dp.
2. Before the test sends its measurement, it asserts what the decoded pending component offers: `maxWidth` 379.4 and `maxHeight` 811.4. Take the numbers from the example, as constants with names that say what they are. Compare with the tolerance the file already uses for such numbers, if it has one. If the value on the wire is not exactly 811.4, say in the report what it is and why.
3. Compare every other field of the two nodes of the example with what the test checks: the text's height, size, weight and colour, the component's id in the measurement. Add a check only where the example states a value that the test leaves out and that the library decides. Say in the report which ones you left out and why.

# Proof

Write the new assertions first and show that the width one fails before `fillMaxWidth()` is added. Then break the consumer or the producer once, so that `maxHeight` reaches the test as null, and show that the new assertion fails. Undo it.

# Commands

- `./gradlew :contract-tests:jvmTest --tests '*FirstScreenContractTest'`
- `./gradlew :contract-tests:check`
- `python3 .ai/scripts/check-links.py`
- The full check of the common rules is not needed: only test code changes.

# Out of scope

Examples 1 and 3, `research.md`, `messages.md`, library code.

# When stuck

If the example and the library disagree on a value, do not change the example. Report the value, the code that makes it, and stop there.
