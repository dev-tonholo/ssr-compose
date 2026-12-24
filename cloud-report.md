# Run report: 423 functional inputs

## Result

A producer code edit now runs the functional tests again. A consumer edit and a comment edit in the producer do not.

- Work branch: `test/423/functional-test-inputs`, based on `fb75ea90`.
- Commit, and last code commit: `bd4f8f3 test(gradle-plugin): run the functional tests again when a module they build changes`.
- Changed: `gradle-plugin/build.gradle.kts` only, 36 lines added and 1 removed.

## What I did

- New resolvable configuration `builtByFixturesClasspath` with `projects.producer`. Only the project jars are inputs (`producer`, `producer-text-layoutlib`, `core`), with classpath normalization. External artifacts such as layoutlib are filtered out, because the version catalog already covers their versions.
- `fixtureBuildFiles` is now a file tree with relative paths: `settings.gradle.kts`, the root and every module build file, `gradle.properties`, the version catalog, and `build-logic` (settings, build file, `src/main`). The fixtures include the whole repository, so Gradle configures every module.
- The fixtures that depend on the producer are the ones on `NamedBridgeFixture` (`NamedBridgeSourcesTest`, `NamedBridgeIncrementalTest`, `SsrComposeBuildCacheTest`) and `NamedBridgeToolchainTest`. No fixture depends on `consumer` or `core-testing`. The other modules they reach were already on the test class path.
- I printed the inputs of the task to check them. There is nothing from `.gradle/`, and from `build/` only jars and the test's own classes and resources.

## The task was not split

A JUnit tag on the producer tests plus a second task is not simple here. To keep `functionalTest` running everything it would have to depend on the new task, and then `--tests` and the shard filter must be passed to both, or CI must name both (the workflow is out of scope). A new producer test without the tag would also reuse a cached pass without any sign, which is the fault this item fixes.

## Proof

All runs used a throwaway local build cache, `--build-cache` and `--configuration-cache`. "Filtered" means `--tests '*NamedBridgeSourcesTest' --tests '*SsrComposePluginTest'`.

| Step | Tree | Edit | Scope | Outcome of `functionalTest` | Time | Exit |
|---|---|---|---|---|---|---|
| Base run | base | none | full | executed, 62 tests pass | 212 s | 0 |
| 1 | base | producer code line, clean `gradle-plugin/build` | full | `FROM-CACHE` (the fault) | 1 s | 0 |
| First run after | new | none, clean | full | executed, pass | 293 s | 0 |
| 5 | new | none | full | `UP-TO-DATE` | 3 s | 0 |
| 5 | new | none, clean | full | `FROM-CACHE` | 1 s | 0 |
| 3 | new | `consumer/src/commonMain` string, clean | full | `FROM-CACHE` | 2 s | 0 |
| 2 | new | producer code line, clean | full | executed, pass | 266 s | 0 |
| 4 | new | convention plugin string | filtered | executed: `fixtureBuildFiles ... PublishingConventionPlugin.kt has changed` | 101 s | 0 |
| 4 | new | blank line in `settings.gradle.kts` | filtered | executed: `fixtureBuildFiles ... settings.gradle.kts has changed` | 75 s | 0 |
| Extra | new | KDoc text in a producer file, same line count | filtered | producer recompiled, same jar, `UP-TO-DATE` | 1 s | 0 |

Step 6: the configuration cache was stored on the first run after the change and reused on the runs of steps 5, 3 and 2.

Step 7, `:gradle-plugin:functionalTest` after a producer edit:

- As CI sees it: 1 s before (stale cache hit), 266 s after (the tests run).
- Both sides forced to execute, back to back, with `--rerun --no-build-cache`: 276 s with the base build file, 259 s with the new one. Building the producer on the outside adds nothing measurable.

## Tests

No new test was added. The change is build configuration, and the proof is the runs above. Step 1 is the failing side: without the new inputs the producer edit returns `FROM-CACHE`.

## Other commands

- `./gradlew build -x functionalTest --continue --configuration-cache`: exit 1. The only failure is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which is expected as root.
- `./gradlew :gradle-plugin:detekt :gradle-plugin:test --configuration-cache`: exit 0.
- `python3 .ai/scripts/check-links.py`: exit 0.
- `python3 .ai/scripts/sync-agents.py --check`: exit 0.

## Environment

- Maven Central answered 429. I used the Google mirror through init scripts outside the repository.
- TestKit keeps its Gradle home under `gradle-plugin/build`, so for these runs an outside init script set `org.gradle.testkit.dir` to a persistent folder. It was the same on both sides of each comparison.
- The first base runs failed for network reasons (exit 1, before the mirror reached the fixtures). The base run in the table is a later clean one.
- One command of mine was blocked by the permission check. It held a useless `rm -rf /dev/null`. I removed it and ran the steps without any deletion.

## Skipped

- No device or emulator steps. The change does not touch runtime code.
- `CONTRIBUTING.md` and the build skill say nothing that became untrue, so they are unchanged.

## Noticed, not changed

- A producer change now also runs the `android` part in CI, although none of its classes use the producer.
- `gradle/wrapper/gradle-wrapper.properties` is not declared as an input. It decides which Gradle the fixtures run.
- If a fixture starts to depend on another module of this repository, that module must be added to `builtByFixtures`.

## Open questions

- Should the wrapper properties be an input too? I left it out, to stay with the files the fixtures read as build files.
