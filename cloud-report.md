# Run report: #118 (T109), part 1

Verdict: done. Both files list the ten root modules, and the `poc/` rows and steps are under their own heading.

Branch `docs/118/registry-and-build-skill`, last code commit `bb47abd` (`docs: list the library modules in the agent build files`), base `fb75ea90`. The commit was pushed before the Gradle commands finished. They all ran afterwards on the same tree and no edit was needed.

## Commands

The machine was rate limited by Maven Central (HTTP 429), and Gradle then treated the artifacts as missing. Every Gradle command below ran with a local init script, kept outside the repository, that reads Maven Central through Google's public mirror. The nested TestKit builds of `functionalTest` needed the same script in their Gradle home. `LANG` and `LC_ALL` were `C.UTF-8`.

| Command | Exit |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only the known `LayoutlibRuntimeUnpackTest` failure |
| `./gradlew build --continue` | 1, only the known `LayoutlibRuntimeUnpackTest` failure |
| `./gradlew :catalog-model:test` | 0 |
| `./gradlew :producer:test` | 0 |
| `./gradlew :producer-text-layoutlib:test` | 1, only the known failure |
| `./gradlew :compiler-plugin:test` | 0 |
| `./gradlew :tooling:test` | 0 |
| `./gradlew :gradle-plugin:test` | 0 |
| `./gradlew :core:jvmTest` | 0 |
| `./gradlew :consumer:jvmTest` | 0 |
| `./gradlew :contract-tests:jvmTest` | 0 |
| `./gradlew :core-testing:jvmTest` | 0 |
| `./gradlew :consumer:compileAndroidDeviceTest` | 0 |
| `./gradlew :gradle-plugin:functionalTest --rerun` | 0 |
| `./gradlew help --task :producer:scaleTest` | 0 |
| `./gradlew help --task :producer:loadTest` | 0 |
| `./gradlew help --task :consumer:connectedAndroidDeviceTest` | 0 |
| `./poc/gradlew -p poc build detekt` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The test tasks run after the first full check were up to date, so they reuse its results.

The first runs, without the init script, all exited 1 on dependency resolution.

## Skipped

- `:consumer:connectedAndroidDeviceTest` and the other device steps, since there is no device.
- `scaleTest` and `loadTest` were checked with `help --task` only, as the brief says.
- The commands of the samples are not repeated in the skill. It links to `README.md`, so they were not run.

## Stale sentences for part 2

- `.ai/rules/architecture.md` rule 1: "`consumer`, `producer` and `compiler-plugin` still have one trivial class each and no feature code yet." All three have feature code. The rule also does not name `catalog-model`, `producer-text-layoutlib`, `tooling`, `gradle-plugin` or `contract-tests`.
- `.ai/rules/testing.md` table: it has rows for `core`, `core-testing` and the Android host tests of `contract-tests` only. There is no row for `catalog-model`, `consumer`, `producer`, `producer-text-layoutlib`, `compiler-plugin`, `tooling`, `gradle-plugin` or `contract-tests` on the JVM.
