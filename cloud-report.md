PASS

# Second look at the catalog tasks of #51, app and server together

Head `0491616bbb7e7177add0bb1b8e0aa1349608de01`, base `ac0b33795d16df05d36a015e4e6ad9798a7c5ab8`. No critical, major or medium finding. Three minor findings and one nit, none of which block.

## Findings

Paths: `gradle/` is `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/`.

### Minor: an unset location variable now fails sync without naming anything useful

`gradle/CatalogServerTasks.kt:29`. This comes from the repair of server finding 1.

Case: `location.set(providers.environmentVariable("X"))`, `X` not set, run `:server:ssrCatalogSync`. The failure is Gradle's "Value not set ... property 'catalogs' doesn't have a configured value". It names neither the catalog version nor `location`, so the developer cannot tell which variable is missing. Compile and `check` pass, as they should.

Proof: run in a two module fixture. Fix (not tried): give the map an empty value when the location is absent, and fail in the task with the version and the word `location`.

### Minor: two runs on one folder can still fail, though the folder stays whole

`tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/output/OutputFolder.kt:113` and `:116`.

Case: run A's first move fails because run B has just moved the target aside. B then puts its folder in place before A looks. A sees that the target exists and throws `Cannot move aside` instead of trying again. The second line has the mirror case.

Proof, with throwaway tests in `:tooling:test`: two concurrent syncs, 1 failure in 2000 rounds and 0 broken folders. Two threads calling `replace` in a loop: 31 failures in 40000 (30 `Cannot move aside`, 1 `Cannot move the new content into`). With four concurrent syncs, one failure was also a `FileNotFoundException` for the saved `manifest.json`, read while another run swapped the folder. A second run of the command is enough. Before the repair both runs succeeded and the folder was broken, so this is much better.

Fix (not tried): return `false` in both places, so the bounded loop tries again.

### Minor: in one command across two modules, the server syncs before the app dumps

No single line. Nothing orders `:server:ssrCatalogSync` after `:app:ssrCatalogDump`.

Case: the server's `location` is `../app/ssr/catalogs/3/manifest.json`. `./gradlew ssrCatalogDump ssrCatalogSync ssrCatalogVerify`, with and without `--parallel` and the configuration cache.

- Nothing saved yet: sync runs first and fails with `The manifest.json of catalog version 3 is not found`.
- A bundle saved, then a parameter added and the same version dumped again: sync reads the old bundle, the dump writes the new one, and the build succeeds. The next run warns that the manifest no longer matches the lock.

The documents show two separate commands, which work, and a changed composable needs a new version, which fails loudly instead. So this does not block. I would not order tasks across projects. A sentence that says to dump first and sync in a second command is enough, if the owner wants this layout.

### Nit: the quickstart does not say what the server tasks need

`specs/001-consumer-catalog-bridge/quickstart.md:5` says the app tasks need a `consumer { }` block. By reading, the server tasks are registered only with a `producer { }` block. The sentence is incomplete, not false.

## The findings of the two first reviews

| Finding | State | How checked |
|---|---|---|
| App, major: dumps of two variants overlap | fixed | Android library, debug and release, `ssrCatalogDump --configuration-cache` 25 times: 0 failures, both files each time |
| App, minor: check and dump have no order | fixed | `check dump`, `dump check` and `check ssrCatalogDump`, 6 runs each from no saved bundle: 0 failures |
| App, minor: `<` or `>` in a file annotation loses components | fixed | `@file:app2.Flag(2 > 1)`: the component is in the part. `1 < 2` is covered by the unit test |
| App, minor: an extra compilation can never pass `check` | documented, as the brief asked | the line in `docs/limitations.md`, not reproduced again |
| App, minor: quickstart does not say what `check` does | fixed | read, and `check` run with nothing saved |
| App, nit: `check` of a library without `catalogVersion` compiles | not fixed, the brief left it | by reading |
| App, nit: group task descriptions | fixed | read |
| Server 1, medium: compile needs `location` | fixed, with the first minor finding above | unset variable: compile and `check` pass |
| Server 2, medium: verify not ordered after sync | fixed | new version, `ssrCatalogSync :server:check` with the configuration cache, and `ssrCatalogVerify ssrCatalogSync` without it |
| Server 3, medium: two syncs save a broken catalog | fixed, with the second minor finding above | probes above, and the repair's test for "first ends last". I did not hold a part on a server as the first review did |
| Server 4, medium: kapt stubs do not depend on the index | fixed | `kaptGenerateStubsKotlin` from clean ran the index task |
| Server 5, medium: message for both blocks lost | fixed | the plugin's own message is shown |
| Server, minor: verify and index messages | index messages fixed | by reading. The older verify text is not reported again |
| Server, minor: folder `2` with version 3 | not fixed, the brief left it | by reading |
| Server, nits: test name and comment | fixed | read |

## The joined build

- One command for app and server: see the third finding.
- `check` with nothing saved: the app check says to run `ssrCatalogDump`, the server says to run `ssrCatalogSync`. After the dump the app check passes. After the sync all of `check` passes. After a parameter was added the app check names `app.part.json` and `manifest.json`. After a new dump the app passes, sync keeps the old copy and warns, and `--update` takes the new one.
- Kapt in both modules, configuration cache and build cache: stored, reused, `FROM-CACHE` after `clean`. The stubs task alone writes no fragments. A deleted fragments folder came back from the cache. No overlap or undeclared dependency error.
- Shared parts: `SsrComposePlugin.kt` keeps both halves (index inputs on compile and kapt stubs, fragments output, app and server registration).
- Texts: `quickstart.md` line 5 (but see the nit), `tasks.md` T047 and the catalog lines of `docs/limitations.md` are true for the joined code.
- Leftovers: with two day old folders in `ssr/catalogs`, a dump deleted only `.3.previous`, `.3.staging` and `.3.<uuid>.previous`. It kept `3.previous`, `3.staging`, `.3.backup`, `.3.old.previous`, `Copy.3.previous` and a file `notes.previous`. A link with a leftover name was removed and its target was not touched. So a developer's `ssr/catalogs/1.previous` is safe.

## The check list of the review task

1. Both repair briefs are done. The difference holds what the two halves hold, and I saw nothing outside their scope.
2. and 3. Callers followed for order, inputs, caches and concurrent runs. Each finding has its proof, and the nit is marked as read only.
4. Nine breaks of the repaired code, each undone, each made a test fail: verify order, both blocks filter, kapt inputs, lazy location, dump lock, check order, swap retry, leftover age, angle brackets. I did not repeat the breaks of the first reviews.
5. `6706300` and the commits `393c478` to `75a1ce1` each pass `:tooling:test :tooling:detekt :gradle-plugin:test :gradle-plugin:detekt :gradle-plugin:compileFunctionalTestKotlin` (exit 0). The head is covered below. The other commits were checked by the first reviews or the repair run.
6. Commit messages are one line with no trailer. detekt passes.
7. No document I read is made wrong by the change.

## Commands

On the head, with a mirror init script outside the repository.

| Command | Exit |
|---|---|
| `./gradlew :tooling:test :tooling:detekt :gradle-plugin:test :gradle-plugin:detekt` | 0 |
| `./gradlew :gradle-plugin:functionalTest --continue` | 0, 103 tests, 0 failures |
| `./gradlew :gradle-plugin:functionalScaleTest --tests '*CatalogRebuildScopeTest' --tests '*NamedBridgeToolchainTest' --continue` | 0, 5 tests |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (runs as root) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Skipped

No device or IDE check, there is neither here. Kotlin/Native and JS targets were not part of my probes. No code was changed, and every probe and break was removed.
