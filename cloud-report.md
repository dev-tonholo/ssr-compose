# Report: prepare the briefs for #51 (T047)

## Result

Five briefs in `briefs/`. The work order is 1, 2, 3, 4, 5.

| Order | Brief | What it delivers | Planned size |
|---|---|---|---|
| 1 | `briefs/51-part.md` | `ssrCatalogPart`, the fragments folder as a compile output, the source names | about 580 lines |
| 2 | `briefs/51-bundle-check-dump.md` | `ssrCatalogBundle`, `ssrCatalogCheck`, `ssrCatalogDump` | about 450 lines |
| 3 | `briefs/51-sync-verify.md` | real `ssrCatalogSync`, `ssrCatalogVerify`, the size limit | about 450 lines |
| 4 | `briefs/51-index.md` | `ssrCatalogIndex` and the compile dependency on it | about 430 lines |
| 5 | `briefs/51-version-resource.md` | the catalog version resource and `CatalogVersionLoader` | about 300 lines |

The task asked for two to four briefs of at most 600 lines each. T047 does not fit in four at that limit, so there are five. Briefs 1 and 2 are the suggested "part and bundle" and "check and dump", with the bundle moved to 2 to keep 1 under the limit.

The sizes are estimates. Nothing of them was built. All four branches, the sync one too, had their reports and were read as finished. Each brief builds on the one before it and they share `SsrComposePlugin.kt` and `tasks.md`, so send them one at a time.

Before brief 1 starts, the four branches must be on `main`, and they do not merge cleanly (see below).

## The five points

### What T047 asks for

Its line is `specs/001-consumer-catalog-bridge/tasks.md:197` on `fb75ea90`. It asks for seven tasks in `gradle-plugin/.../tasks/`, the real `ssrCatalogSync` in place of the stand-in, check and verify as part of `check`, per variant as research.md R8c says, the fragments folder as a compile output (#151), the catalog version resource, and a decision on `mode=check`.

T043 (#47, `tasks.md:188`) tests it in `ConsumerTasksTest.kt`, `ProducerTasksTest.kt` and `MultiModuleCatalogTest.kt`. T105 (#114) collects the parts of other modules and depends on T047. T114 (#129, `tasks.md:189`) tests up-to-date and cache behaviour. The rules are in `contracts/build-tooling.md` and FR-010, FR-015, FR-063 to FR-072 of `spec.md`.

### The font tasks as the model

| Piece | Where | Shared or not |
|---|---|---|
| `runStep` turns `StepException` into `GradleException` | `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/tasks/StepFailures.kt:6` | used as is |
| `addToCheck`, skip with a reason | `FontTaskSetup.kt:13-28` | `addToCheck` as is. `describeFontStep` sets the group `ssr`, rename it or copy it |
| cacheable bundle, untracked check, dump, sync, verify | `tasks/Font*Task.kt` | same shape, one class per catalog task, nothing to inherit |
| one registration object per side | `AppFontTasks.kt:11`, `ServerFontTasks.kt:18` | same shape. Fonts are one per project, the part is one per compilation |
| per variant through the Android variant API | `AndroidFontVersions.kt:15` | only for the version resource. The catalog steps take their variant from the Kotlin compilation |
| worker classpath | none: font tasks run the step in the Gradle process | the catalog steps do the same |
| functional tests | `FontAppTasksTest.kt`, `AndroidFontVersionTest.kt`, `testing/FixtureProject.kt` | fixtures reused |

### What a consumer module needs more than a font module

- The folder of fragments. It is `build/ssr/fragments/<target>/<compilation>` (`SsrSubpluginOptions.kt:27-34`) and is not a declared output today. Brief 1.
- The source files. The step wants names made of package folders and file name (`compiler-plugin/.../consumer/MarkedComposables.kt:230-233`), not paths. No code outside the compiler makes these names. Brief 1 adds it to `tooling`, since it reads each file's `package` line.
- The version per variant. Only the project's `catalogVersion` exists today (`ConsumerSettings.kt:11`). A version per variant is T092. Briefs 2 and 5 use the project's one.
- The part name from the module path: `PartNames.fromModulePath` exists. A name the developer set needs one more function. Brief 1.
- The size limit: `SsrComposeExtension.kt:18`. Brief 3.

### The four points from the reports

| Point | Answer | Brief |
|---|---|---|
| A module with no marked composable has no fragments folder | Declare the folder as an output of the compile task, so Gradle makes it. This also fixes #151. When the module has no source at all, the part task makes the folder itself. The step stays strict. | 1 |
| An invalid `partName` throws `IllegalArgumentException` | A new `PartNames.of(modulePath, partName)` in `tooling` throws `StepException` that names the module and `partName` | 1 |
| `catalogFileSizeLimit` is not given to part and bundle | It stays that way. The writers in `catalog-model` are fixed at 16 MiB, and the limit is documented as the most a step reads (`SsrComposeExtension.kt:17`). Sync, verify and index get it. See question 1 | 3, 4 |
| A check of a bundle that was never built names every file | No change in `tooling`. In Gradle the check task takes its folder from the bundle task's output, so the bundle is always built first. A test holds that | 2 |

### `ssrCatalogIndex`

The step exists: `tooling/.../CatalogIndexStep.kt:13`, from T117. The task does not. `CatalogIndexes.kt:12` only names the file, and the functional tests write it by hand (`testing/NamedBridgeFixture.kt:19`). So `tasks.md:197` is wrong where it says "Built: `ssrCatalogIndex`". It is brief 4. It turns `ssr/catalogs/<version>/` into the binary index the compiler reads.

## What the four branches have in conflict

Checked with a trial merge on a detached copy of `fb75ea90`, in the order part-and-bundle, check-and-dump, sync, verify. Nothing was pushed. After the three fixes below, `./gradlew :tooling:test :catalog-model:test :gradle-plugin:compileKotlin --continue` exited 0. detekt and the full check were not run on the merged tree.

| File | Conflict | Fix used in the trial |
|---|---|---|
| `tooling/.../saved/SavedBundleKind.kt` | Two different internal types with one name. check-and-dump: a class with `check` and `dump`. verify: the description of a kind for `SavedBundleCheck` | Renamed the one of verify to `VerifiedBundleKind`, in `CatalogVerify.kt`, `saved/SavedBundleCheck.kt` and `font/FontManifests.kt` |
| `tooling/.../CatalogStepNames.kt` | check-and-dump has `BUNDLE` and `DUMP`. sync and verify have `SYNC` | All three constants in one object |
| `catalog-model/.../bundle/CatalogBundleReader.kt` | sync and verify each add the same `readManifest`, at two places. Git reports it, and keeping both would not compile | Kept one |

`CatalogVersions.kt` and `CatalogLock.kt` are identical where two branches have them. `SyncHook.kt` changes only on the sync branch.

The reports of these branches say that sync saw one run of `ChangingScreenContractTest[jvm]` fail and pass three times after. It was not looked at here.

## What was done

The base `fb75ea90`, the four branches and their reports were read. The report branch holds this file and the briefs, in commits named `chore: add the run report`. There is no work branch and no product code, so there are no new tests, red outputs or breaks. detekt and the full check were skipped for the same reason. `python3 .ai/scripts/check-links.py` was run on the report branch and exited 0.

## What was run here

| Command | Exit |
|---|---|
| the trial merge build above, first without a mirror | 1, plugin resolution |
| the same with a mirror init script | 0 |
| `./gradlew :gradle-plugin:functionalTest --tests '*SyncHookTest' --tests '*AndroidFontVersionTest'` on `fb75ea90`, mirror only on the outer build | 1, the fixture builds could not resolve from Maven Central |
| the same with the mirror also in the TestKit home | 0 |

So the functional tests, the Android ones too, run on this kind of machine. Each brief says how.

## Noticed and not changed

- `specs/001-consumer-catalog-bridge/tasks.md:197` says `ssrCatalogIndex` is built. Only the step is.
- `ssrCatalogBundle` collects other modules' parts only with T105. Until then an app with feature modules gets a catalog of its own module only.
- The renderer entries and the renderer index, which `contracts/build-tooling.md` gives to the part and bundle steps, are T055. No brief covers them.

## Open questions for the owner

1. Should `catalogFileSizeLimit` also raise what part and bundle write? It needs a public size cap on the writers of `catalog-model`. Choice taken: no.
2. `mode=check`: T047 asks to decide whether to remove it. research.md R16 says created bridges no longer need it. Choice taken: the Gradle plugin does not turn it on and nothing is removed. No brief touches it. If it is removed, FR-036 and T101 need a look.
3. Variants share one version until T092. `ssrCatalogDump` of a module with `debug` and `release` writes one folder twice, and the last wins. Choice taken: allow it, since the check then fails for a variant that differs.
4. The briefs add public API that no contract writes word for word: `SourceNames` and `PartNames.of` in `tooling`, `CatalogVersionResource` in `core`, and new names in `CatalogStepNames`. Choice taken: add them.
5. `ssrCatalogSync` takes only `https` and file paths. No setting opts in to anything else, as for fonts. Choice taken: add none.
