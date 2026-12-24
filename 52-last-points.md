Crew role: worker · Dispatched by: engineering-manager · Item: #52 (last points of the two reviewed parts)

# Goal and why

Both parts of #52 passed their review with small points. Fix the ones below, so that the two pull requests need no second round.

# Size and reason

Small, about 120 changed lines, most of them two TestKit tests.

# Skills

`build-and-verify` before the first Gradle command.

# Facts and decisions

Two branches on origin, each on `main` at fb75ea90. They do not depend on each other. Work on each one alone and push your commits on top of it.

1. `feat/52/bridge-module-option`, head 4511d82d. Its review is `crew/report-52-bridge-module-option-review`, file `cloud-report.md`. Read findings 1 to 3 and the nits there.
   - `producer { moduleName = "a,b" }` fails with "Wrong plugin option format: null", because the compiler splits plugin options at commas. Refuse a name with a comma in the Gradle plugin (`gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/SsrSubpluginOptions.kt:39`) with the same text the compiler check gives for a bad name. Only the comma: every other bad name still gets the compiler's message. Do not write the text twice: both modules must read it from one place they already share. If no shared place exists, stop at this point, leave it out and say so.
   - Add a TestKit test that changes `moduleName` between two builds and expects `compileKotlin` to run again.
   - Let the test of the default name use a nested module, such as `:feature:checkout`, and expect `feature_checkout`.
   - `specs/001-consumer-catalog-bridge/contracts/build-tooling.md` says the build fails for a bad name. It fails only in a module that holds a catalog. Say that.
   - Leave `BridgeLimits.kt` as it is.
2. `feat/52/scalar-and-list-kinds`, head 80cde360. `docs/limitations.md:148` says that a created bridge takes "slots". It takes only slots without arguments. Say that.

# Files to change

Only the files named above and the test files of `gradle-plugin` that already test the module name.

# Commands

    ./gradlew :gradle-plugin:test :gradle-plugin:detekt :compiler-plugin:test
    ./gradlew :gradle-plugin:functionalTest --tests '*SsrComposeModuleName*'
    python3 .ai/scripts/check-links.py

Run the full check of `common.md` once on the last commit of branch 1. Branch 2 changes one sentence and needs only the link check.

# Done

| Test | Break that must make it fail |
|---|---|
| given a module name with a comma, when the module is built, then the error names the option and the value | leave out the check |
| given a built module, when its bridge module name changes, then it is compiled again | pass the name as `InternalSubpluginOption` |
| given a nested module with no name set, when it is built, then its path gives the name | use only the last part of the path |

Commits on branch 1: `fix(gradle-plugin): refuse a comma in the bridge module name`, `test(gradle-plugin): compile again when the bridge module name changes`, and a `docs(spec):` commit. On branch 2 one `docs:` commit.

# What could go stale

Nothing else names the comma case. Search `moduleName` in `docs/` and `specs/` once to be sure.

# Out of scope

The enums, the bridges of slots with arguments, the refusal text that lacks the catalog version.

# When stuck

Nobody can answer. Leave the point out and write why.

# Report

As `common.md` says, on `crew/report-52-last-points`.
