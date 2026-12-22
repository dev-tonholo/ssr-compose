# Commit builds for #466 and #509

Verdict: GO. All four builds exit 0 (three of them on the second run, after Maven Central answered 429), all link checks pass, and the list of early mentions is empty. One older sentence is worth a look, see "Noticed".

Checked revision: `crew/466-fold-check` at `ac2461fc`, on `9aaa610a`. No code or documents were changed, and there is no work branch.

## Builds

Command: `./gradlew :consumer:check :contract-tests:jvmTest --configuration-cache --continue`, in the order below, one checkout, no clean.

| Commit | Subject | Exit | `consumer` desktop tests run (failed) | Android host tests (failed) | Time |
|---|---|---|---|---|---|
| `a479d2c0` | `test(consumer): keep row overflow and place after a move` | 0 | 533 (0) | 467 (0) | 39 s |
| `14058aa5` | `perf(consumer): find the near rows of a scroll by position in any order` | 0 | 538 (0) | 472 (0) | 35 s |
| `8425fa17` | `perf(consumer): draw scroll rows in layers from a pool` | 0 | 548 (0) | 472 (0) | 3 s, then 21 s forced |
| `ac2461fc` | `test(consumer): compare the pixels of pooled row layers on a device` | 0 | 548 (0) | 472 (0) | 86 s |

The times are incremental, not clean builds.

On the second run `8425fa17` took its test results from the build cache, and `ac2461fc` found them up to date. So:

- For `8425fa17` I also ran `./gradlew :consumer:jvmTest --rerun :consumer:testAndroidHostTest --rerun :contract-tests:jvmTest --rerun --configuration-cache --continue`: exit 0, 21 s, all three test tasks ran, with the counts in the table.
- The `ac2461fc` row is from the first run, where the tests did run (exit 0, 86 s). On the second run it was exit 0 in 1 s.

### First run

The same command, same order:

| Commit | Exit | Time | Why |
|---|---|---|---|
| `a479d2c0` | 1 | 58 s | `Received status code 429 from server: Too Many Requests` while resolving dependencies (`:build-logic:compileKotlin`) |
| `14058aa5` | 1 | 87 s | 429 from the repository |
| `8425fa17` | 1 | 10 s | 429 from the repository |
| `ac2461fc` | 0 | 86 s | |

I waited two minutes and ran all four again in order. None of them got a 429 then. No test failed in any run, so no test was run alone.

## Device tests

Task found with `./gradlew :consumer:tasks --all` (exit 0): `compileAndroidDeviceTest`.

`./gradlew :consumer:compileAndroidDeviceTest --configuration-cache` on `ac2461fc`: exit 0, 7 s. It shows "Unused return value" warnings in five device test files, one of them `RowLayersDeviceTest.kt` line 199. No device test was run, there is no device.

## Links

On each commit, `python3 .ai/scripts/check-links.py` and a script that resolves every relative path and anchor in the Markdown files the commit adds or changes, `specs/` included, read from that commit.

| Commit | `check-links.py` | Changed Markdown files | Relative links | Anchors | Broken |
|---|---|---|---|---|---|
| `a479d2c0` | exit 0 | 0 | 0 | 0 | 0 |
| `14058aa5` | exit 0 | 1 | 14 | 10 | 0 |
| `8425fa17` | exit 0 | 1 | 61 | 10 | 0 |
| `c36f23da` | exit 0 | 3 | 115 | 84 | 0 |
| `f0c616af` | exit 0 | 2 | 59 | 29 | 0 |
| `ac2461fc` | exit 0 | 0 | 0 | 0 | 0 |

`check-links.py` reported 286 links and 0 broken each time.

## Mentions of later work on `14058aa5`

The list is empty.

Read: `specs/001-consumer-catalog-bridge/design/T141-placing-near-the-viewport.md` (the only document that `14058aa5` changes; `a479d2c0` changes none) and the KDoc of `ScrollIndex.kt` and `ScrollWindow.kt`. No sentence there speaks of row layers or a pool. `consumer/src/commonMain` has no `placeWithLayer` or `GraphicsLayer` at this commit.

## Noticed, not changed

- The "Cost" section of the T141 document says "A row entering the band records its own draw once." A reader could take this to mean that each row has its own layer, which `14058aa5` does not have (the T151 document in `c36f23da` says a scroll draws into one layer before the pool). I did not count it: the sentence is already on `9aaa610a`, and it does not name layers or a pool. If you read it as a mention of later work, the verdict is NO-GO for that one sentence.
- "Placing far children with their own layer" under "Rejected alternatives" is also from `9aaa610a` and describes a rejected idea.
- `a479d2c0` adds a test file and class named `RowLayersTest`, before any row layers exist. It is test code, not one of the documents to read.

## Skipped

- The full check of the common rules (`./gradlew build -x functionalTest`) and `sync-agents.py --check`: there is no code commit of mine, and the brief names its own commands.
- Device and emulator runs: there is none.

## Open questions

- Does the "records its own draw once" sentence count? I took no, for the reasons above.
