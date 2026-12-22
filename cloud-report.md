# Cloud run report: stack commit builds

Verdict: GO. All ten commits exit 0.

## What ran

Each commit of `2eafc4092b9ceecab296eb30922f2469aea554cc..f5af05a9fcd2b8c50247b6551729b00bd8afce7f` was checked out in order, in one normal checkout, with no clean between them. No code was changed and there is no work branch. The last code commit is `f5af05a9fcd2b8c50247b6551729b00bd8afce7f`.

The command on each commit, after `export LANG=C.UTF-8 LC_ALL=C.UTF-8`:

```
./gradlew :consumer:jvmTest :consumer:detekt :contract-tests:jvmTest --configuration-cache --continue
```

| # | Commit | Subject | Exit | `consumer` desktop tests | Time |
|---|--------|---------|------|--------------------------|------|
| 1 | `8ae567b9` | test(consumer): fail a desktop scene when the main dispatcher was not reset | 0 | 525 | 194 s |
| 2 | `1c0d55b2` | test(consumer): wait for a scene's work before resetting the main dispatcher | 0 | 527 | 14 s |
| 3 | `cb98607e` | test(consumer): check the color and size of a drawn text | 0 | 529 | 13 s |
| 4 | `c4189e7f` | test(consumer): check the lines and overflow of a drawn text | 0 | 531 | 13 s |
| 5 | `c0796e52` | test(consumer): check the alignment and line height of a drawn text | 0 | 534 | 13 s |
| 6 | `341782f2` | test(consumer): check the italic, weight and default font of a drawn text | 0 | 537 | 13 s |
| 7 | `8227f28c` | test(consumer): check the background, border and corners of a drawn box | 0 | 540 | 11 s |
| 8 | `92554d59` | test(consumer): check the semantics of a drawn box and text | 0 | 543 | 12 s |
| 9 | `d92aac59` | test(consumer): check the retry button of the default problem message | 0 | 544 | 11 s |
| 10 | `f5af05a9` | test(consumer): check that an unmeasurable document is unreadable | 0 | 545 | 15 s |

- The test counts come from the XML results of each run. No `consumer` test failed, errored or was skipped.
- `:consumer:jvmTest` and `:consumer:detekt` executed on all ten commits.
- `:contract-tests:jvmTest` executed on commit 1 (14 tests, 0 failures). On commits 2 to 10 Gradle marked it `UP-TO-DATE`, so those runs did not execute it again.
- The first time includes a cold start with no configuration cache.
- Maven Central did not answer 429. No test needed to be run again.

## Full check on the last commit

The rules for every run ask for it. It ran on `f5af05a9`.

| Command | Exit |
|---------|------|
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1 (352 s) |
| `python3 .ai/scripts/check-links.py` | 0 (286 links, 0 broken) |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The only failure in the build is the one the rules say to ignore, because the machine runs as root: `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache, when unpacked, then the error names the home and property()", in `:producer-text-layoutlib:test` (61 tests, 1 failed).

## Skipped

- Everything that needs a device or an emulator. The machine has none.
- Red output and break checks. This run adds no tests.
- The other commits of the stack, which are out of scope.

## Noticed and not changed

Nothing.

## Open questions

None.
