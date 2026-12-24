Crew role: worker · Dispatched by: engineering-manager · Item: #52 (T048, slice 4: the module name for the enums of a server module)

# Goal and why

The next step of the server bridges creates one enum for each choice list, in a package that has the server module's name in it, so that two modules that hold the same catalog do not write the same class. The plugin does not know that name in a stable form: Kotlin's own module name changes between `main` and `test`. This work brings a normal compiler option, `bridgeModule`, from the Gradle plugin to the compiler plugin and checks it. No enum is created yet.

# Size

Medium: one option through three modules, one rule for its default, one check. About 500 changed lines, never more than 900.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code.

# Base

`main`. Your prompt names the exact commit. Your branch: `feat/52/bridge-module-option`.

# Facts and decisions

- The design is approved by the owner: `specs/001-consumer-catalog-bridge/design/T048-server-bridge-kinds.md`, section 2, "Enum design, module name rule and compiler option", the item "Derivation of `<moduleSegment>` and `bridgeModule` option" and the item "Separation across catalogs in one module". Slice 4 in section 8 is yours. Points 8 and 9 of section 9 are your checklist. ADR 0010 (`docs/adr/0010-per-module-choice-enums-in-bridge-subpackage.md`) says why.
- The name of the option goes in `catalog-model`, with the others: `catalog-model/src/main/kotlin/dev/tonholo/ssrcompose/catalog/options/CompilerPluginOptions.kt`, as `BRIDGE_MODULE = "bridgeModule"`.
- The Gradle side: `ProducerSettings` (`gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/ProducerSettings.kt`) gets an optional `moduleName: Property<String>`, and `SsrSubpluginOptions.kt` passes the option. When it is not set, the value comes from `project.path`: lowercase with `Locale.ROOT`, every run of characters other than `a` to `z` and `0` to `9` becomes one `_`, `_` at both ends is dropped, and an empty result, the root module, gives `root`. `:feature:checkout` gives `feature_checkout`. The same value goes to `main` and `test`. It holds no path of the machine, so it is a normal option and an input of the compile task, not an internal one.
- The rule for the default is needed twice: by the Gradle plugin for the path, and by the compiler plugin for Kotlin's module name when nobody passed the option (plain `kotlinc`, compile tests). One rule, one place: `catalog-model`, which both use. A catalog part name follows almost the same rule with `-` (`catalog-bundle.md`, "Part names"), and another worker writes that one in `tooling` now. Do not try to join the two.
- A value the developer set is not changed. It is checked: 1 to 64 characters from `a` to `z`, `0` to `9` and `_`, it starts with a letter, it is not a hard keyword of Kotlin and not a Windows device name (`con`, `prn`, `aux`, `nul`, `com1` to `com9`, `lpt1` to `lpt9`). `PartName.kt` in `catalog-model` has the device names, and `Identifier.kt` in `core` the rule for identifiers. Reuse them, do not write a second list. A module path can also give a bad default, such as `:2024` or `:con`. The same check catches it, and the message says how to set `producer { moduleName = "..." }`.
- The compiler plugin reads the option in `SsrCommandLineProcessor.kt` and `SsrPluginOptions.kt`, and the check belongs in `BridgeLimits.kt`, which reports its problems as compile errors today. Its `sharedPackageProblems` compares the bridge packages of the held catalogs without looking at upper and lower case. Extend it: the enum package of one catalog, `<bridgePackage>.<module>`, must not be the bridge package or the enum package of another one.
- The design names a class `BridgeEnumPackageRule` that builds that package. Make it if the check needs it, with nothing in it that only slice 5 needs.

# Proof

Each test red first, and red again under its own break:

| Test | Break |
|---|---|
| given each module path of the rule's examples, when the default is made, then it is the expected name | Replace each character on its own |
| given a Turkish default locale, when the default is made for `:BILLING`, then it is `billing` | Lowercase with the default locale |
| given a set module name, when `main` and `test` compile, then both get it | Take Kotlin's module name |
| given no set name, when two builds run in two folders, then the option is the same | Use the folder's name |
| given a name that starts with a digit, is a keyword, is a device name or has 65 characters, when compiled, then it fails and says how to set another | Skip the check |
| given catalogs with the packages `app.v2` and `app.v2.server` in a module called `server`, when compiled, then it fails and names both | Compare only the bridge packages |
| given no option, when the plugin runs alone, then the segment comes from the compiler's module name | Fail without the option |

The Gradle tests are TestKit tests in `gradle-plugin/src/functionalTest`, and slow. Two are enough: one for the set name in `main` and `test`, one for the default. Put them in `SsrComposeCompileInputsTest.kt` or next to it, and look there at how a compiler option of a task is read.

# Texts, in the last commit

`contracts/build-tooling.md` already shows `moduleName`. Check that its words are true now. T047 and T048 in `tasks.md` only if they name this option as open.

# Commits

`feat(catalog-model): name a server module for the compiler plugin`, `feat(compiler-plugin): read and check the server module name`, `feat(gradle-plugin): pass the server module name to the compiler`. Each one green alone.

# Commands

- `./gradlew :catalog-model:test :compiler-plugin:test :gradle-plugin:test :catalog-model:detekt :compiler-plugin:detekt :gradle-plugin:detekt` on each commit, only the modules it changes
- `./gradlew :gradle-plugin:functionalTest --tests '*SsrComposeCompileInputs*'` once
- the full check of the common rules on the last one

# Done

The option arrives with the right value in both compilations, a bad value is a clear compile error, and no enum is created.

# Out of scope

Creating enums (slice 5), reuse between `main` and `test` (slice 6), number, flag and list parameters (another worker does them now, in `BridgeParameterMapping.kt`, `BridgeDeclarationGenerator.kt` and `BridgeBodyGenerator.kt`: do not touch those three), the Kotlin toolchain plugin.

# When stuck

If the check cannot see Kotlin's hard keywords without a second list, use the one the compiler's own classes give, and say which.
