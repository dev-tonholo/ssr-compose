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

## Briefs, in the order to start them

| Order | Brief | Closes | Note |
|---|---|---|---|
| 1 | `briefs/105-device-changes.md` | T095, T097, T125 slice 11 part B | unblocks T099, T100 and the last rotation gap of #340. Can run beside 2 |
| 2 | `briefs/88-introduction-limits.md` | T081, T082, T089, most of T088 | a real gap in input checking |
| 3 | `briefs/91-guard-after-state-change.md` | T084 | after 2 |
| 4 | `briefs/90-several-versions.md` | T083 | after 3 |
| 5 | `briefs/104-device-change-reporting-tests.md` | part of T096, records T098 | any time |

No two briefs change the same code or test file. All of them edit `tasks.md`. Briefs 2, 3 and 4 edit neighbouring lines, so merge them in that order. Briefs 1 and 5 also edit neighbouring lines (312 to 318), so the second one to merge rebases.

## Questions for the owner

1. T088 says the frame limit is configurable through `ProducerLimits`, and no contract names it. Options: add `introductionBytes: Int = 8192`, or keep a constant. Advice: add `introductionBytes` after #486 merges. R14 also calls the other introduction limits configurable. Advice: keep those fixed, since `core` owns them. Brief 88 uses a constant.
2. T082 and T083 still list reasons in the app's language, which R22 decision 6 put off. Options: keep the tasks open for it, or move it to its own issue. Advice: its own issue. The briefs tick both tasks and say so.
3. T099 needs a counter and rotation. The counter needs a tap, which is not built (T067). The sample activity is locked in orientation and handles no configuration change, so a theme change would recreate it and start a new session. Advice: wait for T067, and let the task also declare `configChanges` and unlock the orientation for this screen.
4. T086 is written against the sample catalogs and screens, but `contract-tests` cannot see the sample builds, and catalogs 2 and 3 do not exist. Options: wait for T093, or write the matrix now with three hand-written test catalogs. Advice: wait, if SC-002 must cover the built bundles. Hand-written catalogs would test only the guard and the refusals. No brief was written.
5. No contract says which rate limit `DeviceChanged` counts against. Choice taken in brief 105, from the T051 design: the limit of measurement and viewport messages.

## Lines of `tasks.md` that are wrong

| Line | Says | Should say |
|---|---|---|
| 282 (T081) | only the frame size limit is open | control characters in app fields are open too, and screen size has no admission test |
| 283, 284 (T082, T083) | localized reasons are open | put off by R22 decision 6 |
| 292 (T088) | only the configurable frame limit is open | no frame limit exists at all, and control characters are not refused |
| 293 (T089) | open | built by T051, except the frame limit it depends on |
| 297 (T093) | the sample server holds catalogs 1, 2 and 3 with a bridge each | it has one bridge of version "1", and `samples/catalogs/` holds no catalog. The task depends on T069, T079, #49 and #50 |
| 318 (T098) | open | built in `ConsumerSession.kt:313-322` and `ComposeDeviceValues.kt` |
| 319 (T099) | no dependency named | needs T097, T067 and manifest changes (question 3) |

The issue texts of #88 to #107 name older files and observer callbacks (`IntroductionValidator.kt`, `Session.kt`, `onRefused`). `tasks.md` has the current names.

## What was run

| Command | Exit code |
|---|---|
| `git fetch origin main crew/cloud-briefs:refs/remotes/origin/crew/cloud-briefs` | 0 |
| `gh api repos/dev-tonholo/ssr-compose/issues/<number>` and its comments | 0 |

The rest was reading and searching the code. No Gradle command and no test was run, so every break in the briefs was worked out by reading. Each brief tells the worker to report a break that does not fail.

Commits are on this branch only, after `fb75ea90`. There is no work branch and no code commit. Skipped: everything that needs a device. Not changed: product code, `tasks.md`, issues, labels.
