Crew role: worker · Dispatched by: engineering-manager · Item: #343 (acknowledge a shown revision without a third frame)

# Goal and why

SC-017 says that an update which changes one row of a 1,000-row screen may take 8 ms (median) of the app's main thread on the slow reference phone. Today the median is 10.36 ms.

After a revision is drawn, `HandledEffect` tells the session at the start of the next frame. Today it does so with a coroutine that waits for the draw and then for the frame clock of the recomposer. On Android that wakes the recomposer and costs a third frame per update. Asking Android's `Choreographer` directly gives the same moment with two frames.

It was measured on the phone, together with another cut that a second worker builds: 9.6 ms with today's effect, 9.2 to 9.3 ms with two versions in common code (calling back inside `withFrameNanos`, and starting that wait in the draw with `Dispatchers.Unconfined`), 8.6 ms with the `Choreographer`. So the Android part is worth its code, and the common versions are not to be tried again.

# Size

Medium: one composable gets a version per platform. The moment of the acknowledgement is part of the contract, so a wrong frame or a lost acknowledgement stops the screen for good.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you write code. The machine has no Compose or coroutines skills, so the facts below and the coroutine rules in `common.md` stand in for them.

# Base

Branch `main`. Your prompt names the exact commit. Your branch: `crew/343-next-frame`, made from that commit.

# What to build

`HandledEffect` becomes an `expect` composable with the same name, parameters and package. The pattern to follow is `rememberBundledFonts`: `DocumentFonts.kt` in `commonMain`, `BundledFonts.android.kt` in `androidMain`, `BundledFonts.jvm.kt` in `jvmMain`.

- `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/HandledEffect.kt` keeps the KDoc on the `expect` function, and `completingOnDraw` as it is.
- `consumer/src/jvmMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/HandledEffect.jvm.kt` holds the body of today, unchanged.
- `consumer/src/androidMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/HandledEffect.android.kt` is new:
  - A `DisposableEffect` with the keys of today, `revision` and `drawn`.
  - It asks `drawn.invokeOnCompletion` to post one `Choreographer.FrameCallback`. The handler runs inside `complete`, so inside the draw and on the main thread, and the callback then runs at the start of the next frame.
  - The callback calls the latest `onHandled` (`rememberUpdatedState`, as today) with the revision and `true`.
  - `onDispose` drops the handler and removes the callback, so a revision that left the composition before that frame is not reported, as today.
  - Call `Choreographer.getInstance()` only when the draw happened. The host tests of Android run on a stub of the platform that returns null, and none of them draws.
- `SsrScreen.kt` does not change.

Facts:

- Rule 13 of `specs/001-consumer-catalog-bridge/contracts/messages.md`: "It is done with a `Screen` it shows at the start of the frame after the one that first drew it." The change keeps this.
- A callback posted while a frame draws runs at the start of the next frame, before that frame composes. The callbacks of the current frame's animation step have already run by then.
- `drawn` is completed only by `completingOnDraw`, is never cancelled, and is a new object for every revision.
- `invokeOnCompletion` with one lambda is stable API. The one with `onCancelling` is internal and not to be used.
- One difference is accepted: when the app is hidden in the one frame between the draw and the callback, this acknowledgement still leaves. Before, it waited until the app was back. Do not add code for it.

# Tests

1. `HandledEffectTest` drives the recomposer's frame clock, which now is the desktop version only. `git mv` it from `consumer/src/commonTest/...` to the same package in `consumer/src/jvmTest/...`, unchanged. All four tests stay green. If `composeWithFrames` is then used by one source set only, leave it where it is.
2. New device test `consumer/src/androidDeviceTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/HandledEffectDeviceTest.kt`. You have no phone, so write it, compile it, and say so. The engineering manager runs it and the breaks on a phone. Use `createAndroidComposeRule<ComponentActivity>()` like the device tests that are there, names in the style of that source set (`given_..__when_..__then_..`), and no sleeps:
   - `given_a_drawn_revision__when_the_next_frame_starts__then_it_is_handled_once_in_that_frame`. On the main thread, in one block: post a `Choreographer` callback that adds "frame 1" to a list and posts a second one that adds "frame 2", then complete `drawn`, then note what the list holds. `onHandled` adds "handled". Wait until "frame 2" is there. The list is "frame 1", "handled", "frame 2", and it was empty right after `complete`.
   - `given_a_drawn_revision__when_its_content_leaves_before_the_next_frame__then_it_is_not_handled`. Put a `ComposeView` with the effect into the activity. On the main thread, in one block: complete `drawn`, then call `disposeComposition()` on that view, then post two frame callbacks one after the other. After the second one nothing was handled.
   - `given_a_shown_screen__when_a_revision_is_drawn__then_the_acknowledgement_names_it` is not needed: `ConfirmedShowDeviceTest` and `HiddenHostDeviceTest` wait for `ScreenApplied` on a real screen.
3. Nothing else changes: `HandledScreenTest`, `PendingOwnershipTest`, `CompletingOnDrawTest`, `RevisionHandledTest`, `ChildStateKeptTest` and the session tests stay green as they are.

The breaks, for the engineering manager to run on the phone: call `onHandled` directly in the completion handler (the first test must fail, because the list is not empty right after `complete`), and leave out `removeFrameCallback` (the second must fail). Write the two breaks as patches in the report.

# Texts to change

- `specs/001-consumer-catalog-bridge/design/T150-stable-layout.md`, line "`HandledEffect.kt` and `SsrScreen.kt` do not change.": leave it, it tells what that design changed.
- KDoc: the common function keeps its text. A one-line KDoc on the Android version says that it asks the platform for the frame because the clock of the recomposer costs one more frame per update. That reason cannot be read from the code.
- No other text changes.

# Commit

One commit: `perf(consumer): acknowledge a shown revision without a third frame`. It builds and passes detekt and its tests alone. Keep the whole change under 250 changed lines, moved lines not counted.

# Commands

From the root of your checkout:

- `./gradlew :consumer:jvmTest` while you build. Exit code 0, no failed test.
- `./gradlew :consumer:compileAndroidDeviceTest` for the device test. Exit code 0.
- `./gradlew :consumer:check :core:check :contract-tests:check` on the commit.
- The full check of the common rules, once, on the commit.

# Done

- On Android nothing in `HandledEffect` starts a coroutine or uses `withFrameNanos`.
- The desktop version is today's code, shown by the diff.
- `HandledEffectTest` is moved and has no changed line.

# Out of scope

`PlacedNodes.kt`, `DocumentReconciler.kt` (another worker changes them), `MeasureCollector` and `PendingMeasure` (they also wait for frames, and stay), the contract, the producer, any public signature, `tasks.md`, `measurements.md`, measuring time.

# When stuck

If a host test of Android calls into the new effect and fails, stop and report which one and why. Do not change that test.

# Report

As in `common.md`, on `crew/report-343-next-frame`, with the two breaks as patches.
