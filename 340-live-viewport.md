Crew role: worker · Dispatched by: engineering-manager · Item: #340 (R3, slice 2: the app sends the new size of an open screen)

# Goal and why

The server can already lay an open screen out again when its space changes. The app never tells it. Your slice sends the new space once it has stayed the same for 100 ms.

Slice 1 is an open pull request. A review bot found a real fault in it when it lands alone: a screen with `Modifier.height(IntrinsicSize.Min)` inside a `verticalScroll`, a document of 600 dp, and a window that shrinks to 500 dp. The screen then asks for 500 dp, so the last 100 dp of the open document cannot be reached, and nothing corrects it. With your slice the server sends a document for 500 dp, and everything can be reached again. So your commits go into the same pull request.

# Size

Medium: about 600 lines with tests. The whole pull request, slice 1 included, stays below 1,200 changed lines. Slice 1 has about 240.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the rule that only the server arranges a document and before you touch the texts.

# Base

Branch `crew/340-live-viewport-base`, commit `325143a9fef73f9241d5276249023c34e05e02a7`. Your branch: `crew/340-live-viewport`. The base is `main` at `8cc24efb` plus three open changes that you need and do not change:

- four commits of #346, "show a confirmed document once its report is queued": it rewrote `ReportQueue`
- four commits of #340 on the server: `ViewportChanged` is applied, with `ViewportContractTest`
- two commits of slice 1: `ShownContent` and the intrinsic answers

# What to do

The design is approved: `git show origin/crew/cloud-briefs:340/design-2b.md`. Read all of it and build "Slice 2: follow the room and send it", with its tests 1 to 10. The owner approved both decisions with answer A: the window's side while a document shows, and 100 ms of quiet before sending.

The design was written before the queue was rewritten, so these parts differ. Follow this list, not the design:

1. `ReportPacer.remaining` already takes `isSpaced`. Nothing to rename.
2. The loop in `ReportQueue.sendPaced` is another one now. Keep its rules for acknowledgements and for the confirmed group exactly as they are. A waiting viewport goes out only when no acknowledgement is queued: a `ScreenApplied` and the sizes that confirm a document never wait for a viewport, and no viewport goes between those sizes and their `ScreenApplied`. With no acknowledgement queued, a due viewport goes before waiting reports. It uses the limit of 20 messages in a second and does not use the 50 ms spacing.
3. Reports for a revision that is no longer current are dropped as today. A waiting viewport is not dropped with them.
4. The texts under "Text to land" were written for older files. Read what each file says at your base and write the new truth there. `docs/limitations.md:180` already says that the server lays out again and that the app does not send it: replace that. Also correct `research.md:4848` ("the app does not send it yet"), the row in `contracts/messages.md:14`, and in `plan.md` the bullet 2b under "Viewport on first open and on resize (#340)".
5. The device checks need a phone. Skip them and say so.

Add one more test, 11, for the fault above, in `SsrScreenViewportIntrinsicParentsTest` or beside it: `given a minimum height screen in a scroll, when the window gets shorter, then the end of the next document can be reached`. Open a 600 dp document with a visible item near its bottom, shrink the window to 500 dp, see the `ViewportChanged` with a height of 500 on the wire, deliver a document laid out for 500 dp with the item near its bottom, and check that the item lies inside the visible part or inside the scroll range of the parent. Its break: do not send the viewport, and the test fails.

# Facts

- The queue: `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ReportQueue.kt`, 185 lines, with `WaitingMeasurements` and `QueuedAcknowledgement` at its end. `SessionDocuments` and `ConsumerSession` have 11 functions each, which is detekt's limit, so add none to them. If you need one, move the work into `ViewportReports`.
- `FakeScreenSpace`: `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/FakeScreenSpace.kt`, and a private one in `contract-tests/src/jvmTest/kotlin/dev/tonholo/ssrcompose/contracttests/ContractSupport.kt`.
- `ViewportContractTest` in `contract-tests` exists already. Put test 10 there instead of a new `ResizeContractTest`.
- Another run changes `SessionDocuments.kt` for #346 at the same time. Touch only the lines you need, and do not move code around.

# Tests

Each test is red first and red again under its own break, as the table of the design says. A test that expects nothing to be sent ends with one more room that must be sent, and asserts the whole list.

Two more cases for `ReportQueueTest`:

- given an acknowledgement that waits behind its reports, when a viewport is due, then the reports and the acknowledgement leave first
- given a confirmed group and later reports, when a viewport is due, then it leaves after the acknowledgement and before the later reports

Run the new consumer tests 20 times in a loop and give the count of failures.

# Commits

Small ones, each builds and passes `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest` alone. Put a text in the commit whose behaviour it describes.

# Commands

- While you work: `./gradlew :consumer:jvmTest --tests '*Viewport*' --tests '*ReportQueue*' --tests '*LiveRoom*'`
- The commands above on each commit
- `./gradlew -p samples/app check` once, because the two sample manifests change
- The full check of the common rules on the last commit

# Done

- Tests 1 to 11 and the two queue cases, with the red output of each and of each break.
- `git diff --shortstat 325143a9fef73f9241d5276249023c34e05e02a7..HEAD` in the report.
- Points 1 to 9 of the design's validation checklist: say for each one how you checked it.

# What could go stale

`git grep -n "ViewportChanged\|does not send it\|once the screen opens\|after the screen opens" -- docs specs consumer .ai`: every hit is true after your change, or the report lists it.

# Out of scope

Rotation and `DeviceChanged`, a minimum size, clipping the old document, anything in `producer` or `core`, `tasks.md`, public API, the commits of the base.

# When stuck

If the order of point 2 cannot be kept without changing how an acknowledgement or a confirmed group leaves, stop there, push what works, and describe the case in the report.

# Report

As in the common rules.
