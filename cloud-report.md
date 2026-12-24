PASS

# Review: 423 functional inputs

Head `c4883f7376a9fe7eb1b7d7199a351109bc48230b`, base `725bf09b2`. One commit, one file: `gradle-plugin/build.gradle.kts`.

No critical, major or medium finding. The fault in the item is fixed. There are two minor findings and two nits.

## Findings

### Minor: an edit in `core/src/androidMain` still reuses a cached pass

`gradle-plugin/build.gradle.kts:41` and `:76`. The new configuration and the existing class path resolve only the JVM variant of `core`. The Android fixtures also build the Android variant (`:ssr-compose:core:compileAndroidMain`), and its own sources are not an input.

Proof, with `--tests '*KmpAndroidFragmentsTest' --configuration-cache --build-cache`:

1. Run on the head: executed, exit 0.
2. Change `.digest(bytes)` to `.digest(bytes.reversedArray())` in `Sha256.android.kt`: `UP-TO-DATE`, exit 0.
3. Change it to `.digest(noSuchSymbol)`: `UP-TO-DATE`, exit 0.
4. The same tree with `--rerun`: exit 1, `Task :ssr-compose:core:compileAndroidMain FAILED`, `Unresolved reference 'noSuchSymbol'`.

This gap is also on the base. I rate it minor because the only file there is an internal `actual`, which a fixture cannot see when it compiles, and a compile error in it also fails the build of `core` itself. It grows if `core/src/androidMain` gets more code. The worker's report says the other modules the fixtures reach were already on the test class path. That is not true for this variant.

Suggested fix (not run): add `core/src/androidMain` as an input with relative paths. A comment edit there would then run the tests again, which is a small cost.

### Minor, older than this change: two checkouts never share a cached result

`gradle-plugin/build.gradle.kts:92`. `systemProperty("ssrcompose.repoRoot", <absolute path>)` is an input of the task. A second checkout of the same head in another folder, with the same cache, ran the tests again (keys `5cceed53...` and `79f0677e...`).

With the property moved to a `CommandLineArgumentProvider` in both checkouts, as a probe, both got key `89490b66...` and the second was `FROM-CACHE`. So the inputs added by this change are the same in both folders, and this property is the only difference. The item does not ask for this. It can be a follow-up.

### Nit: a comment edit that moves lines runs the tests again

A comment added after line 1 of `FontsScope.kt` changed `producer.jar`, and the task ran. A comment at the end of an existing line gave `UP-TO-DATE`. This matches the item ("gives the same class files"). The worker's summary, "a comment edit in the producer" does not run them, is true only when the line numbers stay the same.

### Nit: the worker's report names an older base and commit

It names `fb75ea90` and `bd4f8f3`. The reviewed commit is `c4883f7` on `725bf09b2`. Both have the same patch id, so the change is the same, but its times were measured on the older base.

## The five points to look at first

1. One line of code, one module at a time, `--tests '*NamedBridgeSourcesTest'`: `producer`, `core` (`commonMain`) and `producer-text-layoutlib` each ran the task again, exit 0. The reason printed was `builtByFixtures` with the jar of the edited module. After the edits were undone, the task was `FROM-CACHE`.
2. A comment in `producer` on an existing line: `UP-TO-DATE`. A line in `consumer/src/commonMain`: `FROM-CACHE`. A comment on a new line: see the first nit.
3. See the second minor finding. No input comes from `.gradle/`. The only inputs from `build/` that this change adds are the project jars.
4. `--dry-run` on base and head. `build`, `build -x functionalTest`, `:gradle-plugin:test` and `:gradle-plugin:build -x functionalTest` have the same task lists. `:gradle-plugin:build` and `:gradle-plugin:functionalTest` now also run the compile and jar tasks of `producer` and `producer-text-layoutlib`. The item allows this, and a plain `./gradlew build` starts nothing new.
5. `./gradlew :gradle-plugin:functionalTest --configuration-cache --build-cache` on the head: executed, 62 tests, 0 failures, exit 0, 361 s with downloads.

## The checks of the review task

1. Scope: only the build file changed. The task was not split, and the report says why. No text in `CONTRIBUTING.md` or the build skill became wrong. The proofs of the item, run again here, all with exit 0:

   | Step | Edit | Outcome |
   |---|---|---|
   | 1, base | producer line, clean `gradle-plugin/build` | `FROM-CACHE`, the fault |
   | 2, head | producer line | executed |
   | 3, head | `consumer` line | `FROM-CACHE` |
   | 4, head | `settings.gradle.kts` | executed |
   | 4, head | convention plugin `ProjectGroup.kt` | executed |
   | extra, head | `consumer/build.gradle.kts` | executed |
   | 5, head | nothing, then clean `gradle-plugin/build` | `UP-TO-DATE`, then `FROM-CACHE` |

   The configuration cache was stored and reused (step 6). I did not measure the before and after times of step 7 again.
2. Readers of the change: `functionalScaleTest` uses the same function and gets the same inputs (read, not run). The generated POM and module metadata of the plugin do not name `producer`.
3. Faults: each finding above has its probe. All probe edits were undone.
4. Tests: the change adds none. It is build configuration, and the runs above are its proof, with the base run as the failing side.
5. Commits: there is one, and the commands here ran on it.
6. Rules: no comment, `!!`, wildcard import or `java.util.concurrent` added. The commit message is one line with no trailer.
7. Documents: I found no document, ADR or `tasks.md` line that this change makes wrong.

## Commands on the head

- `./gradlew :gradle-plugin:detekt :gradle-plugin:test --configuration-cache`: exit 0.
- `./gradlew build -x functionalTest --continue --configuration-cache`: exit 1. The only failure is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which is expected as root.
- `python3 .ai/scripts/check-links.py`: exit 0.
- `python3 .ai/scripts/sync-agents.py --check`: exit 0.

## Environment and skipped

- Maven Central did not serve all artifacts, so init scripts outside the repository added its Google mirror. They also set the local build cache folder and a fixed TestKit folder, the same for both checkouts.
- Nothing needs a device. No device step was run.

## Open questions

- Should `core/src/androidMain` be an input in this delivery, or in a follow-up? I did not block on it.
- The worker asked if the Gradle wrapper properties should be an input. I did not test it. `gradleTestKit()` is on the test class path, so I expect a new Gradle version to change the inputs already, but this is not verified.
