Crew role: worker · Dispatched by: engineering-manager · Item: #346 (a contract test that fails when the machine is busy)

# Goal and why

`ConfirmedShowContractTest`, "given a home tick with unchanged size, when confirmed, then producer sends one Screen", failed once in a full build of `main`'s library code on a busy machine. It can stop the checks of any pull request. Make it wait for what it checks.

# Base

`main` at `32636dd5`. Your branch: `test/346/await-acknowledgement`.

# Facts

- The failure: expected `[ScreenSent(3), MeasuredReceived(3), AppliedReceived(3)]`, got the first two only.
- The cause, found by reading: the test asserts right after `runCurrent()`, which only runs the test's own scheduler. The producer serves on `Dispatchers.Default` (`ProducerSession.serve`), and `RecordingConnection` records there, on another thread. On a busy machine the last message is recorded a little later. Prove this before you change anything: make the record of `ScreenApplied` late on purpose in `RecordingConnection`, see the same failure, and undo it.
- Files: `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ConfirmedShowContractTest.kt` and `RecordingConnection.kt`.
- `RecordingConnection` uses a synchronized Java list. The project rule asks for coroutines, so a `MutableStateFlow<List<Exchange>>` with `update` fits, and lets a test suspend until something was recorded.

# What to change

1. `RecordingConnection` keeps `exchanges` as it is for its callers, and gets one suspending way to wait until a given `Exchange` was recorded.
2. The test waits for `AppliedReceived` of the last revision, and then compares the whole list, as today. The comparison must still fail when a second `Screen` was sent before that acknowledgement, or when the order is wrong. Say in the report what it can no longer see, if anything: a second `Screen` that the producer sends after the acknowledgement. If the old test could see that one, keep it seen, without a fixed wait in real time.
3. Look at every other test in `contract-tests` that reads `recording.exchanges` or another value written on a producer thread right after `runCurrent()`. Fix the ones with the same fault, and list the ones you judged safe, with the reason.

# Proof

- With the late record from the facts above in place, the old test fails and the new one passes. Undo the late record.
- Break the producer or the session so that a second `Screen` is sent for the tick, and show that the test still fails.
- Run the class 50 times in a row with all cores busy (one busy loop per core in the background, which you stop at the end), and give the count of failures. Do the same once for the old test.

# Commands

- `./gradlew :contract-tests:jvmTest --tests '*ConfirmedShowContractTest' --rerun`
- `./gradlew :contract-tests:jvmTest :contract-tests:detekt`
- The full check of the common rules is not needed: only a test module changes. Run `./gradlew :contract-tests:check` instead.

# Commit

`test(contract): wait for the acknowledgement before comparing the messages`. One commit, or two if the change of `RecordingConnection` reads better alone.

# Out of scope

Production code, the rules the test checks, other modules. Another open branch adds two lists to `RecordingConnection` later, so keep the change there small.
