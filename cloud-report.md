UNFINISHED

# Triage of user stories 5 and 6 (T081 to T099), base fb75ea90

Nothing was built or run. Every fact below comes from reading the code of the base commit and the issues.

Short paths: `producer/` is `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/`, `producer-test/` is `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/`, `consumer/` is `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/`, `consumer-test/` is `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/`.

## Findings that matter most

- App version, variant and flavor with control characters are accepted. Research.md R14 refuses them, and `core/.../handshake/AppIdentity.kt:17-20` checks only length. `tasks.md` says this part is built.
- The introduction frame has no size limit (`producer/internal/admission/Admission.kt:23-30`).
- T098 is already built: the consumer sends `DeviceChanged` (`consumer/internal/session/ConsumerSession.kt:313-322`). The producer ignores it (`producer/internal/session/Conversation.kt:155`).
- The sample app locks its orientation and handles no configuration change (`samples/app/src/main/AndroidManifest.xml`), so quickstart step 6 cannot pass with it as it is.

## Tasks

| Task (issue) | Title | State | What exists | What is missing | Blocker | Files to change | Size |
|---|---|---|---|---|---|---|---|
| T081 (#88) | Test introduction validation | partly | `producer-test/internal/admission/AdmissionTest.kt:49-124` (density, app lengths, language). Screen size edges only in `core` `DeviceContextTest.kt:111-135` | frame limit, control characters, a screen size case in admission | none | with brief 88 | small |
| T082 (#89) | Test refusals | partly | `AdmissionTest.kt:155-266`, `producer-test/internal/session/ProducerSessionTest.kt:97-180,434-460` | oversized frame refusal. Localized reasons are put off (R22 decision 6) | none | with brief 88 (`RefusalTest.kt`) | small |
| T083 (#90) | Test several versions | partly | `ProducerSessionScreenTest.kt:649` (two versions, same name), `ProducerRegistrationTest.kt:56`, `AdmissionTest.kt:155` | three contract versions with test codecs, older bridge, not registered for one version, isolation. Localized reasons put off | none | new `producer-test/MultiVersionTest.kt` | small |
| T084 (#91) | Test the guard | partly | `ProducerSessionScreenTest.kt:313-345`, `LiveScreenGuardTest.kt`, `ComponentCatalogGuardTest.kt` | other catalog's component placed only after a state change, with disposal | none | `ProducerSessionScreenTest.kt` | trivial |
| T085 (#92) | Test consumer problems | done, closed | | | | | |
| T086 (#93) | Compatibility matrix | blocked | contract tests under `contract-tests/src/jvmTest/`, one sample bridge of version "1" (`samples/server/.../bridge/v1/Bridge.kt`) | catalogs 2 and 3 and their screens (`samples/catalogs/` holds only a README) | T093 (and so T069, T079, #49, #50), or owner question 4 | new `CompatibilityMatrixTest.kt` | medium |
| T087 (#94) | TestKit variant catalogs | blocked | fragment folders per variant, `gradle-plugin/src/functionalTest/.../KmpAndroidFragmentsTest.kt` | catalog bundle and check tasks, per variant version | #49, #50, T092. #423 makes a reused test pass untrustworthy | new `VariantCatalogsTest.kt` | medium |
| T088 (#95) | Validator and frame limit | partly | `producer/internal/admission/Admission.kt:74`, `DeviceContext.kt:40-44`, `AppIdentity.kt:17-20` | frame limit, control characters, limits configurable through `ProducerLimits` | enforcement: none. Public limit names: owner question 1, and #486 holds `ProducerLimits.kt` | brief 88 | small |
| T089 (#96) | Screens by version, refusals, codecs | done except T088 | `producer/internal/registry/ScreenRegistry.kt:18-24`, `Admission.kt:37-86`, `producer/internal/admission/ProducerCodecs.kt:9-15` (version 1 is the only contract version) | nothing of its own | none. Close it when brief 88 merges | none | none |
| T090 (#97) | Guard | done, closed | | | | | |
| T091 (#98) | Consumer handling | done, closed | | | | | |
| T092 (#99) | Per variant catalog versions | blocked | `gradle-plugin/.../ConsumerSettings.kt:9-18` (one `catalogVersion`), contract `build-tooling.md:54` words the DSL | `variant(name) { catalogVersion }` and the tasks that read it | #49, #50 | `SsrComposeExtension.kt`, `ConsumerSettings.kt`, `tasks/` | medium |
| T093 (#100) | Extend the samples | blocked | `samples/server/.../Main.kt:66-76`, flavors `current`, `catalogV1` in `samples/app/build.gradle.kts` | catalogs 2 and 3, bridges, version argument, `MixedScreen.kt` | T069, T079, #49, #50 | samples | medium |
| T094 (#101) | Device check of story 5 | blocked | quickstart.md step 5 | the run | T093, T069, T079, a phone | none | small |
| T095 (#103) | Test device changes (producer) | open | `ProducerSessionTest.kt:400-415` says it is ignored | all of it. The trigger ordering case needs T067. Localized reasons put off | none, except the trigger case (T067, #67 side is the consumer) | with brief 105 | medium |
| T096 (#104) | Test change reporting (consumer) | partly | `consumer-test/internal/session/ConsumerSessionTest.kt:424,442,697,827` | change during introduction, unchanged value, one per change, change back. The device test | common tests: none. Device test: a phone | new `consumer-test/internal/DeviceChangeReportingTest.kt` | small |
| T097 (#105) | Producer handles `DeviceChanged` | open | `producer/Consumer.kt:30` (state), `LiveScreen.kt:123,155` (`resize`, `contextChanged`), `ReportLimiter.kt` | state update, validation, conflation | none. `ProducerLimits` KDoc waits for #486 | brief 105 | complex |
| T098 (#106) | Consumer sends `DeviceChanged` | done | `ConsumerSession.kt:313-322`, `consumer/internal/device/ComposeDeviceValues.kt:28-44` | nothing but T096's tests | none | tick the line (brief 104 does) | none |
| T099 (#107) | `AdaptiveScreen.kt` | blocked | `samples/app/.../MainActivity.kt`, manifest with `screenOrientation="locked"` | screen, a way to open it, manifest changes | T097, T067 (a tap to raise the counter), owner question 3 | samples | small |
