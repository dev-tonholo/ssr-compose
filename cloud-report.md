# Triage of user story 4 and the rest of user story 2

Base: `main` at `fb75ea90`. This was a reading run. No Gradle command ran and no product file changed.

Verdict: five briefs can start now. Four tasks or parts wait for other work, and four need the owner.

## Tasks

Sizes are rough changed lines still to write.

| Task | Issue | Title | State | What exists | What is missing | Blocker | Files to change | Size |
|---|---|---|---|---|---|---|---|---|
| T071 | #77 | Compile tests for slots | partly done | `accepts` in `compiler/consumer/SlotAnnotationTest.kt:28`; optional plain slot left out in `compiler/producer/BridgeCompositionTest.kt:57`; unplaceable error in `compiler/producer/UnplaceableComponentTest.kt` | slot `arguments` tests; producer-only slot bridge test; optional slot with arguments test | the last one waits for #52 | tests in `compiler-plugin` | with #81 and #82 |
| T072 | #78 | Test slots on the producer | partly done | `LiveScreenNestingTest.kt:70,116`; `HoleLayoutTest.kt:168`; `ScreenReaderHoleTest.kt:77,179`; `ConsumerComponentTest.kt:193` | a test that a state change inside slot content sends a new screen | none | new `producer/.../SlotsTest.kt` | 80 |
| T073 | #79 | Test slots on the consumer | partly done | `SlotBindingTest.kt:60`; `SlotContentBoxTest.kt:74`; `ComponentBindingsTest.kt:322`; `androidDeviceTest/.../SsrScreenSlotTest.kt:105` | a test that nested slots draw nested | the device half needs a phone | new `consumer/src/jvmTest/.../SlotRenderingTest.kt` | 130 |
| T074 | #80 | Contract test for two slot levels | partly done | one level in `FirstScreenContractTest.kt:96` | two levels, each with server content and an app component | none | new `contract-tests/.../SlotContractTest.kt` | 200 |
| T075 | #81 | Slot kinds in the consumer checker and renderers | partly done | `SlotParameterMapper.kt:26-57` (plain slot and `accepts`); both annotations error `MarkedComposables.kt:171`; unsupported type error `MarkedComposables.kt:192` | slot `arguments` (`ParameterKindMapper.kt:53`); renderers with slots (`RendererDeclarationGenerator.kt:83` takes only `String`) | renderers wait for #59 | `SlotParameterMapper.kt`, `ParameterKindMapper.kt`, `MarkedComposables.kt` | 300 |
| T076 | #82 | Slot parameters on the bridge | partly done | plain slot `BridgeDeclarationGenerator.kt:75`; required `(String)` slot unplaceable `UnplaceableComponent.kt:13`; `accepts` is ignored by `BridgeParameterMapping.kt:15` | name every required slot; no parameter for an optional slot with arguments; other argument shapes | all but the message waits for #52 (same files, and choice enums) | message: `UnplaceableComponent.kt`; rest: `BridgeParameterMapping.kt`, `BridgeDeclarationGenerator.kt`, `BridgeBodyGenerator.kt` | 100 now, 300 later |
| T079 | #85 | Extend the samples | blocked | `samples/catalogs/` holds only `README.md` | all of it | T069 (#74), and the dump task of T047 (#51) | `samples/` | 400 |
| T038 | #42 | Producer component and session tests | partly done | `ConsumerComponentTest.kt`; `ProducerSessionScreenTest.kt:507,534`; `ViewportChanged` is handled (`Conversation.kt:143`) and tested (`ProducerSessionViewportTest.kt:61`) | only an omitted `Callback` being absent | T065 (#70), there is no `Callback` type yet | `ConsumerComponentTest.kt` | 30 |
| T040 | #44 | Consumer tests | partly done | `ComponentBindingsTest.kt`, `ConsumerSessionTest.kt` | reading the catalog version through `CatalogVersionLoader` | T047 (#51), which waits for #49 and #50 | `ConsumerSessionTest.kt` | with T054 |
| T042 | #46 | Device test of `SsrScreen` | partly done | `SsrScreenTest.kt:67,80,175`; `SsrScreenProblemTest.kt` | one test that the app composable sits at its box | a phone or emulator | `SsrScreenTest.kt` | 60 |
| T051 | #55 | Producer and builder | partly done | `ProducerBuilder.kt`, `Producer.kt`, `Conversation.kt` | reason languages (slice 5) and the `OpenScreen` limit (slice 8) | owner decision; a limit would also touch `ProducerLimits.kt` (#486) | `ProducerLimits.kt`, `Conversation.kt` | 200 |
| T054 | #58 | Consumer session | partly done | `ConsumerSession.kt`, `SsrScreen.kt`, `ScreenProblem.kt` | `CatalogVersionLoader`; the form without bindings; a bad `DeviceContext` still throws in composition (`ComposeDeviceValues.kt:31`) | T047 (#51), T055 (#59), owner decision for the third | `ComposeDeviceValues.kt`, `SsrScreen.kt`, `ScreenProblem.kt` | 150 for the third |
| T059 | #63 | Early load probe | open, mostly covered | the load test of T129 is on `main` (`producer/src/loadTest/`, `sessions=` in `LoadSettings.kt`) | 1,000 sessions result in research.md R14; a state write phase | #386 for the write phase; owner decision | none, or research.md | 20 |

Paths under `compiler/` are under `compiler-plugin/src/test/kotlin/dev/tonholo/ssrcompose/` for tests and `compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/` for code.

## Briefs, in the order to start them

The five briefs change different files, so they can run at the same time. Only `tasks.md` is shared: #78 and #80 each tick their own line, and the others leave it alone. Merge in this order.

1. `briefs/81-slot-arguments-in-catalog.md`: the consumer half of T075 that needs no renderer. It unblocks the catalog side of T076.
2. `briefs/82-name-every-required-slot.md`: the part of T076 and T071 that #52 does not touch.
3. `briefs/80-slot-contract-test.md`: T074.
4. `briefs/78-slot-state-change-test.md`: T072, what is left.
5. `briefs/79-nested-slot-consumer-test.md`: the desktop half of T073.

## Questions for the owner

1. T054, a `DeviceContext` that fails its checks (for example a font scale above 4). Today it crashes in composition (design/R7-consumer-renderers.md:50). No `ScreenProblem` case fits, and a new one is public API that no contract describes. Options: (a) add `ScreenProblem.DeviceNotSupported`; (b) reuse an existing case; (c) clamp the values before they are sent. My advice is (a): it is honest, and (c) makes the producer lay out text with a scale the device does not use.
2. T051 slice 8, the `OpenScreen` limit, is "decided later" (design/T051-producer-and-session.md:160). Options: (a) count it in the existing `callbacksPerSecond` budget and drop the extra ones; (b) a new `ProducerLimits` value, keeping only the latest request; (c) leave it. My advice is (b), after #486 has merged. A dropped `OpenScreen` would leave the app waiting, so it should be merged and not dropped.
3. T051 slice 5, reason languages, was left for later (contracts/producer-api.md:38). Should #55 close with slices 5 and 8 moved to their own issues? My advice is yes.
4. T059: the T129 load test now does the memory part better than the probe would. Options: (a) close #63 as covered; (b) run `./gradlew :producer:loadTest -PloadArgs="sessions=1000 stage=200"` and record it in R14. My advice is (a), once #386 records its numbers. The probe asks for the sample home screen, which the load test does not have.
5. T042 needs a phone or emulator to see the new test fail. Who runs it?

## Lines of `tasks.md` that are wrong or out of date

- T038 (line 184): `ViewportChanged` laying the screen out again is built. Only the omitted `Callback` is left.
- T059 (line 212): it should say what is left after the T129 load test, or be removed.
- T073 (line 258): add "Still open: the nested slot case on a device."
- T075 (line 263): the errors for an unsupported slot type and for both annotations are built. What is left is slot arguments, then slot renderers after T055.
- T076 (line 264): a plain slot, also a producer only one, gets its parameter today. What is left is optional slots with arguments, other argument shapes, and naming every required slot.

## Skipped

- No build and no test ran. The briefs say what to run.
- The branches of #49, #50 and #486 were listed by file name only. None of the five briefs touches a file they change. #52 and #59 have no branch on the remote, so their files were taken from design/T048-server-bridge-kinds.md.

## Run record

- Work: read the tasks, the issues and the code, and wrote this report and five briefs. There is no work branch and no code commit. The report branch starts at `fb75ea90`.
- Commands: `git fetch`, `git show`, searches in the tree, reads of the public GitHub API and `git push`. No Gradle command and no check script ran, so there is no test output.
- Each question above was left open by writing no brief for the part it covers.
