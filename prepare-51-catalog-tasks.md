Crew role: worker · Dispatched by: engineering-manager · Item: #51 (prepare the briefs for the Gradle tasks of the catalog)

# Goal and why

Four deliveries add the steps for a consumer's catalog to `tooling`: part and bundle, check and dump, sync, verify. The next task, T047 (#51), registers them as Gradle tasks. It can start as soon as the four are merged. You write its briefs now, so that no time is lost then. The engineering manager checks them and sends them to workers who know nothing but the brief.

# Size

Reading, and two to four briefs. Each brief is for at most 600 changed lines, tests included.

# Skills

`write-brief` for each brief, `system-architecture`. `build-and-verify` if you run something.

# Base

`main`, the commit fb75ea90. Fetch these branches too, and read the steps there:

- `feat/49/catalog-part-and-bundle`, report on `crew/report-49-part-and-bundle`
- `feat/49/catalog-check-and-dump`, report on `crew/report-49-check-and-dump`
- `feat/50/catalog-sync`, report on `crew/report-50-catalog-sync` when it is there
- `feat/50/catalog-verify`, report on `crew/report-50-catalog-verify`

You change nothing on them.

# What to find out

1. What T047 asks for: its line in `specs/001-consumer-catalog-bridge/tasks.md`, the lines of T043 (#47), T105 (#114) and T114 (#129) that test it or build on it, `research.md` R8c and what it points to, the contract of the build tool plugins in `specs/001-consumer-catalog-bridge/contracts/`, and the rules about the build in `spec.md` (FR-063 to FR-070 and the ones near them).
2. How the font tasks are registered today in `gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/`. They are the model: task classes, properties, inputs and outputs, worker classpath, how they join `check`, how a variant gets its own, how the functional tests run them. Say with `path:line` what can be shared and what cannot.
3. What a consumer module needs that a font module does not: the folder of fragments that the compiler plugin writes, the set of source files of the module, the version of the catalog per variant, the name of the part from the module path, the size limit from the extension.
4. These points came up in the reports and need an answer in a brief: a module with no marked composable has no folder of fragments, a part name that the developer set and that is not valid throws `IllegalArgumentException`, the size limit `catalogFileSizeLimit` is not given to the part and bundle steps, and a check of a bundle that was never built names every saved file as different.
5. `ssrCatalogIndex` is in the list of T047. Does a step for it exist? If not, say what it is for and who builds it.

# The briefs

Cut the work so that each part stands alone and is useful alone, for example: part and bundle first, then check and dump, then sync and verify. Each one names the tests in `gradle-plugin/src/functionalTest/` that prove it, as a table with the break for each, and the texts that change. Follow the points about briefs in `triage-open-tasks.md`, section "What a brief must have".

# Report

On `crew/report-prepare-51-catalog-tasks`: `cloud-report.md` with the answers to the five points, what the four branches have in conflict with each other (they were written side by side: files with the same path and other content), and the questions for the owner. The briefs in `briefs/51-<short name>.md`. Push after each finished brief. The first line says `UNFINISHED` until the last push.

# Done

A worker could start each brief the minute the four branches are on `main`.

# Out of scope

Writing product code, repairing the four branches.

# When stuck

If the branch of the sync is not finished, use what is there and mark in the brief what could change.
