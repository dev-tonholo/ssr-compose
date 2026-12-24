# 51-server-tasks-repair: sync, verify and index

All five findings and the listed minor points are repaired. Branch `feat/51/server-tasks-repair`, head `d9f55d9e3d52b5e4c7be4c8d9e7615ad70509c5f`, base `165f7d662`.

## Commits

- `6706300` fix(tooling): give each run its own folders when a saved folder is replaced (finding 3)
- `05c5afb` fix(gradle-plugin): read a catalog location only when the sync runs (finding 1)
- `51e59e9` fix(gradle-plugin): verify the saved catalogs after a sync of the same build (finding 2)
- `27caeae` fix(gradle-plugin): give the catalog indexes to the kapt stubs tasks as inputs (finding 4)
- `9500f41` fix(gradle-plugin): keep the message for a module with both ssrCompose blocks (finding 5)
- `d9f55d9` fix(gradle-plugin): name a step that helps when a catalog index fails (minor points)

## What was done

- Finding 1: `task.catalogs.put(it.version, it.location)`.
- Finding 2: `ssrCatalogVerify` has `mustRunAfter(sync)`.
- Finding 3: each run has its own staging and backup folder, named with a random UUID. When another run puts its folder in place between the two renames, the swap tries again, at most 100 times. Folders of the same target that are older than one hour are deleted, also the ones with the old fixed names. The font steps use the same class and their tests pass without a change.
- Finding 4: the `KaptGenerateStubs` tasks take the indexes as inputs. The wiring moved to the new `CatalogIndexInputs`, because `SsrComposePlugin` went over the detekt function limit. The kapt plugin version comes from the fixture's `libs` catalog, so no catalog entry was added.
- Finding 5: the `filter` on `isProducerConfigured()` before the `map`.
- Minor points: a file over the limit now says to raise `ssrCompose.catalogFileSizeLimit`. A failed index write says it cannot be written. Neither asks for `ssrCatalogSync --update`. The test is now `... then the failure names the part`. The comment on `catalogFolder` is now the reason in `@Internal(...)`.

Files outside the brief's list: `tooling/.../IndexNotWrittenException.kt` (new) and `CatalogIndexStep.kt`, so the task can tell a write failure from a read failure by type. The four new wiring tests are in the new `ProducerTaskWiringTest`, because the old test class reached the detekt function limit.

## Red runs

Plugin tests, on the unfixed code:

- location from an unset variable: `Could not create task ':ssrCatalogSync'. Cannot query the value of property 'location'`
- check and sync in one build: `The catalog version 2 has no entry in the lock file` from `ssrCatalogVerify`
- kapt stubs: `The index of catalog version 2 cannot be read: .../build/ssr/index/2.index (No such file or directory)`
- both blocks: `Task with name 'ssrCatalogIndex2' not found in root project 'fixture'`
- part over the limit: `The saved catalog of version 2 is not valid: The part fixture is larger than 2048 bytes. Run ssrCatalogSync --update.`

Tooling tests:

- two runs, first ends last (before the fix): expected `[first/a.ttf, first/b.ttf]`, was `[first/b.ttf]`
- leftovers older than one hour (before the fix): expected `[saved]`, the old staging and backup folders were still there
- index that cannot be written (type added, not yet thrown): expected `IndexNotWrittenException`, was `FileNotFoundException ... (Is a directory)`

Breaks, each undone:

- one shared staging name: the two runs test fails as above
- no retry after a lost rename: the swap test fails with `IOException: lost`
- no cleanup: the leftovers test fails
- no age filter: the recent folder test fails on its folder list, and the two runs test fails
- any name with the same prefix: the unrelated folder test fails on its folder list
- no size limit branch: the limit test fails with the old `--update` message

The swap test was written after the fix, since it needs the `move` parameter. The recent or unrelated folder test guards new behaviour and was shown red only by breaks. For the other plugin tests the red run before the fix is the break.

## Commands

All with `LANG=C.UTF-8 LC_ALL=C.UTF-8`. The plugin portal could not serve some artifacts, so an init script outside the repository added the Google mirror of Maven Central, also in the TestKit home. The first build without it failed (exit 1).

| Command | Exit |
|---|---|
| `./gradlew :tooling:test :tooling:detekt :gradle-plugin:test :gradle-plugin:detekt`, for each commit from `05c5afb` on | 0 |
| the same on `6706300` | 1, see below |
| `./gradlew :gradle-plugin:functionalTest --continue` on `d9f55d9` | 0, 84 tests, 0 failures |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `d9f55d9` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" (runs as root) |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The run on `6706300` failed in `:gradle-plugin:detekt` only because the uncommitted plugin tests were still in one class (15 functions). `6706300` changes only `tooling`. It was not checked alone in a clean tree.

## Not run

No device or emulator check, there is neither here. `functionalScaleTest` was not run.

## Noticed and not changed

- Two syncs at once can still lose a lock file update, as `LockFile.write` documents. If the published catalog changes between them, the lock can then differ from the saved folder. `ssrCatalogVerify` would report it.
- A run that takes more than one hour could have its staging folder deleted by a later run of the same target, since writes into subfolders do not renew the folder's time.
- The backup folder gets a new modification time when it is moved aside. No test covers that line.
- The plugin's mapping of a write failure to its message has no test. Gradle clears an occupied output path before the task runs, and root can write to a read-only folder.
- An index over the 256 MiB cap, with every file under the limit, still says to run `ssrCatalogSync --update`.
- `ssrCatalogSync` with an unset location variable was not run, so its message was not checked.
- No sentence in `docs/limitations.md` or `build-tooling.md` became wrong.

## Open questions

- Should `IndexNotWrittenException` stay as public API of `tooling`? Choice taken: yes, it is the smallest typed way to tell the two failures apart.
