CHANGES REQUESTED

# Review of 51-server-tasks: sync, verify and index

- Head `165f7d662dcfc9bb742aed224d7f759e7e83dbfe`, base `ac0b33795d16df05d36a015e4e6ad9798a7c5ab8`, five commits.
- Five medium findings. All were reproduced by running something.

Paths below are short. `gradle/` is `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/`. `tooling/` is `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/`.

## Findings

### 1. Medium: compile needs the value of `location`

`gradle/CatalogServerTasks.kt:29` and `:66`.

Case: a server sets `location.set(providers.environmentVariable("X"))`, has the saved catalog, and compiles on a machine without `X`. `compileKotlin` fails with `Could not create task ':ssrCatalogSync'. Cannot query the value of property 'location'`. `mustRunAfter(sync)` creates the sync task during every compile, and its configuration calls `location.get()`. The environment variable is the natural way to keep a token out of the build script. Builds must read only the saved copies. By reading the base: no code there read `location`.

Proof: TestKit probe with that block and a saved catalog, `compileKotlin`: build failed. With the fix below: successful. A block with no `location` line at all goes through the same call (not run).

Fix: `held.forEach { task.catalogs.put(it.version, it.location) }`. The brief asked for `location.get()`, so the brief is what led here.

### 2. Medium: `ssrCatalogVerify` is not ordered after `ssrCatalogSync`

`gradle/CatalogServerTasks.kt:34-42`.

Case: declare a new version, then run `./gradlew ssrCatalogSync check --configuration-cache`. Verify runs beside or before sync and fails with `The catalog version 2 has no saved copy`. `ssrCatalogVerify ssrCatalogSync` fails the same way without the configuration cache. Only the index tasks have `mustRunAfter(sync)`.

Proof: both commands failed in a fixture. With `verify.configure { it.mustRunAfter(sync) }` both passed.

Fix: that line, and a test for it.

### 3. Medium: two syncs at the same time save a broken catalog and both succeed

`tooling/output/OutputFolder.kt:65` and `:78`, reached from `ssrCatalogSync`.

Case: the IDE sync runs `ssrCatalogSync` while the developer runs it in a terminal. Both use `ssr/catalogs/.<version>.staging`. Sync A has written the first part and waits for the second. Sync B clears the staging folder, saves and ends. A goes on, writes into a new staging folder and moves it over the good copy.

Proof: throwaway `:tooling:test` with two threads and a local server that holds one part. Result: `first: null`, `second: null`, saved `[beta.part.json, manifest.json]`, then verify says `The part alpha.part.json of catalog version 2 is missing`. It used two threads in one JVM, not two Gradle builds. They share only the file system.

Fix: a staging and backup folder of its own per run, as `LockFile.write` does, or a file lock per saved root. This is `:tooling` code that the delivery did not change and that fonts share. It is not one of the two open points of its own review. It was point 5 of this review.

### 4. Medium: the kapt stubs task does not depend on the index

`gradle/SsrComposePlugin.kt:65-80`.

Case: a server that also applies `org.jetbrains.kotlin.kapt`. On a clean build, `./gradlew kaptGenerateStubsKotlin` (or a task that needs only the stubs) fails with `The index of catalog version 2 cannot be read: ... build/ssr/index/2.index (No such file or directory)`. The stubs task gets the compiler plugin options but no input from the index task.

Proof: fixture with kapt and one processor. `kaptGenerateStubsKotlin` failed with that message. `compileKotlin`, with and without the configuration cache, passed, because the index task happened to run first. No declared dependency makes that so.

Fix: give the index outputs as inputs to the kapt stubs tasks too, and add a test.

### 5. Medium: the message for `consumer { }` plus `producer { }` is lost

`gradle/SsrComposePlugin.kt:72-77`.

Case: a module with both blocks and a held catalog. `compileKotlin` now fails with `Task with name 'ssrCatalogIndex2' not found in root project`. The index tasks are not registered for such a module, but the provider still looks them up. The base provider looked up no task, so the plugin's own message ("sets both ... Keep exactly one") could be reached.

Proof: fixture gives the task-not-found text. With `.filter { extension.isProducerConfigured() }` before the `map`, it gives the plugin's message again. No test covers this message.

Fix: that filter, and a test.

## Minor, nits and questions

- Question, not blocking: an address with a password or token is written as it is into `ssr/catalogs.lock` (`tooling/sync/PinnedSync.kt:69`), a file the contract says to commit. Seen in the probe with `user:...@` and `?token=...`. The contract asks for the location in the lock, so this is for the owner to decide: refuse user info and queries, strip them, or warn in the docs.
- Minor, pre-existing text: verify ends every failure with `Run ssrCatalogSync --update` (`tooling/CatalogVerify.kt`). For a version that was only just declared, plain sync is enough, and `--update` also replaces every other catalog whose published manifest changed.
- Minor: `gradle/tasks/CatalogIndexTask.kt` says `not valid ... Run ssrCatalogSync --update` also for a part over `catalogFileSizeLimit` (sync fails on the same limit) and for an index file that cannot be written (from reading `catch (IOException)`).
- Minor: a saved folder `2` that holds version 3 passes the index task and fails in the compiler with `The catalog option names version 2, but its index was written from version 3.` It is caught, but the message names no step to run.
- Question, not run: `afterSync` now lists a task that can fail before `ssrFontSync`. Without `--continue` a failing catalog sync would leave the fonts unsynced on IDE sync.
- Question, not run: the fetch has a 30 s connect and read timeout and no total limit, so a server that sends a few bytes at a time holds the IDE sync for as long as it likes.
- Nit: the test `..., then the failure names the file` asserts the part name `The part fixture`, not a file name.
- Nit: the comment on `catalogFolder` in `CatalogIndexTask.kt` explains why the code is so.

## The seven points

1. No network with a saved copy: sync passes, warns and keeps it (run with a file location that was removed). Saved copy already right: nothing is rewritten, same file times (run). No saved copy: it fails (run against a closed port and by the tests). Slow server: see the question above.
2. Changing one of five catalogs ran only its index and the compile (run). A part edited by hand fails the index task (test, and its break). Build cache across two folders serves the index (test, and its break).
3. Configuration cache: a reused entry still saw a removed saved folder and failed well (run). Two checkouts: the cache test. Project isolation: not testable through a fixture with `includeBuild`, the repository's own `build-logic` fails first. By reading, the new task code touches only its own project. `SyncHook` still uses `rootProject`, a known limit.
4. `Two` and a repeated version fail the configuration (tests and breaks). `1`, `1.0`, `1-0`, `1_0` and `10` together gave five distinct tasks that ran (run).
5. Finding 3.
6. No password or token in the output of `--info`, `--debug` or `--stacktrace`, and in no file of the fixture except the build script and, by design of the lock, see the question above. The lock was not written by the Gradle probe, since its address was closed. The configuration cache is encrypted by Gradle, so a text search of it proves little.
7. Task names match `contracts/build-tooling.md`. Findings 1 and 5 are about what a developer reads.

## The checks of the review task

1. Both briefs are done. The differences the workers report (a new test file, an extra docs commit, two tests for the changed part) are reasonable. Nothing outside the scope changed.
2. Callers and readers followed: compile inputs (findings 4 and 5), task creation (finding 1), task order (finding 2), the second run and two runs at once (finding 3).
3. Each finding above has its proof. Unproven points are marked as questions.
4. 17 breaks, one at a time, each undone. Every new test of `ProducerTasksTest` and `ProducerIndexTasksTest` failed under the break that matches its name. No test only repeats a constant.
5. `79b761fe`, `b0d5c3de`, `16c3cc0d`, `885de35f` and `165f7d66` each pass `:gradle-plugin:detekt :gradle-plugin:test :gradle-plugin:compileFunctionalTestKotlin :tooling:detekt :tooling:test` (exit 0 each). The functional tests were run on the head only.
6. One line commit messages, no body or trailer. No `!!` or wildcard import seen in the diff.
7. `docs/limitations.md`, `research.md` R6, `quickstart.md` and the T047 line match the code. `quickstart.md` still says the tasks that carry a catalog are not built, which stays true while `ssrCatalogDump` is missing.

## Commands

All Gradle runs used an init script for the Maven mirror, outside the repository and copied into the TestKit homes, after `export LANG=C.UTF-8 LC_ALL=C.UTF-8`.

| Command on the head | Exit |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (runs as root) |
| `./gradlew :gradle-plugin:functionalTest --continue` | 0, 80 tests, 0 failures |
| `./gradlew :gradle-plugin:functionalScaleTest --tests '*CatalogRebuildScopeTest' --tests '*NamedBridgeToolchainTest' --continue`, first try | 1, the mirror script was not in that TestKit home |
| the same, with the script there | 0, 5 tests |
| `./gradlew -p samples/server tasks` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

Probes and breaks were throwaway files and edits. None is committed. No device or IDE check was run, there is neither here.
