Crew role: worker · Dispatched by: engineering-manager · Item: #386 (T129, load test, slice 1: sessions, stages and memory)

# Goal and why

The library promises 10,000 open screens on one server (SC-011), and nobody has opened that many through the public API. Build the program that opens real sessions in stages and reads the memory after each stage. It must stop safely before the machine runs out of memory. The owner approved the design and this first part.

# Size

Medium to large: about 700 lines, all in a new source set of `producer`. No library code changes.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the module boundaries. For the Gradle part read `.ai/skills/add-dependency/SKILL.md` only if you need a dependency, which the design does not plan.

# Base

`main`, newest commit. Name it in the report. Your branch: `test/386/load-sessions`.

# What to do

The design is approved. Read all of `git show origin/crew/cloud-briefs:386/design.md` and build "Slice 1: sessions, stages and memory". It was written at `411afd4e`. `main` has moved, so check each path and name before you use it.

"Text to land" in the design belongs to this slice, except the table with the results of the full run.

# Proof

The eight tests of the slice, each red first and red again under its own break. Then two small runs on your machine, with numbers in the report: one with the `rows` screen and one with `screen=empty`, each with stages that fit in 16 GB. Say how much memory was free, and copy the lines the program printed.

# Commands

- The three Gradle tasks that the slice adds, as the design names them
- `./gradlew :producer:check`
- The full check of the common rules, once

# Out of scope

Slices 2 to 6, library code in `producer/src/main`, a full run with 10,000 sessions, any claim about SC-011 from your machine.

# When stuck

If the small run shows a session that costs more than twice what the design expects (1,105 KB of heap and 1,673 KB of native memory), finish the slice and put the figure first in the report.
