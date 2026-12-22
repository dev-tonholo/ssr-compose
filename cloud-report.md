# Report: 498 reading error

## Result

Both comments are handled. The script prints `PASS` or `FAIL` only on a phone that reports `moto g(6)` and Android `9`, and only when the reading error cannot change the answer. Nothing ran on a phone.

## What was done

Branch `crew/498-reading-error`, four commits with the old subjects on `925cd124`. Last code commit: `252e407d`.

- `34aaa0ac` test(samples): record the native and process memory peaks in the benchmark app (now also reports `rssErrorKiB`)
- `bf40eb74` test(samples): time the first screen from the start of the connection (one conflict in `BenchmarkRun.kt`, resolved by keeping both arguments, `rssErrorKilobytes` last)
- `883b52a3` test(samples): keep the screen on during a benchmark run
- `252e407d` test(samples): pass a network delay on and print the new figures in the matrix (now also holds the device check and the new verdict)

`git diff --shortstat 925cd124..HEAD`: 1063 insertions and 127 deletions, 1190 in total. That is exactly the limit. The parser, its tests and the script helpers were written shorter to fit.

Choices inside the brief:

- `rssErrorKiB` is the last argument of `PhaseMeasurement` in `BenchmarkRun.kt`. The `smaps` read allocates, so this keeps it out of the heap and collection figures of the same phase.
- `runs_with_a_stopped_screen` and the new `reading_error_of` share a `still_records` helper.

Drafts `crew/498-reading-error-draft-1` and `-2` are on the remote and can be deleted. `test/372/benchmark-peaks` was not touched.

## Commands

| Command | Exit |
|---|---|
| `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench` on `df993c47`, before any change | 0 |
| the same on `34aaa0ac` | 0 |
| the same on `bf40eb74` | 0 |
| the same on `883b52a3` | 0 |
| the same on `252e407d` | 0 |
| `bash -n samples/scripts/run-update-matrix.sh` on each of the four commits | 0 |
| `./gradlew -p samples/app testCurrentBenchUnitTest` with stubs, before the code | 1 |
| the same after the code, as part of `check` | 0 |

The runs on the four final commits reused outputs of tasks whose inputs had not changed.

Skipped: `shellcheck` is not on the machine. The full root check, `check-links.py` and `sync-agents.py --check` were not run, because only the samples changed. Nothing that needs a device ran.

## Red output

With `residentKilobytes`, `mappedResidentKilobytes` and `readingErrorKilobytes` as stubs, 49 tests ran and 4 failed:

```
Picked up JAVA_TOOL_OPTIONS: -Djavax.net.ssl.trustStore=/etc/ssl/certs/java/cacerts -Djavax.net.ssl.trustStoreType=JKS -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=45559 -Dhttp.nonProxyHosts=localhost|127.0.0.1|::1|127.*|0.*|::|169.254.*|api.anthropic.com|api-staging.anthropic.com|api-pr-preview.anthropic.com|mcp-proxy.anthropic.com|mcp-proxy-staging.anthropic.com|registry.npmjs.org|jsr.io|npm.jsr.io|pypi.org|files.pythonhosted.org|index.crates.io|proxy.golang.org|host.docker.internal|10.*|172.16.*|172.17.*|172.18.*|172.19.*|172.20.*|172.21.*|172.22.*|172.23.*|172.24.*|172.25.*|172.26.*|172.27.*|172.28.*|172.29.*|172.30.*|172.31.*|192.168.*|100.64.0.0/10|*.svc.cluster.local|*.svc.cluster.local -Djdk.http.auth.tunneling.disabledSchemes= -Djdk.http.auth.proxying.disabledSchemes=
PhaseMeasurementTest > given memory numbers, when written as a line, then they follow the unchanged old figures FAILED
    org.junit.ComparisonFailure at PhaseMeasurementTest.kt:74
ResidentMemoryTest > given a process status, when parsed, then the resident memory is read in kilobytes FAILED
    java.lang.AssertionError at ResidentMemoryTest.kt:105
ResidentMemoryTest > given a counter below or above the exact sum, when compared, then the error is the same distance FAILED
    java.lang.AssertionError at ResidentMemoryTest.kt:92
ResidentMemoryTest > given smaps with several mappings, when parsed, then only their Rss lines are added up FAILED
    java.lang.AssertionError at ResidentMemoryTest.kt:67
```

The test for smaps with no `Rss:` line passed against the stub, which returned null. Its break below shows that it guards something. The tests were made shorter after this run, with the same names and checks, so the line numbers below differ.

## Breaks on the final code

Each break was undone after its run.

```
== break: sum only the first line exit 1
ResidentMemoryTest > given smaps with several mappings, when parsed, then only their Rss lines are added up FAILED
    java.lang.AssertionError at ResidentMemoryTest.kt:61

== break: match any line with a colon exit 1
ResidentMemoryTest > given a process status, when parsed, then the resident memory is read in kilobytes FAILED
    java.lang.AssertionError at ResidentMemoryTest.kt:97
ResidentMemoryTest > given a process status, when parsed, then the high water mark is read in kilobytes FAILED
    java.lang.AssertionError at ResidentMemoryTest.kt:37
ResidentMemoryTest > given smaps with no Rss line, when parsed, then no sum is found FAILED
    java.lang.AssertionError at ResidentMemoryTest.kt:73
ResidentMemoryTest > given a status with no high water mark, when parsed, then none is found FAILED
    java.lang.AssertionError at ResidentMemoryTest.kt:49
ResidentMemoryTest > given smaps with several mappings, when parsed, then only their Rss lines are added up FAILED
    java.lang.AssertionError at ResidentMemoryTest.kt:61

== break: zero sum instead of null exit 1
ResidentMemoryTest > given smaps with no Rss line, when parsed, then no sum is found FAILED
    java.lang.AssertionError at ResidentMemoryTest.kt:73

== break: signed distance exit 1
ResidentMemoryTest > given a counter below or above the exact sum, when compared, then the error is the same distance FAILED
    java.lang.AssertionError at ResidentMemoryTest.kt:85

== break: wrong resident key exit 1
ResidentMemoryTest > given a process status, when parsed, then the resident memory is read in kilobytes FAILED
    java.lang.AssertionError at ResidentMemoryTest.kt:97

== break: error left out of the line exit 1
PhaseMeasurementTest > given new numbers, when written as a line, then they follow the unchanged old figures FAILED
    org.junit.ComparisonFailure at PhaseMeasurementTest.kt:75

```

## Verdict on made-up result files

The functions were sourced from a copy of the script without the `main` call. Three runs of each case. Fast errors 100, 500, 300 and baseline errors 400, 200, 100, so the margin is 900. Limit 16384.

```
--- PASS with a margin (difference 10000)
SC-018 memory: PASS, 10000 KiB more, at most 16384 allowed, reading error 900 KiB
--- exactly at the limit with the margin (difference 15484)
SC-018 memory: PASS, 15484 KiB more, at most 16384 allowed, reading error 900 KiB
--- one KiB over it (difference 15485)
SC-018 memory: NOT PROVEN, 15485 KiB more, at most 16384 allowed, reading error 900 KiB
The limit is within the reading error of 900 KiB
--- FAIL with a margin (difference 20000)
SC-018 memory: FAIL, 20000 KiB more, at most 16384 allowed, reading error 900 KiB
--- one KiB under the FAIL edge (difference 17284)
SC-018 memory: NOT PROVEN, 17284 KiB more, at most 16384 allowed, reading error 900 KiB
The limit is within the reading error of 900 KiB
--- at the FAIL edge (difference 17285)
SC-018 memory: FAIL, 17285 KiB more, at most 16384 allowed, reading error 900 KiB
--- above the limit by less than the margin (difference 16884)
SC-018 memory: NOT PROVEN, 16884 KiB more, at most 16384 allowed, reading error 900 KiB
The limit is within the reading error of 900 KiB
--- early peak with no margin problem (difference 10000)
SC-018 memory: NOT PROVEN, 10000 KiB more, at most 16384 allowed, reading error 900 KiB
The peak came before the phase in 1 run(s)
--- early peak on the FAIL side (difference 20000)
SC-018 memory: NOT PROVEN, 20000 KiB more, at most 16384 allowed, reading error 900 KiB
The peak came before the phase in 1 run(s)
--- both problems at once (difference 16000)
SC-018 memory: NOT PROVEN, 16000 KiB more, at most 16384 allowed, reading error 900 KiB
The limit is within the reading error of 900 KiB
The peak came before the phase in 1 run(s)
--- another phone (difference 10000)
SC-018 memory: not a qualifying run (the device is Pixel 7 Pro, Android 16, not moto g(6), Android 9), 10000 KiB more
--- right model with another Android version (difference 10000)
SC-018 memory: not a qualifying run (the device is moto g(6), Android 8.0.0, not moto g(6), Android 9), 10000 KiB more
--- a model name with spaces and brackets (difference 10000)
SC-018 memory: not a qualifying run (the device is moto g(6) [*] (plus), Android 9, not moto g(6), Android 9), 10000 KiB more
--- no error figure (difference 10000)
SC-018 memory: not measured
```

`main` was also run with a fake `adb` that answers with CRLF line ends, and with build, server and runs stubbed out. Exit 0. It printed `Device: moto g(6), Android 9` above the tables.

## Noticed and not changed

- The error is read once, after the end mark of a phase. It is not the error at the moment of the peak, which can differ.
- Reading `smaps` allocates memory while it reads, so the distance can hold some of that growth. This makes the margin larger, never smaller by itself, and can lead to more `NOT PROVEN`.
- The read happens after the end mark and before the next status is written, so the next phase starts a little later. It runs off the main thread.

## Open questions

- Is one reading per phase enough as the error of the peak? Taken: yes, as the brief says, with the largest value over the still runs of a case.
