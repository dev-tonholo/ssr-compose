Crew role: worker · Dispatched by: engineering-manager · Item: #256, one font resolver per screen, the probe and its rehearsal

# Goal and why

Today all screens of the producer share one Compose font resolver. The owner agreed to give each screen its own, on one condition: it costs at most 30 KB more per session. That is measured on a real Linux machine that is free for a short time only. You prepare the probe so that the measurement there is one command, and you run it once here to see that it works and what size to expect.

# Size

Small: two throwaway commits, one script, one rehearsal.

# Skills

`build-and-verify` before the first Gradle command.

# Base

`main` at `9aaa610acb795737d6fe3f8f685c1998ca2d1c37`. Your branch: `crew/256-resolver-probe`. It is never merged. It may skip tests, but it must compile.

# Facts

- The design is `git show origin/crew/cloud-briefs:385/design.md`, part "#256 and when a version's resolver is created" and part "Unproven, and the runs that settle it", runs 1 and 2.
- `ScreenScene.kt` lines 56 to 59 in `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/scene/` provide the shared resolver.
- `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/memory/MemoryReport.kt` has a `main` that takes a scenario and a number of screens: `MemoryReportKt live 1000`. `LiveScreenMemoryScaleTest` starts it in a JVM of its own with these flags: `-Xms3g -Xmx3g -XX:+AlwaysPreTouch -XX:NativeMemoryTracking=summary -Djava.awt.headless=true -Dskiko.collect.stat=true`. That test also runs seven other scenarios, which are not needed here. So the script starts `MemoryReportKt` directly.
- The test JVMs also get `--enable-native-access=ALL-UNNAMED` and the system property `ssrcompose.layoutlib.home` (`producer/build.gradle.kts`, lines 30 to 33).
- The line that counts starts with `MEMORY RESULT scenario=live`. It must say `screens=1000`. If it says fewer, the memory guard stopped the run.

# What to do

1. Commit 1, `chore: give each screen its own font resolver`: in `ScreenScene.kt` delete the value `fontResolver`, the line that provides it and the two imports. Change nothing else.
2. Commit 2, `chore: measure one text with a text measurer in the memory screen`: in `MemoryScreen.kt`, after `val style`, add `rememberTextMeasurer().measure(text = "Row of screen $seed", style = style)` with its import.
3. Commit 3, `chore: add the resolver measurement`: a script `resolver-probe.sh` at the root.
   - `resolver-probe.sh prepare <folder>` builds the test classes of the three variants (`main` itself, commit 1, commit 2) one after the other, each from a `git worktree` in `<folder>`, and writes for each a file with its full test runtime class path. Read that path from Gradle with an init script that you write in `<folder>`, not from guesses. After `prepare`, no Gradle process may be left: use `--no-daemon`.
   - `resolver-probe.sh run <folder> <screens> <rounds>` runs `live` in fresh JVMs, one variant after the other in each round (shared, own, own with a measurer, then again), never two at once. It writes the whole output of each run to a file, notes the 1 minute load before each run, and starts a run only when that load is under 2.
   - `resolver-probe.sh table <folder>` prints one row per run with `screens`, `totalKb` and the other figures of the `MEMORY RESULT` line, then the median, lowest and highest `totalKb` of each variant, and the two differences of the medians: own minus shared, and own with a measurer minus own.
   - It stops on the first run that ends with an error or with fewer screens than asked, and says which.
   - It finds Java from `JAVA_HOME`, and prints the Java version, the kernel, the processor count and the memory of the machine.
4. Rehearsal here: `prepare`, then `run` with 5 rounds. This machine has 16 GB of memory, so find the largest count of screens that fits without the guard stopping it, up to 1,000, and say which. The figures here are a first idea and decide nothing.
5. Check that the probe measures what it should: in one extra run of the shared variant and one of the own variant with 2 screens, print the identity of the resolver that `LocalFontFamilyResolver` gives inside each screen. It must be the same object in both screens for the first and two objects for the second. Take the print out again.

# Commands

- `bash -n resolver-probe.sh` and `shellcheck resolver-probe.sh`, if shellcheck is there
- The three calls of the script
- `./gradlew :producer:compileTestKotlin` on each commit

If Maven Central answers 429, wait two minutes and run the same command again.

# Done

The three variants run, the table is in the report with every single run, point 5 is shown, and the report says how long `prepare` and one run took here.

# What could go stale

Nothing. This branch only measures.

# Out of scope

Deleting `RobotoFontResolver.kt`, the ADR, the documents, the tests of the resolver. They come in a slice of their own when the owner's limit is met.

# When stuck

If `MemoryReportKt` cannot start outside Gradle, say what is missing and use `./gradlew :producer:scaleTest --tests "*LiveScreenMemoryScaleTest" -PmemoryScreens=<n> --rerun -i` in the script, stopping after the first result line.
