# Tools and skills registry

What to use when you work in a module or area. Open the links for details.

Always: the [constitution](../.specify/memory/constitution.md), [code-style](rules/code-style.md), [git](rules/git.md), [documentation](rules/documentation.md), the [build-and-verify](skills/build-and-verify/SKILL.md) skill, and the crew roles: [engineering-manager](agents/engineering-manager.md), [worker](agents/worker.md), [reviewer](agents/reviewer.md), [qa](agents/qa.md), [advisor](agents/advisor.md) and [system-architect](agents/system-architect.md).

## Per module

| Module | Rules | Skills | Agents | Blueprints | Main libraries | Commands |
|---|---|---|---|---|---|---|
| `core` | [architecture](rules/architecture.md), [testing](rules/testing.md), [security](rules/security.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | kotlinx.coroutines, kotlinx.serialization | `./gradlew :core:jvmTest` |
| `core-testing` | [architecture](rules/architecture.md), [testing](rules/testing.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | kotlinx.coroutines, through `core` | `./gradlew :core-testing:jvmTest` |
| `catalog-model` | [architecture](rules/architecture.md), [testing](rules/testing.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | kotlinx.serialization, buildconfig | `./gradlew :catalog-model:test` |
| `consumer` | [architecture](rules/architecture.md), [testing](rules/testing.md), [ui-compose](rules/ui-compose.md), [security](rules/security.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | Compose UI and foundation, kotlinx.collections.immutable | `./gradlew :consumer:jvmTest`, `./gradlew :consumer:testAndroidHostTest`, `./gradlew :consumer:compileAndroidDeviceTest`, `ANDROID_SERIAL='<serial>' ./gradlew :consumer:connectedAndroidDeviceTest` (needs a device) |
| `producer` | [architecture](rules/architecture.md), [testing](rules/testing.md), [security](rules/security.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | Compose UI, kotlinx.coroutines | `./gradlew :producer:test` |
| `producer-text-layoutlib` | [architecture](rules/architecture.md), [testing](rules/testing.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | layoutlib, kotlinx.serialization | `./gradlew :producer-text-layoutlib:test` |
| `compiler-plugin` | [architecture](rules/architecture.md), [testing](rules/testing.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | Kotlin compiler, kotlin-compile-testing | `./gradlew :compiler-plugin:test` |
| `tooling` | [architecture](rules/architecture.md), [testing](rules/testing.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | kotlinx.serialization | `./gradlew :tooling:test` |
| `gradle-plugin` | [architecture](rules/architecture.md), [testing](rules/testing.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | Gradle TestKit, Kotlin and Android Gradle plugin APIs, idea-ext | `./gradlew :gradle-plugin:test`, `./gradlew :gradle-plugin:functionalTest` |
| `contract-tests` | [architecture](rules/architecture.md), [testing](rules/testing.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | Compose UI, kotlinx.serialization | `./gradlew :contract-tests:jvmTest`, `./gradlew :contract-tests:testAndroidHostTest`, [Text layout checks](../specs/001-consumer-catalog-bridge/quickstart.md#1b-text-layout-checks) (need a device) |

## Per area

| Area | Where | Rules | Skills | Agents | Blueprints | Libraries | Commands |
|---|---|---|---|---|---|---|---|
| Build | `build-logic`, `gradle/libs.versions.toml`, `settings.gradle.kts` | [code-style](rules/code-style.md) | [add-dependency](skills/add-dependency/SKILL.md), [build-and-verify](skills/build-and-verify/SKILL.md) | - | - | Gradle, detekt | `./gradlew build`, `./gradlew -p build-logic test` |
| UI | `consumer` | [ui-compose](rules/ui-compose.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | Compose UI and foundation | `./gradlew :consumer:jvmTest` |
| Networking | `core`, `consumer`, `producer` | [security](rules/security.md), [architecture](rules/architecture.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | - | kotlinx.coroutines, kotlinx.serialization | `./gradlew :core:jvmTest` |
| Security | connection, handshake, documents, sessions | [security](rules/security.md) | - | [reviewer](agents/reviewer.md) | - | - | - |
| Architecture | `docs/adr/`, `specs/*/contracts/`, module boundaries | [architecture](rules/architecture.md) | [system-architecture](skills/system-architecture/SKILL.md) | [system-architect](agents/system-architect.md) | [adr](blueprints/adr.md) | - | `python3 .ai/scripts/check-links.py` |
| Specs | `.specify/`, `specs/` | [documentation](rules/documentation.md) | [speckit-specify](skills/speckit-specify/SKILL.md), [speckit-plan](skills/speckit-plan/SKILL.md), [speckit-tasks](skills/speckit-tasks/SKILL.md), [speckit-checklist](skills/speckit-checklist/SKILL.md) | - | - | Spec Kit | - |
| Docs | `README.md`, `docs/adr/`, `CHANGELOG.md` | [documentation](rules/documentation.md), [git](rules/git.md) | - | - | [adr](blueprints/adr.md) | - | `python3 .ai/scripts/check-links.py` |

## Proof of concept

### Modules

| Module | Rules | Skills | Agents | Blueprints | Main libraries | Commands |
|---|---|---|---|---|---|---|
| `poc/protocol` | [architecture](rules/architecture.md), [testing](rules/testing.md) | [add-dependency](skills/add-dependency/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | kotlinx.serialization, kotlinx.rpc | `./poc/gradlew -p poc :protocol:test` |
| `poc/server` | [architecture](rules/architecture.md), [testing](rules/testing.md), [security](rules/security.md) | [add-dependency](skills/add-dependency/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | Compose runtime, Ktor, kotlinx.rpc, AndroidX Remote Compose creation | `./poc/gradlew -p poc :server:test` |
| `poc/app` | [ui-compose](rules/ui-compose.md), [testing](rules/testing.md), [security](rules/security.md) | [add-dependency](skills/add-dependency/SKILL.md) | [reviewer](agents/reviewer.md) | [unit-test](blueprints/unit-test.md) | Compose, Material 3, Ktor client, kotlinx.rpc, AndroidX Remote Compose player | `./poc/gradlew -p poc :app:testDebugUnitTest` |
| `poc/build-logic` | [code-style](rules/code-style.md) | [add-dependency](skills/add-dependency/SKILL.md) | - | - | Gradle convention plugins, detekt | `./poc/gradlew -p poc build detekt` |

### Areas

| Area | Where | Rules | Skills | Agents | Blueprints | Libraries | Commands |
|---|---|---|---|---|---|---|---|
| Build | `poc/build-logic`, `poc/gradle/libs.versions.toml` | [code-style](rules/code-style.md) | [add-dependency](skills/add-dependency/SKILL.md) | - | - | Gradle, detekt | `./poc/gradlew -p poc build detekt` |
| UI | `poc/app/src/main/kotlin/dev/tonholo/ssrcompose/app/presentation` | [ui-compose](rules/ui-compose.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | - | [unit-test](blueprints/unit-test.md) | Compose, Material 3 | `ANDROID_SERIAL=<serial> ./poc/gradlew -p poc :app:connectedDebugAndroidTest` |
| Networking | `poc/protocol`, `poc/app/src/main/kotlin/dev/tonholo/ssrcompose/app/data`, `poc/server/src/main/kotlin/dev/tonholo/ssrcompose/server` | [security](rules/security.md), [architecture](rules/architecture.md) | [build-and-verify](skills/build-and-verify/SKILL.md) | [reviewer](agents/reviewer.md) | - | Ktor, kotlinx.rpc | `./poc/gradlew -p poc :server:test` |
