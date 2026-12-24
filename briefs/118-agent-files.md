Crew role: worker · Dispatched by: engineering-manager · Item: #118 (T109), part 1

# Goal and why

Workers get their commands from `.ai/registry.md` and the `build-and-verify` skill. Both only know the proof of concept in `poc/`, though the library is now ten root modules.

# Size and reason

Small. Two documents.

# Skills

`build-and-verify`.

# Facts and decisions

Base `main` at `fb75ea90`. Branch `docs/118/registry-and-build-skill`.

This is only the part that needs no owner approval. `.ai/guidelines.md` and `.ai/rules/` are out of scope.

- `.ai/registry.md` "Per module" has four rows, all `poc/`. Its "Per area" rows point at `poc/` too.
- `.ai/skills/build-and-verify/SKILL.md:10` names eight root modules. `settings.gradle.kts:23-32` has ten: `core`, `core-testing`, `catalog-model`, `consumer`, `producer`, `producer-text-layoutlib`, `compiler-plugin`, `tooling`, `gradle-plugin`, `contract-tests`. All its numbered steps are about `poc/`.
- Commands that exist: `./gradlew build`; `./gradlew :<module>:test` for the JVM modules; `./gradlew :core:jvmTest`, `:consumer:jvmTest`, `:contract-tests:jvmTest`; `:consumer:compileAndroidDeviceTest`; `:consumer:connectedAndroidDeviceTest` (needs a device); `:gradle-plugin:functionalTest`; `:producer:scaleTest`; `:producer:loadTest` (`producer/build.gradle.kts`).
- The full check of the crew: `./gradlew build -x functionalTest --continue --configuration-cache`.
- Known failures, seen by earlier runs: with no UTF-8 locale `BridgeLimitsTest` fails with `NoClassDefFoundError` (export `LANG=C.UTF-8 LC_ALL=C.UTF-8`); as root, `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", fails.
- The samples are separate builds; the commands to run them are in `README.md`, "Run the sample".
- A module's rules: `ui-compose` for `consumer`, `security` for `core`, `consumer` and `producer`, `architecture` and `testing` for all.

# Files to change

- `.ai/registry.md`
- `.ai/skills/build-and-verify/SKILL.md`

# Tests

None. Run each command you write at least once, except those that need a device, and `scaleTest` and `loadTest`, for which `./gradlew help --task <path>` is enough.

# Exact text or example

A registry row: ``| `producer` | [architecture](rules/architecture.md), [testing](rules/testing.md), [security](rules/security.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | Compose UI, kotlinx.coroutines | `./gradlew :producer:test` |``

Keep the `poc/` rows and steps, under their own heading.

# Commands

- `python3 .ai/scripts/check-links.py`
- `python3 .ai/scripts/sync-agents.py --check`

# Done

Ten modules in both files, every command run or checked, both scripts pass.

One commit: `docs: list the library modules in the agent build files`.

# What could go stale

Nothing else. Report, do not fix, what you see stale in `architecture.md` rule 1 and in the table of `testing.md`: that is part 2.

# Out of scope

`.ai/guidelines.md`, `.ai/rules/`, `.ai/agents/`, `tasks.md`.

# When stuck

If a command does not exist, leave it out and report it.

# Report

Verdict, commit, each command with its exit code, the stale sentences for part 2.
