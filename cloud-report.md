# Report: 59-renderer-design

Role: system-architect, design mode. Result: DONE. The design waits for the owner.

- Base: `fb75ea90`. Branch: `docs/59/renderer-design`, documents only.
- Last commit: fde905c `docs(spec): design the created renderers for every value parameter`
- Files: `specs/001-consumer-catalog-bridge/design/T055-consumer-renderers.md` (new), `docs/adr/0044-find-created-renderers-by-class-name.md` (new, Proposed), `docs/adr/README.md`, and links in `research.md` and `design/R7-consumer-renderers.md`

## Result in short

- The renderer goes into the composable's own file, made in IR, with a copy of each default. One call is enough, and 118 optional parameters work.
- A small class in a fixed package, named after the component, is loaded by name on first use. There is no renderer index, no build step and no work at start.
- The Kotlin incremental compiler removes stale renderer classes by itself.

## Probes

Throwaway code in a separate worktree, not committed: a prototype of the IR step, the reads and the loader. Gradle ran with `-I <init script>` that adds the Maven Central mirror named in the task, because the first run failed with "Could not find org.jetbrains:annotations:13.0" (exit 1). `LANG` and `LC_ALL` were `C.UTF-8`.

| # | Command | Exit | Output |
|---|---|---|---|
| 0 | `./gradlew :compiler-plugin:test --tests '*RendererExperimentTest' :consumer:jvmJar :core:jvmJar`, before any change | 0 | BUILD SUCCESSFUL |
| 1 | `./gradlew :contract-tests:jvmTest --tests '*RendererProbeTest' -i`, first try | 1 | two errors in my probe source, fixed |
| 2 | the same | 0 | see below |
| 3 | `./gradlew :contract-tests:jvmTest --tests '*ProbeTest' -i`, with the loader in `consumer` | 0 | see below |
| 4 | `./gradlew :contract-tests:jvmTest --tests '*RendererProbeTest.multi' --tests '*RendererProbeTest.inlined' -i` | 0 | `[t\|hiddent\|kconst\|themed]`, `[t\|t!]` |
| 5 | `./gradlew :contract-tests:jvmTest :consumer:jvmTest --continue`, with the plugin on in `compileTestKotlinJvm` | 0 | BUILD SUCCESSFUL |
| 6 | `./gradlew :consumer:bundleAndroidMainAar :compiler-plugin:test --tests '*compiler.consumer.*' --continue` | 1 | `proguard.txt` in the AAR holds the rule. 5 of the 13 tests of `RendererExperimentTest` fail, and only those: they use `GreetingRenderer` by name. The design deletes them |
| 7 | `./gradlew compileKotlin --info` in a small project with the repository as an included build, once per edit | see the table | see the table |
| 8 | R8 from AGP 9.5.3, `--release --classfile`, without and with the keep rule, then the result run with `java` | 0 and 0 | without: `ClassNotFoundException: dev.tonholo.ssrcompose.renderers.Offer_1`. With: `rendered [a\|A\|a-s\|7\|state1]` |
| 9 | D8 on two jars that hold the same renderer class | not recorded | `Type dev.tonholo.ssrcompose.renderers.Epsilon_1 is defined multiple times` |
| 10 | D8 on 200 composables with four parameters | not recorded | 222,524 bytes with no mark, 449,600 marked, 539,252 marked and without `@NonRestartableComposable` |
| 11 | `java Probe <way> <n>`, 5 new JVMs each | 0 | the start table of the design |

Output of 2 and 3:

```
defaults: [a|A|a-s|7|state1, --, --, a|A|B|7|state1, --, a|A|B|1|state1, --, a|A|a-s|7|state1] defaultCalls=2
kinds: [t|1|1099511627776|1.5|2.5|true|loud|ERROR|[x]|[4]|[5]|[6.0]|[7.0]|[false]|[calm]|null|null|null|3|null|true]
failures: [Kinds.int holds 1099511627776, which does not fit an Int, Kinds.float holds 1.0E300, which does not fit a Float, Kinds.ints holds a wrong item, Kinds.text needs a text value but the screen gave none, Kinds.tone holds the entry x, which the enum Tone does not have]
hard: [word|Modifierr|objword|1word,2word|String|locword|caught]
wide: [001259012117, g0g5859g11117]
pair (expect and actual): [abc|cba, abc|cba]
screen with ComponentBindings {}: [a|A|a-s|7|state1, a|A|a-s|7|state2]
```

In `defaults`, `--` marks a new scope. The empty step is an equal scope, which ran nothing. `state1` shows the kept `remember`. In the screen, `state2` is the shown composition after the off-screen measuring one, which is known behaviour (#183).

Incremental builds (probe 7):

| Edit | Exit | Renderer classes |
|---|---|---|
| private default function changed | 0 | only that file's class written again |
| composable renamed | 0 | old gone, new there |
| file deleted | 0 | gone |
| annotation removed | 0 | gone |
| same name in a second file, no check | 0 | the second silently replaced the first |
| same name, clean build, no check | 0 | one of the two, no message |
| same name, clean build, with the check | 1 | error |
| same name, one file compiled, looking the class up with the compiler's `findClass` | 0 | not found, so this way does not work |
| same name, one file compiled, looking in the output folder | 1 | error, old classes kept |
| moved to a new file, names of two files swapped, a chain of files that need each other | 0 | right, no false error |
| module with only `core` | 0 | none, and no message |
| the same, with the Gradle plugin adding `consumer` | 0 | made |

Checks on the branch: `python3 .ai/scripts/check-links.py` exit 0 (296 links, 0 broken), `python3 .ai/scripts/sync-agents.py --check` exit 0.

## Skipped

- The full `./gradlew build`: the branch holds documents only.
- Everything on a device. No phone time was measured, and the phone numbers in the design are a calculation with an assumed factor.
- The other points the design marks "not checked", such as an Android variant compile of a marked module.

## Changes `tasks.md` needs

- T055: drop `<tooling>/RendererIndex.kt`, `<consumer>/internal/RendererIndexLoader.kt`, "the renderer index" and "stale index entries". Replace the created function's file names with the design's. Move the contract test from `androidHostTest` to `jvmTest`. The note that `:consumer` has no JVM target is out of date.
- T055: take out the last sentence (`ConsumerFonts`) and make it a new item.
- T055: add that the Gradle plugin adds `consumer` to consumer modules.
- T047: `ssrCatalogPart` and `ssrCatalogBundle` write no renderer entries and no index. The bundle step still names both places of a name used in two modules.
- T064 and T075: the files are `renderer/ir/` only, since the FIR generator goes away.

## Noticed and not changed

- Today a module that marks composables and has only `core` gets no renderer and no message. The Gradle plugin adds only `core`.
- Today two marked composables with one name in two packages of one module compile with no error. Only `ssrCatalogPart` (T047, not built) would find it.
- The fragment of a deleted source file stays (#152, known). I saw it again in probe 7.
- `gradle/libs.versions.toml` has Kotlin 2.5.0 and AGP 9.5.3. The `system-architecture` skill still says Kotlin 2.4.21, and its platform limits were measured there.
- Architecture rule 15 speaks of "an empty renderer index". If the owner approves, those words need a change in `.ai/rules/architecture.md`.

## Open questions, all owner decisions in the design

1. Find renderers by class name with no index (ADR 0044). I took yes.
2. New public types behind `@InternalSsrComposeApi`. I took yes.
3. `SsrScreen` with an optional `bindings`, placed after `modifier`, that wins over created renderers. I took yes.
4. The Gradle plugin adds `consumer` to consumer modules. I took yes.
5. A number that does not fit is a `Mismatch`. I took yes.
6. `ConsumerFonts` as an item of its own. I took yes.

What slowed me down: Maven Central was not reachable through the plugin portal at first.
