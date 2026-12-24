Crew role: worker · Dispatched by: engineering-manager · Item: #294, R21 slice A

# Goal and why

#294 makes every UI input immutable. This first slice adds the dependencies to `core`, two serializers, the Compose compiler reports and the first `@Immutable` mark. Slices C and D build on it. It also proves two things the design has not checked.

# Size and reason

Small to medium. A few files, but it touches the public dependencies of `core`.

# Skills

`build-and-verify`, `add-dependency`, `system-architecture`.

# Facts and decisions

Base `main` at `fb75ea90`. Branch `refactor/294/immutable-slice-a`.

Design: `specs/001-consumer-catalog-bridge/design/R21-immutable-collections.md`, and ADR 0033 (accepted). The design says:

- "`core` declares both as `api` in `commonMain`": `kotlinx-collections-immutable` and `androidx.compose.runtime:runtime-annotation`.
- "`ImmutableListSerializer<T>(element: KSerializer<T>)` delegates to `ListSerializer(element)` and decodes with `toImmutableList()`." "`ImmutableMapSerializer<K, V>(key, value)` delegates to `MapSerializer(key, value)` and decodes with `toImmutableMap()`." "Each uses its delegate's descriptor." Both are `internal`, in `K/core/data/internal/`, beside `Base64ByteArraySerializer.kt`.
- "Maps keep insertion order." Never `persistentHashMapOf` or `toPersistentHashMap()`.
- "The compose convention writes the Compose compiler reports to `build/compose-reports`. Nothing fails on them yet."
- "`@Immutable` on `DocumentNode.Text` alone, since every field of it is already immutable."
- A Dependabot `ignore` entry for `androidx.compose.runtime:runtime-annotation`.

What changed since the design was written:

- The design pins the annotation at 1.12.1. The repository is now on `compose-multiplatform = "1.13.0"` (`gradle/libs.versions.toml:5`), whose `runtime` requires `androidx.compose.runtime:runtime:1.13.0`, which requires `runtime-annotation:1.13.0`. Pin `1.13.0`. ADR 0033 says a person moves the pin with `compose-multiplatform`, so this follows it. Do not rewrite the ADR.
- Screens now travel as CBOR (ADR 0042), and `core` has both `kotlinx-serialization-cbor` and `-json` (`core/build.gradle.kts:15-16`). The serializers must give the same bytes as `List` and `Map` in both formats.

Code facts:

- `gradle/libs.versions.toml:10` has `kotlinx-collections-immutable = "0.5.2"` and line 44 its library. There is no `compose-runtime-annotation` entry.
- `core/build.gradle.kts:13-17`: `commonMain` has `api(libs.kotlinx.coroutines.core)` and two `implementation` lines.
- `build-logic/src/main/kotlin/dev/tonholo/ssrcompose/conventions/ComposeConventionPlugin.kt` only applies the Compose compiler plugin. Configure `ComposeCompilerGradlePluginExtension.reportsDestination` there, to `layout.buildDirectory.dir("compose-reports")`. `build-logic` has `allWarningsAsErrors = true`.
- `.github/dependabot.yml`: the `gradle` ecosystem has groups and no `ignore` key.
- `K/core/document/DocumentNode.kt:64-78` is `Text`. `consumer/.../internal/document/DocumentText.kt:20` is `internal fun DocumentText(node: DocumentNode.Text, ...)`.
- `producer` uses the library with `implementation` (`producer/build.gradle.kts:104`). Making it `api` there is slice B, not this one.

(`K/core/` is `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/`.)

# Files to change

- `gradle/libs.versions.toml`
- `core/build.gradle.kts`
- add `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/data/internal/ImmutableListSerializer.kt` and `ImmutableMapSerializer.kt`
- add `core/src/commonTest/kotlin/dev/tonholo/ssrcompose/core/data/ImmutableSerializersTest.kt`
- `core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/DocumentNode.kt` (the one mark)
- `build-logic/.../conventions/ComposeConventionPlugin.kt`
- `.github/dependabot.yml`
- `specs/001-consumer-catalog-bridge/design/R21-immutable-collections.md` (the version numbers)

# Tests

| Test | Break that must make it fail |
|---|---|
| `given a list and a map, when encoded, then the JSON and CBOR equal those of List and Map` | encode the map as a list of pairs |
| `given a map in a given order, when decoded, then the keys keep that order` | `toPersistentHashMap()`. Pick keys whose hash order differs |
| `given nested immutable collections in a file with UseSerializers, when round tripped, then they are equal` | drop `@file:UseSerializers`; it must not compile |

The third uses a test `@Serializable` class holding `ImmutableList<ImmutableList<Int>>` and `ImmutableMap<String, ImmutableList<String>>`.

For the mark, the proof is the report: run `./gradlew :consumer:compileKotlinJvm`, find `DocumentText` in `consumer/build/compose-reports/*composables.txt`, and show `stable node`. Remove the mark, rebuild with `--rerun-tasks`, show `unstable node`, and put it back.

# Exact text or example

Dependabot, under the `gradle` ecosystem:

```yaml
    ignore:
      - dependency-name: "androidx.compose.runtime:runtime-annotation"
```

# Commands

- `./gradlew :core:jvmTest :core:testAndroidHostTest :core:detekt`
- `./gradlew :contract-tests:jvmTest`
- `./gradlew :core:dependencies --configuration jvmRuntimeClasspath` (only the two new libraries and their Kotlin ones appear, no Compose runtime)
- the full check of the common rules

# Done

Tests pass, the two report lines are shown, no expected JSON or bytes in an existing test changed. Attach to the report the unstable parameters of `producer` and `consumer` from the reports: slice F starts from that list.

Commits, each green alone:

1. `build: write the Compose compiler reports`
2. `feat(core): add serializers for immutable collections`
3. `refactor(core): mark the text node immutable`

# What could go stale

`git grep -n "1\.12\.1\|runtime-annotation\|compose-reports" -- docs specs .ai build-logic .github`. Report hits in ADRs, do not edit them.

# Out of scope

Changing any `List` or `Map` of an existing type (slices B to E), `verifyComposeStability` (slice F), `tasks.md`.

# When stuck

If the report still says `unstable` with the mark, or `@file:UseSerializers` does not reach nested types, stop and report: the design rests on both.

# Report

Verdict, commits, commands with exit codes, red output, the unstable list, skipped checks.
