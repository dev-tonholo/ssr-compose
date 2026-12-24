PASS

# Review of 52-bridge-module-option

Head `4511d82`, base `fb75ea90`. No critical, major or medium finding. Four minor findings and nits, none blocks. The first one is the only case where "a bad value is a clear compile error" does not hold, so raise it if that line is strict.

## Findings

### Minor: a comma in `moduleName` fails with a message that does not help
`gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/SsrSubpluginOptions.kt:39`

`producer { moduleName = "a,b" }` in a real TestKit build gives only `e: Wrong plugin option format: null, should be plugin:<pluginId>:<optionName>=<value>`. It names neither `moduleName` nor the value, and says nothing about what to write. The compiler splits plugin options at commas before the plugin sees them. The build does fail, so nothing wrong is built. The worker expected this and did not run it. Fix: refuse a comma in the Gradle plugin with the same text as the compiler check.

### Minor: no test guards that a change of the option compiles the module again
`SsrSubpluginOptions.kt:40`

With `SubpluginOption` changed to `InternalSubpluginOption`, `SsrComposeModuleName*`, `SsrComposeCompileInputs*`, `SsrComposeBuildCache*` and `NamedBridge*` all pass (23 of 23). With that change my probe saw `compileKotlin` `UP_TO_DATE` after `moduleName` changed. The head is right: it compiles again. The brief asks for a normal option for this reason. Fix: one TestKit test that changes `moduleName` and expects the compile to run.

### Minor: no test guards that the default comes from the whole module path
`SsrSubpluginOptions.kt:39`

With `project.path` changed to `project.path.substringAfterLast(':')`, the same 23 tests pass, because both Gradle tests use a set name or the root project. Two modules `:a:server` and `:b:server` would then get one name. The head is right: my probe saw `:feature:checkout` give `feature_checkout` and `:tools:my-App` give `tools_my_app`. Fix: let the default test use a nested module.

### Nits
- `contracts/build-tooling.md` says the build fails for a bad name, set or derived. It fails only in a module that holds a catalog. `docs/limitations.md` says this correctly.
- `BridgeLimits.kt` still has its own list of Windows device names next to the new `isWindowsDeviceName`.

## The points to look at first

1. Bad values. Through Gradle: empty, `a=b`, `a b`, `a:b`, `/home/x`, `Server`, `é`, a module `:con` and a module path of 70 characters each fail with the message that says to set `producer { moduleName = "..." }`. A comma does not (first finding). Through the compiler: empty and `/x/y` give the same message, and two values give "Multiple values are not allowed for plugin option ...:bridgeModule". A missing option takes Kotlin's module name. A module with no catalog is not checked. A module `:2024` could not be configured in my fixture, because Gradle stopped first on its project accessors. `moduleName = "2024"` gives the right message.
2. Recompile. With the build cache and the configuration cache: unchanged is `UP_TO_DATE`, a changed `moduleName` compiles, a value equal to the default takes the earlier result from the cache, and a second folder takes the compile `FROM_CACHE`.
3. Two modules and unnamed components. This delivery changes neither: bridge classes still carry Kotlin's module name, and `TwoModuleBridgeTest` passes. Module paths that give one name, such as `:feature-checkout` and `:feature:checkout`, are accepted today. The design's collision error for that comes with slices 5 and 6.
4. Absolute paths. The default comes from `project.path`, and a set value with a slash is refused. The index path stays an internal option. The second folder took the compile from the cache.

## The checks of the task

1. Every line of the brief is done, but for the case in the first finding. No enum is created. The three files of the other worker are untouched.
2. New effect on users: a module that holds a catalog and has a path such as `:con`, one that starts with a digit, or one over 64 characters now fails to compile until `moduleName` is set, although no enum uses the name yet. The design asks for it, and the worker reported the same for plain `kotlinc`.
3. Probes are described above. They were throwaway tests and are not committed.
4. Breaks on the head, each undone. Turned red: replace each character on its own (1), default locale (1), skip the name check (7), no device name check (1), compare only bridge packages (3), enum package without case folding (1), fail without the option (2), ignore the set name (1), use the folder's name (1). Stayed green: the two in the findings.
5. Commits alone: `:catalog-model`, `:compiler-plugin` and `:gradle-plugin` `test` and `detekt` gave exit 0 on `3abb989`, `829ce7b` and `4511d82`. The run on `829ce7b` was up to date from the two other runs, which have the same inputs.
6. Rules: the three messages are one line each with no trailer. No `!!`, wildcard import or new concurrency. Comments are short KDoc.
7. Documents: see the first nit.

## Commands

All with `LANG` and `LC_ALL` at `C.UTF-8`, and a Maven Central mirror in init scripts outside the repository and in the TestKit home under `build/`.

| Command | Exit |
|---|---|
| `./gradlew :catalog-model:test :compiler-plugin:test :gradle-plugin:test :catalog-model:detekt :compiler-plugin:detekt :gradle-plugin:detekt --configuration-cache` | 0 |
| `./gradlew :gradle-plugin:functionalTest --tests '*SsrComposeCompileInputs*' --tests '*SsrComposeModuleName*' --tests '*SsrComposeBuildCache*' --tests '*NamedBridge*' --configuration-cache` | 0, 23 tests |
| `./gradlew build -x functionalTest --continue --configuration-cache` on `4511d82` | 1: only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Not checked

- Nothing on a device or emulator.
- I did not rerun the worker's red runs against the base.
- The rest of `functionalTest`, `scaleTest`, and a Kotlin Multiplatform or Android producer module.
- This delivery and `52-scalar-and-list-kinds` were not merged together. Both change `docs/limitations.md` at the same place, so expect a small conflict there.
