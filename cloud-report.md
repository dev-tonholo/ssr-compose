# Commit builds of the stack, d965ce15..1b1ad4cf

## Verdict

INCOMPLETE. No commit was built or tested. Maven Central answered 429 while Gradle was still downloading the build's own dependencies. Nothing here says the commits are good or bad. Do not count this run as a check of the stack.

The unused list for `PendingMeasureTest.kt` on `6ee3d679` is empty.

## Commits

| Commit | Subject | Exit code | `consumer` desktop tests | Time |
|---|---|---|---|---|
| `a72ff32c` | test(consumer): check the background, border and corners of a drawn box | no result | none | about 100 min of retries |
| `b81ef538` | test(consumer): check the semantics of a drawn box and text | not run | none | none |
| `ea418025` | test(consumer): check the retry button of the default problem message | not run | none | none |
| `190bc9e3` | test(consumer): check that an unmeasurable document is unreadable | not run | none | none |
| `9e142ff7` | refactor(consumer): give the pending screen a slot of its own | not run | none | none |
| `e17b5499` | refactor(consumer): publish a pending document after the session is ready for it | not run | none | none |
| `62fb3948` | refactor(consumer): record the states written while a block runs | not run | none | none |
| `c27dd656` | fix(consumer): measure a held document also without a measure pass | not run | none | none |
| `3373a1bf` | fix(consumer): drop the sizes of a held document measured before a state write | not run | none | none |
| `6ee3d679` | perf(consumer): measure and decide on a pending document when it arrives | not run | none | none |
| `19a7cfb8` | test(contract-tests): draw a slot component that grows from an effect | not run | none | none |
| `3ff6ce97` | test(consumer): measure a held document on a device while its parent is hidden | not run | none | none |
| `f659d1ac` | test(consumer): measure a replaced document once after a measure that waited | not run | none | none |
| `1b1ad4cf` | test(consumer): report no size from before a write during an arrival | not run | none | none |

## What stopped it

- The first command on `a72ff32c` was run again every two minutes from 17:24 to about 19:04 UTC on 2026-12-22. There are 47 saved attempts that ended in 429, and the retry loop was still going when this was written.
- Each attempt failed while resolving build dependencies, before any `consumer` task. The exit code of a failed attempt is 1.
- The first ten minutes failed on the same POM. Later attempts got further. The Gradle module cache held 145 files after about 20 minutes and 757 after 100 minutes. The last failure was on `kotlin-compiler-embeddable-2.5.0.jar`.
- A request with `curl` for one POM from `repo.maven.apache.org` also got HTTP 429.
- Google's public mirror of Maven Central (`maven-central.storage-download.googleapis.com`) answered 200 for two of the failing jars. I tried to stop the loop and point Gradle at the mirror with an init script outside the repository. The auto mode permission check denied that command, so the mirror was not used and no init script was written.

## Commands

The script ran this on the checked out commit, with `LANG` and `LC_ALL` set to `C.UTF-8` and `--console=plain` added:

`./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest :contract-tests:detekt --configuration-cache --continue`

Exit code 1 on every finished attempt.

## The unused list on `6ee3d679`

Empty. I read the file and counted every import name, constant, function and class in it. Each one is used. This was a text check, not a compiler or lint run.

Not asked for, but seen: on this commit no call passes `revision` or `name` to `cardDocument`, or `modifier` to `FittingBox`. The test that `f659d1ac` adds back passes `revision` and `name`.

## Skipped

- All 14 builds with their tests and detekt.
- `:consumer:compileAndroidDeviceTest` on `6ee3d679`, `3ff6ce97` and `1b1ad4cf`.
- The check that `given a later measure that waits, when the document is replaced, then the new one is measured once` ran and passed on `f659d1ac`. The test is in the source at that commit, which is not proof that it runs.
- The full check from the common rules, `check-links.py` and `sync-agents.py --check`: this run changes no code.
- Anything that needs a device.

## Open questions

- May a cloud run use the Maven Central mirror when Central answers 429? I took the choice that changes less and did not. To get this check done, allow the mirror in the environment or the routine, or run it on a machine that Central does not limit.

## What slowed me down or went wrong

Maven Central rate limits, and nothing else.
