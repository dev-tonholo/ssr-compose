Crew role: worker · Dispatched by: engineering-manager · Item: contract-harness-teardown (a contract test that fails now and then on `main`)

# Goal and why

`ChangingScreenContractTest`, "given a shown screen, when a component changes once while another always changes, then it is shown", failed once in a full check with `ClosedSendChannelException` from `InMemoryConnection.send`, and passed in three reruns on the same commit. Every branch of the crew runs this test, so each failure costs a rerun and somebody's time. After this change it cannot fail for that reason.

# Size

Small: a few lines in one test helper. No product code.

# Skills

`build-and-verify` before the first Gradle command. Follow the coroutine rules in `common.md`.

# Base

`main` at `fb75ea90`. Branch: `test/contract-harness-teardown`.

# Facts

- The helper is `runProducerScreen` in `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/`. It launches `producer.serve(connection = recording)` on `Dispatchers.Default`, so the producer sends on a real thread while the test's own thread takes the scene down.
- Its `finally` calls `client.close()`, then `serving.cancel()`, then `server.close()`. Between the first two the producer can be in the middle of `send`, which then throws `ClosedSendChannelException`. `serving` is a child of the test, so the test fails. In this test class a component changes with every screen, so the producer is nearly always sending.
- Only turning the first two lines around is not enough. A coroutine that is being cancelled and then ends with another exception still gives that exception to its parent. So the producer must have ended before the connection is closed.
- `withSession` in `ContractSupport.kt` and `withClient` in the producer's test fixtures have the same order of lines, but there the producer runs on the test's own dispatcher and nothing can run between two of those lines. They are right as they are. Do not change them.

# What to do

1. Show the failure first. Put a `Thread.sleep(50)` right after `client.close()` for a moment and run `ChangingScreenContractTest`. It must fail with the same exception. If it does not, stop and report what you saw.
2. In the `finally` of `runProducerScreen`, cancel `serving` and wait for it before anything is closed. The wait must also happen when the test itself was cancelled, as the block with `NonCancellable` does today. Keep what the comment above the function promises: the main dispatcher is reset only after all work of the scene and of the producer has finished.
3. Put the same sleep between every two steps of the new `finally`, one place at a time, and run the class. It must stay green each time. Take the sleeps out.
4. Look for other tests that serve a producer on a real dispatcher and close the connection before the producer has ended (`grep` for `Dispatchers.Default` and `Dispatchers.IO` in `contract-tests/src`, `producer/src/test` and `consumer/src`). Name them in the report with the lines. Change one only when it has the same fault, in a commit of its own.

# Proof

| Case | Before | After |
|---|---|---|
| the sleep after `client.close()` | red with `ClosedSendChannelException` | does not apply |
| a sleep between any two steps of the new teardown | does not apply | green |
| the class 100 times in a loop, while a second process keeps all cores busy | say how often it failed | 0 failures |

# Commands

- `./gradlew :contract-tests:jvmTest :contract-tests:detekt --configuration-cache`
- the full check of the common rules, once, on the last commit

# Commit

`test(contract-tests): end the producer before its connection closes`

# Done

The table is filled with what you saw.

# Out of scope

Product code. What `Producer.serve` does when the other end closes while it sends: if you think it should not throw, write one sentence in the report.

# When stuck

If waiting for the producer never ends, report where it hangs (a thread dump), and do not add a timeout.

# Report

As `common.md` says, on `crew/report-contract-harness-teardown`.
