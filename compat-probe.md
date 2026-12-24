Crew role: worker · Dispatched by: engineering-manager · Item: compiler plugin compatibility layer, probe

# Probe: what of our compiler plugin breaks on another Kotlin version

## Goal and why

The project owner wants a compatibility layer in `compiler-plugin`, so that a new Kotlin version or the IDE does not break the plugin. An architect designs it next. This probe gives the facts: which calls into the Kotlin compiler really break, on which version, and how. You deliver a report. No product code changes.

## Size and reason

Medium. The code changes are throwaway, but there are several versions and two kinds of break (source and binary).

## Skills

`build-and-verify` before the first Gradle command. `system-architecture` for the names of the modules.

## Facts and decisions

- Base: `main` at commit `725bf09b2`. Your branch: `crew/compat-probe`, from that commit.
- Kotlin today: `kotlin = "2.5.0"` in `gradle/libs.versions.toml:3`. `kctfork = "0.16.0"` in line 11, which is `kotlin-compile-testing`.
- `compiler-plugin/build.gradle.kts` has `compileOnly(libs.kotlin.compiler.embeddable)` and, for tests, `testImplementation` of `kotlin-compiler-embeddable` and `kotlin-compose-compiler-plugin-embeddable`. Both take the version `kotlin`.
- Main sources: 58 files in `compiler-plugin/src/main/kotlin`. FIR code is in `**/fir/**`, `consumer/*Checker.kt` and `consumer/MarkedComposables.kt`. IR code is in `**/ir/**` and `producer/text/`.
- Versions on Maven Central now: 2.4.0, 2.4.10, 2.4.20, 2.4.21, 2.5.0, 2.5.20-Beta1.
- The enum entries of a choice list are not built. Research R3 in `specs/001-consumer-catalog-bridge/research.md` describes the planned workaround: an unchecked cast and a write into the declaration list of the class.

## Files to change

Throwaway only, never on your work branch as a delivery: `gradle/libs.versions.toml`, `compiler-plugin/build.gradle.kts` and copies of the sources that you need for the probe. Keep each throwaway change as a patch file in the text of the report if it is short, else describe it.

## Steps

Do them in this order, and push the report after each one.

1. Baseline: `./gradlew :compiler-plugin:test` on the base. Note the number of tests and the time.
2. Source break. For each of 2.4.20, 2.4.21 and 2.5.20-Beta1: compile the main sources of `compiler-plugin` against `kotlin-compiler-embeddable` of that version, with the Kotlin Gradle plugin still at 2.5.0. The smallest way is a new version entry used only by the `compileOnly` line. If the metadata of a newer compiler jar cannot be read by Kotlin 2.5.0, add `-Xskip-metadata-version-check` for that run and say so. List every compile error as `file:line`, the symbol, and what changed in the compiler (removed, moved, renamed, other parameters).
3. Binary break. Take the classes of `compiler-plugin` compiled against 2.5.0 and run them on each other version. Two parts:
   - Link check: read every class file of `compiler-plugin/build/classes/kotlin/main` with ASM (it is in the Gradle distribution and on Maven Central) and check that each referenced class, method with its descriptor, and field under `org/jetbrains/kotlin/` exists in the other version's jar, looking through super classes and interfaces. List each missing one with the class of ours that uses it. Check the tool itself first: on 2.5.0 it must report none.
   - Test run: `./gradlew :compiler-plugin:test` with the test class path on the other version for `kotlin-compiler-embeddable` and `kotlin-compose-compiler-plugin-embeddable`, while the main classes stay compiled against 2.5.0. `kotlin-compile-testing` may itself not run on another version. Then say so, and run one small compile through `org.jetbrains.kotlin.cli.jvm.K2JVMCompiler` with the plugin jar on `-Xplugin` instead: one marked composable in consumer mode and one bridge call in producer mode, with the options `SsrCommandLineProcessor` reads.
4. Same check for the sources: `./gradlew :compiler-plugin:test` with everything (compile and test) on 2.5.20-Beta1. Note failures.
5. The enum workaround. In a throwaway test on 2.5.0, build the enum entries the way R3 describes, in the smallest form that compiles, and list every internal compiler symbol it needs. Then run the link check of step 3 on those symbols for the other versions. If you cannot get the workaround to work in 30 minutes, stop this step and list the symbols you know it needs.
6. How the version is read: say what `META-INF/compiler.version` holds in the jar of each version (`unzip -p <jar> META-INF/compiler.version`), and if `KotlinCompilerVersion.VERSION` gives the same.

## Done

A table in the report with one row for each broken symbol: symbol, our file and line, FIR or IR, versions where it breaks, source or binary break, what replaces it. A second table: version, does the main code compile, does the link check pass, do the tests or the small compile pass. If nothing breaks for a version, say so plainly. That is a valid result.

## What could go stale

Nothing. No product file, no document and no task record changes.

## Out of scope

No compatibility layer, no design, no advice on its shape beyond the facts. No version bump. No change to `docs/` or `specs/`.

## When stuck

If one version cannot be tested at all, write why, with the red output, and go on with the next one. Nobody can answer while you run.

## Report

Follow `common.md`. Report branch: `crew/report-compat-probe`. Give each command with its exit code, both tables, and the red output of the first error of each kind.
