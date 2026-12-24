Crew role: worker · Dispatched by: engineering-manager · Item: #423 (functional tests reuse a cached pass after a producer change)

# Goal and why

A change in `:producer` can pass CI while the Gradle plugin's functional tests did not run again, although some of them build `:producer`. The test task does not name the producer as an input, so Gradle takes the old result from the build cache. A real break can reach `main` that way. After this change a producer edit runs the tests that build the producer, and an edit in a module that no fixture builds still takes the result from the cache.

# Size

Small to medium: one build file, perhaps one small convention, and proof by runs. Under 150 changed lines.

# Skills

`build-and-verify` before the first Gradle command. Read `.ai/skills/add-dependency/SKILL.md` only if you think you need a new library. You should not.

# Base

`main`. Your prompt names the exact commit. Your branch: `test/423/functional-test-inputs`.

# Facts

- The task is `functionalTest` in `gradle-plugin/build.gradle.kts`, next to `functionalScaleTest`. Both go through `Test.runsFunctionalTests()`, which sets the class path, the property `ssrcompose.repoRoot` and the inputs `fixtureBuildFiles` (`gradle.properties` and `gradle/libs.versions.toml`).
- The class path of the source set `functionalTest` already has `compilerPlugin`, `catalogModel`, `core`, `tooling` and the plugin itself, so a change in those runs the tests again.
- Every fixture includes the whole repository as an included build (`gradle-plugin/src/functionalTest/kotlin/dev/tonholo/ssrcompose/gradle/testing/FixtureSettings.kt`), and Gradle then builds what the fixture asks for. `NamedBridgeFixture.kt` and `NamedBridgeToolchainTest.kt` depend on `dev.tonholo.ssrcompose:producer`. Search the other fixtures for `dev.tonholo.ssrcompose:`, for the plugin id, and for `libs.` entries that lead back to this repository (`FontServerTasksTest`, `FontServerWithoutJavaPluginTest`, `PublishedFonts`, `KmpAndroidFixtureProject`, `AndroidModuleFixture`). Make the list of modules and build files that the fixtures really reach: the producer and what it depends on, the build logic of this repository (its convention plugins, `settings.gradle.kts`, the root build file) and anything else.
- CI runs this task in two parts with `-Pssrcompose.functionalTestShard=android` and `=rest` (the workflow in `.github/workflows/` that runs `functionalTest`). `androidShardClasses` in the build file splits them. A change of the split is not part of this work, which is #418.
- `:producer` has a runtime dependency on a layoutlib artifact of many megabytes. Declare what the fixtures compile and run against, not more.

# What to build

- Declare the producer and the modules it depends on as inputs of the tests that build it, through a resolvable configuration on `projects.producer` whose files are inputs with class path normalization. Then a change of a comment in the producer, which gives the same class files, does not run them again, and a change of code does.
- Declare the build files the fixtures reach as inputs with relative paths. Not whole folders with outputs in them: no `build/`, no `.gradle/`.
- If it is simple, put the tests that use the producer in a task of their own, so that a producer change runs only those, and keep `functionalTest` and `check` running everything. "Simple" means: no second list of class names to keep in step by hand, for example a JUnit tag. If it is not simple, do not do it, and say in the report what it would take.
- The configuration cache must keep working: CI runs with `--configuration-cache`.

# Proof

Use a throwaway local build cache folder. For each step give the outcome Gradle prints for the task (`FROM-CACHE`, `UP-TO-DATE`, executed). To keep the runs short, use `--tests` with one class that uses the producer and one that does not where that is enough, and say when a full run was needed.

1. Before the change: run, edit one line of code in a producer source file, `--build-cache` with a clean `gradle-plugin/build`: the task comes from the cache. That is the fault.
2. After the change: the same edit runs the tests that build the producer.
3. After the change: an edit in `consumer/src/commonMain` still takes the result from the cache.
4. After the change: an edit of a convention plugin and one of `settings.gradle.kts` run them again.
5. After the change: nothing edited, a second run is `UP-TO-DATE`, and with a clean build folder `FROM-CACHE`.
6. The configuration cache is stored on the first run and reused on the second.
7. The time of `:gradle-plugin:functionalTest` for a producer edit, before and after, on your machine.

# Commits

`test(gradle-plugin): run the functional tests again when a module they build changes`. A second commit only if you split the task.

# Commands

- the runs above
- `./gradlew :gradle-plugin:functionalTest --configuration-cache` once in full, in the background. It is slow
- `./gradlew :gradle-plugin:detekt :gradle-plugin:test`

# Texts

`.ai/skills/build-and-verify/SKILL.md` and `CONTRIBUTING.md` only if they say something that is no longer true. Do not write in `.ai/rules/` or `.ai/guidelines.md`.

# Out of scope

The CI workflow, the split into parts, the speed of the tests, the fixtures themselves.

# When stuck

If the inputs make Gradle build the producer before the functional tests on the outside too, that is fine as long as the time in point 7 does not grow by more than a minute. If it does, say so and show the numbers.
