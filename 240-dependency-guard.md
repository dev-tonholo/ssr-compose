Crew role: worker · Dispatched by: engineering-manager · Item: #240

# Goal and why

Compose decides the Skiko and AndroidX Compose test versions (ADR 0027). A newer version that another dependency asks for still wins, and a newer test library is silent. A check must fail the build then.

# Size and reason

Medium. A new Gradle plugin in four modules, and a trial that can fail.

# Skills

`build-and-verify`, `add-dependency`.

# Facts and decisions

Base `main` after #294 slice A and #116 have merged. Branch `build/240/dependency-guard`.

- Plugin id `com.dropbox.dependency-guard`, version `0.5.0`, on the Gradle Plugin Portal. It goes in `gradle/libs.versions.toml` under `[plugins]`.
- Apply it only to `producer`, `compiler-plugin`, `consumer` and `contract-tests`. Never to the root project.
- Configurations, checked to exist: `producer` and `compiler-plugin` `testRuntimeClasspath`; `consumer` and `contract-tests` `androidDeviceTestRuntimeClasspath`.
- DSL of 0.5.0: `dependencyGuard { configuration("name") { baselineMap = { line -> ... } } }`. `baselineMap` is `(String) -> String?`; null drops the line. There are also `allowedFilter`, `tree`, `artifacts`, `modules`.
- Keep only lines of the groups `org.jetbrains.skiko`, `org.jetbrains.compose` and `androidx.compose` (with subgroups). Write the filter inside the lambda, so that it captures nothing of the build script.
- Tasks: `dependencyGuard` compares and is added to `check` when the `base` plugin is applied; `dependencyGuardBaseline` writes. Baselines go to `<module>/dependencies/<configuration>.txt`. A failure message already names `./gradlew <module>:dependencyGuardBaseline`.
- The trial must pass on a Kotlin Multiplatform Android module with AGP 9.5.3 (`gradle/libs.versions.toml:4`) and with the configuration cache. If it cannot, stop and report. Gradle dependency locking is the fallback in the issue and is a separate brief.
- Today the Linux Skiko runtime resolves to 0.156.1.

# Files to change

- `gradle/libs.versions.toml`
- `producer/build.gradle.kts`, `compiler-plugin/build.gradle.kts`, `consumer/build.gradle.kts`, `contract-tests/build.gradle.kts`, and the root `build.gradle.kts` if the other plugins are declared there with `apply false`
- add the four baseline files
- add `docs/adr/0044-dependency-guard.md` (next free number after 0043; check) and its row in `docs/adr/README.md`

# Tests

A build rule is tested by breaking it. Revert each break and keep none.

| Check | Break that must make it fail |
|---|---|
| `:producer:dependencyGuard` | force a different `org.jetbrains.skiko` version on `testRuntimeClasspath` |
| `:compiler-plugin:dependencyGuard` | the same |
| `:consumer:dependencyGuard` | add `androidx.compose.ui:ui-test-junit4` with a newer version to the device test dependencies |
| `:contract-tests:dependencyGuard` | the same |
| all four pass | add or bump a dependency outside the three groups, for example the fonts |

# Exact text or example

A baseline line reads `org.jetbrains.skiko:skiko-awt-runtime-linux-x64:0.156.1`.

# Commands

- `./gradlew dependencyGuardBaseline`
- `./gradlew dependencyGuard --configuration-cache`, twice; the second run reuses the cache
- the full check of the common rules
- time `dependencyGuard` alone, 3 runs, with and without the plugin in `check`

# Done

All five checks shown, the cost reported, `git grep -n "/home\|/root" -- '*/dependencies/*.txt'` finds nothing.

One commit: `build: guard the versions Compose picks`.

# What could go stale

ADR 0027's consequence that nothing checks the resolved versions: link the new ADR from the new one only, do not edit 0027. `CONTRIBUTING.md` may say how to update a baseline; add one sentence.

# Out of scope

Other modules, `samples/`, `poc/`, version changes.

# When stuck

Report the exact Gradle error.

# Report

Verdict, commit, commands with exit codes, each break's output, the cost.
