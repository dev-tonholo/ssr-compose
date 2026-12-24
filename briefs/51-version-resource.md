Crew role: worker · Dispatched by: engineering-manager · Item: #51 (part 5 of 5, the catalog version resource)

# Goal and why

An app knows at run time which catalog version it was built with, so it can send it at the handshake without the developer writing it twice. The build writes it into a resource, and the consumer reads it. The font version already works this way.

# Size and reason

About 300 changed lines over `core`, `tooling`, `gradle-plugin` and `consumer`. It copies the font version.

# Skills

`build-and-verify`. `system-architecture`, since it touches `core`, which both sides share.

# Facts and decisions

### Base, branch and machine

- Read `common.md` of the branch `crew/cloud-briefs` first: `git fetch origin crew/cloud-briefs`, then `git show origin/crew/cloud-briefs:common.md`.
- Base: the newest commit of `main` that holds all of these. Check each with `git cat-file -e origin/main:<path>` and stop when one is missing: `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/CatalogAppTasks.kt` (briefs 1 and 2, which go first), `tooling/src/main/kotlin/dev/tonholo/ssrcompose/tooling/CatalogStepNames.kt`.
- Your branch: `feat/51/version-resource`. Your report branch: `crew/report-51-version-resource`.
- Line numbers in this brief are from `main` at `fb75ea90` plus the branches of #49 and #50. They may have moved by a few lines.

### What the contracts say

- `contracts/build-tooling.md`, Fonts: the font version resource is `ssrcompose/font-version`, "as for the catalog version". It is a Java resource added to each Android variant through `variant.sources.resources`. Only the module that sets `catalogVersion` writes it. "Its path is defined once, in `core`, outside `META-INF`" (ADR 0022).
- T047 (`tasks.md:197`): the build writes each variant's catalog version into a generated resource that `<consumer>/internal/CatalogVersionLoader.kt` reads.
- A version per variant is T092. Every variant gets the project's `catalogVersion` now.

### The font version, which this copies

- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/font/FontVersionResource.kt:7-28`: `public object` with `PATH`, `write(version)` and `read(bytes)`. The bytes are the label in UTF-8 and nothing else.
- `tooling/.../font/FontVersionResourceStep.kt`: empties the resource folder and writes the resource. It throws `StepException` for a version that is not valid.
- `gradle-plugin/.../tasks/FontVersionTask.kt`: `@CacheableTask`, `version` as `@Input`, `resourceFolder` as `@OutputDirectory`.
- `gradle-plugin/.../AndroidFontVersions.kt:15-55`: reacts to the three Android plugins and adds one `ssrFontVersion<Variant>` per variant. All Android types of the plugin stay in this one file (ADR 0022).
- `tooling/.../CatalogVersions.kt`: `internal fun catalogVersionOf(text: String): CatalogVersion` throws `StepException`.
- `core/.../catalog/CatalogVersion.kt`: `CatalogVersion(value)` throws `IllegalArgumentException`.

### Decisions

- `CatalogVersionResource` in `core`, package `dev.tonholo.ssrcompose.core.catalog`, with `PATH = "ssrcompose/catalog-version"`, `write(version: CatalogVersion): ByteArray` and `read(bytes: ByteArray): CatalogVersion`. `read` throws `IllegalArgumentException`.
- Task `ssrCatalogVersion<Variant>`, only for a consumer module that sets `catalogVersion`. A module may have no `fonts { }` block and still get this task.
- The loader is `internal`, in `consumer/src/androidMain/`, since only Android builds write the resource. It returns `CatalogVersion?`, null when the resource is absent. It takes a `ClassLoader` so a host test can give it one.
- Nothing calls the loader yet. The form of `SsrScreen` that needs it is T055. Do not add public API to `consumer`.

# Files to change

| File | Change |
|---|---|
| `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/catalog/CatalogVersionResource.kt` | new |
| `core/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/catalog/CatalogVersionResourceTest.kt` | new |
| `tooling/.../CatalogVersionResourceStep.kt` | new |
| `tooling/.../CatalogStepNames.kt` | add `VERSION = "ssrCatalogVersion"` |
| `gradle-plugin/.../gradle/tasks/CatalogVersionTask.kt` | new |
| `gradle-plugin/.../gradle/AndroidFontVersions.kt` | add the catalog version. Rename the file and class to `AndroidVersionResources`, and `SsrComposePlugin.kt:19` with it |
| `consumer/src/androidMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/CatalogVersionLoader.kt` | new |
| `consumer/src/androidHostTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/CatalogVersionLoaderTest.kt` | new |
| `gradle-plugin/src/functionalTest/kotlin/dev/tonholo/ssrcompose/gradle/AndroidCatalogVersionTest.kt` | new |
| `gradle-plugin/build.gradle.kts` | add it to `androidShardClasses` (`:66-70`) |
| `specs/001-consumer-catalog-bridge/contracts/build-tooling.md` | add a row for `ssrCatalogVersion<Variant>` in the app's table |
| `specs/001-consumer-catalog-bridge/tasks.md` | in the lines of T040, T047 and T054, name the resource and the loader as built. Leave the boxes open: nothing calls the loader yet |

# Exact text or example

`catalogVersion = "3"` gives the resource `ssrcompose/catalog-version` with the one byte `3`.

The fixture is `AndroidModuleFixture`. Its default block is `consumer { catalogVersion = "1" }`, and `builtEntry("ssrcompose/catalog-version")` reads the value from the APK or AAR. Pass `fontsBlock = ""` for a module with no fonts. See `AndroidFontVersionTest.kt`.

### Commits

1. `feat(core): define the catalog version resource`
2. `feat(gradle-plugin): write the catalog version into each Android variant`
3. `feat(consumer): load the catalog version the build wrote`

# Commands


Run all from the repository root, one Gradle command at a time, after `export LANG=C.UTF-8 LC_ALL=C.UTF-8`.

Maven Central may answer 429 here. If it does, write this to `/tmp/mirror.gradle` and add `-I /tmp/mirror.gradle` to each Gradle command:

```groovy
def mirror = 'https://maven-central.storage-download.googleapis.com/maven2/'
def first = { repos -> def m = repos.maven { url = mirror }; repos.remove(m); repos.addFirst(m) }
settingsEvaluated { settings ->
    def plugins = settings.pluginManagement.repositories
    if (plugins.isEmpty()) plugins.gradlePluginPortal()
    first(plugins)
    first(settings.dependencyResolutionManagement.repositories)
}
```

The fixture builds of the functional tests do not see `-I`. Copy the script into both TestKit homes too:

```sh
mkdir -p /tmp/.gradle-test-kit-root/init.d gradle-plugin/build/tmp/functionalTest/work/.gradle-test-kit/init.d
cp /tmp/mirror.gradle /tmp/.gradle-test-kit-root/init.d/
cp /tmp/mirror.gradle gradle-plugin/build/tmp/functionalTest/work/.gradle-test-kit/init.d/
```

| When | Command | Pass |
|---|---|---|
| before each commit in `core` | `./gradlew :core:jvmTest :core:testAndroidHostTest :core:detekt` | exit 0 |
| before each commit in `consumer` | `./gradlew :consumer:testAndroidHostTest :consumer:detekt` | exit 0 |
| before each commit in `tooling` | `./gradlew :tooling:test :tooling:detekt` | exit 0 |
| before each commit that touches `gradle-plugin` main code | `./gradlew :gradle-plugin:detekt :gradle-plugin:test` | exit 0 |
| while you write a functional test | `./gradlew :gradle-plugin:functionalTest --tests '*AndroidCatalogVersionTest'` | red first, then exit 0 |
| once, on the last code commit | `./gradlew :gradle-plugin:functionalTest --continue` | exit 0. It takes long, so run it in the background |
| once, on the last code commit | `./gradlew build -x functionalTest --continue --configuration-cache` | only the test `common.md` names fails |
| before the last push | `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check` | exit 0 |

Android works on this kind of machine (`ANDROID_HOME` is set). No device is needed.

# Done

| Test | Break that must make it fail |
|---|---|
| `given a version, when written and read, then it is the same` | write the version with a trailing newline and read with no trim |
| `given bytes that are no version, when read, then it fails` | return a fixed version on failure |
| `given an application with catalogVersion, when built, then its APK holds the version` | do not add the folder to `variant.sources.resources` |
| `given a library with catalogVersion, when built, then its AAR holds the version` | leave out the library plugin |
| `given a multiplatform Android library, when built, then its AAR holds the version` | leave out that plugin |
| `given a module with no catalogVersion, when built, then it holds no version` | write it for every consumer module |
| `given the resource, when loaded, then it gives the catalog version` | return null always |
| `given no resource, when loaded, then it gives nothing` | throw when the stream is null |

The last two are host tests: `./gradlew :consumer:testAndroidHostTest`. The core tests run with `./gradlew :core:jvmTest :core:testAndroidHostTest`.

# What could go stale

- `AndroidFontVersionTest` must stay green after the rename.
- ADR 0022 says all Android types are in one file. Keep it so.
- `grep -rn 'AndroidFontVersions' gradle-plugin specs docs`.

# Out of scope

- The renderer index, which is also a resource (T055). `SsrScreen` without bindings (T055). A version per variant (T092).
- Desktop: no resource is written for a JVM consumer.

# When stuck

If a fact here does not match the code, take the choice that changes less and write the question in your report. Stop and report when a step of `tooling` named here does not exist or has another signature, or when a test can only pass with `@Suppress`. Put the command, its exit code and the first error in the report.

# Report

`cloud-report.md` on your report branch, as `common.md` says. Give `done`, `partly done` or `stopped`, the commits, each command with its exit code, the red output of each new test, the assertion that failed for each break, what you skipped and why, and your open questions.
