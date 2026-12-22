Crew role: worker · Dispatched by: engineering-manager · Item: #47 (a Gradle plugin test that runs out of memory)

# Goal and why

`SsrComposeBuildCacheTest`, "given the same project in two folders, when the second compiles, then it takes the compile from the cache", failed once in a full build of a branch that does not touch the Gradle plugin. The Gradle daemon that TestKit starts for the test ran out of Metaspace. It can stop the checks of any pull request. Give these test builds the memory settings that the Android test builds already have.

# Size

Small: one setting in the shared test fixtures, and the proof.

# Skills

`build-and-verify`, before the first Gradle command. Read `.ai/rules/testing.md` and `.ai/rules/code-style.md` too.

# Base

`main` at `32636dd5`. Your branch: `test/47/fixture-daemon-memory`.

# Facts

- The output of the failed test says: "The currently configured max heap space is '512 MiB' and the configured max metaspace is '384 MiB'", then `java.lang.OutOfMemoryError: Metaspace`. Those two values are Gradle's defaults.
- `gradle-plugin/src/functionalTest/kotlin/dev/tonholo/ssrcompose/gradle/testing/FixtureProject.kt` writes `settings.gradle.kts` and `build.gradle.kts`, and no `gradle.properties`. So its builds get the defaults.
- `AndroidModuleFixture.kt:80` and `KmpAndroidFixtureProject.kt:43`, in the same folder, each write `org.gradle.jvmargs=-Xmx2g -XX:MaxMetaspaceSize=1g`. They never failed this way.
- TestKit keeps one daemon for builds with the same JVM settings, so one daemon serves many tests and its Metaspace fills up over the run.
- `FixtureSettings.kt` in the same folder is the place where the fixtures already share what every test build has.

# What to change

1. Put the `org.gradle.jvmargs` line in one place that the fixtures share, next to the settings script in `FixtureSettings.kt` or in a small file beside it. `AndroidModuleFixture` and `KmpAndroidFixtureProject` use it from there and keep their own other properties.
2. `FixtureProject` writes a `gradle.properties` with it. Check first that no test writes its own `gradle.properties` through `addFile`; if one does, keep that test's lines too.
3. No test changes what it asserts. No comment is needed in the code: the name of the constant says what it is.

# Proof

- Before the change: run `SsrComposeBuildCacheTest` again and again on the same daemon, or the whole functional test task, and look for the Metaspace error or the "running out of JVM Metaspace" warning in the results under `gradle-plugin/build/test-results/functionalTest`. If you cannot get it in 5 runs, make it certain another way: write `-XX:MaxMetaspaceSize=256m` for the fixture and show the same error.
- After the change: the whole functional test task passes 3 times in a row, and the output of the builds has no Metaspace warning.
- Give the time of the functional test task before and after, from the same machine, because more memory for each daemon could make it slower or make the machine swap.
- If the Android tests cannot run on your machine, say which ones and why, and run all the others.

# Commands

- `./gradlew :gradle-plugin:functionalTest --rerun`
- `./gradlew :gradle-plugin:check :gradle-plugin:detekt`
- The full check of the common rules is not needed: only test sources of one module change.

# Commit

`test(gradle-plugin): give the fixture builds the memory of the android ones`. One commit.

# What could go stale

Search `MaxMetaspaceSize` in the repository after the change. The fixtures hold it once. The root `gradle.properties` and the sample builds have their own value, which stays.

# Out of scope

Production code of the plugin, the CI workflow, the split of the functional tests into two parts, issue #423.

# When stuck

Stop and write in the report what you tried and what you saw. Do not raise the memory above the values named here.
