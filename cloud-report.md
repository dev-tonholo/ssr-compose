CHANGES REQUESTED

# Review of 294-immutable-slice-a

Head 9f7e6ced, base fb75ea90. One major finding.

## Findings

### 1. Major: Android apps with minSdk 23 no longer build

`core/build.gradle.kts:14`, `api(libs.compose.runtime.annotation)`.

`androidx.compose.runtime:runtime-annotation-android:1.13.0` declares minSdk 24. The repository's `min-sdk` is 23 (`gradle/libs.versions.toml`). `:core` had no AndroidX Compose dependency before, so an Android app or library that gets `core` without `consumer` now needs 24. `core-testing` depends on `core` and is in the same position.

Proof: `./gradlew :gradle-plugin:functionalTest` on the head ran 62 tests and 3 failed, all in `AndroidFontVersionTest`, all application fixtures with minSdk 23: `Manifest merger failed : uses-sdk:minSdkVersion 23 cannot be smaller than version 24 declared in library [androidx.compose.runtime:runtime-annotation-android:1.13.0]`. `--tests '*AndroidFontVersionTest'` on fb75ea90 passes 7 of 7. CI runs `functionalTest` (`.github/workflows/pull_request.yml:227`), so the pull request would fail. The worker's full check excludes it.

Fix, one of two, and it is the owner's choice:

- `compileOnly(libs.compose.runtime.annotation)` in `core`. Tried as a probe and undone: `AndroidFontVersionTest` passed, `:core:jvmTest`, `:core:testAndroidHostTest` and both consumer and core compiles passed, and `DocumentText` still reports `stable node`. It differs from ADR 0033 and R21, which say `api`.
- Raise `min-sdk` to 24.

Related and already on `main`: the AAR manifests of `ui`, `foundation` and `runtime` 1.13.0 also declare 24, so an app that uses `consumer` probably needs 24 today while `consumer` declares 23. This was read in the manifests, not built.

### 2. Minor: compile tasks of `consumer` and `producer` are no longer shared by checkouts

`build-logic/.../ComposeConventionPlugin.kt:36-40`. The absolute report path is in `freeCompilerArgs`, which is an input of the compile task, so it is part of the build cache key. `org.gradle.caching` is true and work is done in several worktrees. Proof: `:consumer:clean` then `:consumer:compileKotlinJvm` in two worktrees. On fb75ea90 both say `FROM-CACHE`. On 9f7e6ced the second worktree compiles again. Fix: pass the path in a way that is left out of the inputs (a subplugin option of internal kind). This fix was not tried.

### 3. Minor: R21 now says something the branch proved wrong

`specs/001-consumer-catalog-bridge/design/R21-immutable-collections.md`, "Not checked, and slice A proves both" and the slice A break "drop the file annotation, and it does not compile". It compiles and fails at run time with `SerializationException`. The branch edits this file and leaves both lines. Slices C and D would rely on the compiler to catch a missing `@file:UseSerializers`. Fix: say what happens, and ask for a round trip test for each file that gets the annotation.

### 4. Nit, for slice F

The JVM and Android compiles of `consumer` write report files with the same names, so the last one wins. Both listed the same functions today. After `clean`, a build cache hit writes no report at all. The official `reportsDestination` setting does the same (tried as a probe), so this is not caused by the worker's choice.

## The five points

1. No public Kotlin signature changed, so there is no before and after call to list. `javap -public` of the `core` JVM jar, base against head, adds only `ImmutableListSerializer` and `ImmutableMapSerializer`, which are `internal` in Kotlin. `DocumentNode.Text` gets an annotation only.
2. No list is copied that was not copied before. No existing type changed and nothing in production code uses the new serializers, so a frame of 1,000 rows has the same copies on both sides. One thing does change: `DocumentText` now compares `node` with `equals` and not by instance, so an unchanged row of a new document is skipped. `familyOf` has no side effect, so skipping loses nothing. In slices C and D each decoded list will be copied once more (`ArrayList`, then immutable).
3. Same bytes. A probe encoded one `ProducerMessage.Screen` with every node type, 1,000 texts, values, callbacks, slots and variants, with `MessageCodec.json()` and `MessageCodec.cbor()`. JSON: 228,945 bytes, SHA-256 `297551e8...c731eb8` on both. CBOR: 172,798 bytes, `c8a02fbf...1d938762` on both. `cmp` found no difference, and decode then encode gave the same bytes.
4. This slice hands over no new list. The existing types still hold `List` and `Map`, which a caller can change. That is slices C and D. The new serializers return immutable copies. All fields of `DocumentNode.Text` and of the types they hold are `val`s of immutable types, so the mark is true.
5. On the head: `./gradlew build -x functionalTest` (compiler plugin test sources and contract tests included), `-p samples/app check assembleCurrentDebug`, `:producer-text-layoutlib:publish` then `-p samples/server build`, and `:consumer:assembleAndroidDeviceTest :contract-tests:assembleAndroidDeviceTest` all exit 0, apart from the known root test. The Gradle plugin's fixtures fail, see finding 1. `samples/toolchain-probe` was not built.

## The checks of the task

- Item brief: every file it names is changed and nothing outside the scope. The reports use a compiler option and not the extension, for a reason the report gives.
- Dependencies: the `jvmRuntimeClasspath` of `core` gains `runtime-annotation` 1.13.0 and `kotlinx-collections-immutable` 0.5.2 with their `jvm` artifacts. The classpaths of `consumer` and `producer` are unchanged.
- Breaks, each undone:

| Break | Result |
|---|---|
| `toPersistentHashMap()` | `the keys keep that order`, `AssertionError` |
| drop `@file:UseSerializers` | compiles, then `SerializationException` in the nested round trip |
| write the list reversed | the JSON and CBOR test and the nested round trip fail |
| remove `@Immutable` | the report says `unstable node` |

- The map as a list of pairs break was not run again.
- The baseline counts match the reports: 10 `unstable` parameters in `consumer`, none in `producer`.
- Commits: on 9ff00ab and f0278d8, `detekt`, both test compiles, `:core:jvmTest`, `:core:testAndroidHostTest` and `:contract-tests:jvmTest` exit 0. On 9f7e6ced, `:core:detekt` and the same tests exit 0. The messages are one line with no trailer. The branch merges cleanly with today's `main`, and was not built on it.
- Documents: finding 3. ADR 0033 still names 1.12.1, as the report says.

## Commands

- `./gradlew build -x functionalTest --continue --configuration-cache`: exit 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache".
- `./gradlew :gradle-plugin:functionalTest --continue`: exit 1, finding 1. The fixture builds needed the Maven Central mirror as an init script in the TestKit folder under `build/`.
- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`: exit 0.
- All Gradle commands used an init script outside the repository with the Google mirror of Maven Central.

## Skipped

Anything on a device or emulator, `poc`, and `samples/toolchain-probe`.
