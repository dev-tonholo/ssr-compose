# Current limitations

`ssr-compose` is an experimental server-side rendering library for Jetpack Compose. A JVM producer runs your composable logic and sends a positioned document, and an Android or Compose Desktop consumer renders it with your app's own components.

Last reviewed: 2026-12-21.

## How screen refusals work

When the producer cannot provide a screen, it sends `ScreenUnavailable` and the device shows `ScreenProblem.Unavailable`. Look at the producer events to see why: `ProducerEvent.ScreenNotSendable` when the tree or encoded document breaks a send rule, `ProducerEvent.ScreenNotRegistered` when the requested screen is not registered for the session's catalog version, `ProducerEvent.ComponentFromOtherCatalog` when a screen places a component from another catalog version's bridge, and `ProducerEvent.ScreenStopped` when composition or an effect throws. See [ProducerEvent.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/ProducerEvent.kt), [Conversation.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Conversation.kt), and [ScreenProblem.kt](../consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/ScreenProblem.kt).

## Server text

### Fonts and faces

You cannot omit `fontFamily` or pass `FontFamily.Default` in server text. You can use the bundled Roboto family in four faces (weights 400, 500, and 700 upright, and 400 italic), or a family of the session's [packaged font bundle](#packaged-font-bundles) in a weight and italic it has a file for. A session whose app names no font version has only Roboto.

Workaround: specify the bundled Roboto family and stick to weights 400, 500, 700, or 400 italic. See [TextReading.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/TextReading.kt), [ADR 0017](adr/0017-app-fonts-travel-in-a-pinned-font-bundle.md), and [ADR 0020](adr/0020-bundle-roboto-as-the-default-font.md).

You cannot bundle a variable font or a font collection, so use one static file per weight.

### Packaged font bundles

When it starts, the producer checks and loads the font bundles that the build packed into the server's resources. An app that names one of these versions, in its introduction or in `FontVersionChanged` during a session, gets that bundle. An app that names another version is refused with `RefusalKind.FontVersionNotSupported`.

`Producer { }` throws `IllegalStateException` when a packaged bundle is broken, or when there is more than one font versions index on the class path. The same file seen twice counts once, also through a symbolic link. The bundles are read from the folder or jar that holds the index. It looks for bundles only through the class loader that loaded the producer library, so it does not see bundles that only a child class loader has.

The check reads each file with Skia and loads each distinct file into the text engine, which keeps a copy in direct memory. All producers of a process share these copies. A font version has no total size limit, so large bundles make the start slower and use more memory. When direct memory is too small (`-XX:MaxDirectMemorySize`, which follows `-Xmx` when it is not set), the start fails with `OutOfMemoryError`.

Fonts given by hand, in the `fonts` block of `Producer { }`, belong to that one producer. It keeps them in memory, on the heap and in the text engine, and every `Producer { }` that gets them loads them again. A file that is also packaged or built in is not copied into the engine again. Each file is at most 16 MiB, and a version cannot be both packaged and given by hand.

### Text styles and decorations

You cannot pass an `AnnotatedString` with any `spanStyles` or `paragraphStyles` entry (even one) or any `inlineContent` placeholder ([issue #250](https://github.com/dev-tonholo/ssr-compose/issues/250)).

In `TextStyle`, non-default values for `letterSpacing`, `textDecoration`, `brush`, `shadow`, `baselineShift`, `textIndent`, `background`, `textGeometricTransform`, `drawStyle`, `softWrap = false`, or any `overflow` other than `Clip` or `Ellipsis` are refused. Explicit no-op defaults (such as `TextDecoration.None`, `Shadow.None`, `BaselineShift.None`, `TextIndent.None`, `TextGeometricTransform()`, `Fill`, `Color.Unspecified`, and `TextUnit.Unspecified`) are allowed.

The producer also refuses non-default values for `textDirection`, `lineHeightStyle`, `lineBreak` and `hyphens`. Their Compose defaults are `TextDirection.Unspecified`, `LineHeightStyle.Default`, `LineBreak.Simple` and `Hyphens.None`. A `fontFeatureSettings` that is not empty and a `localeList` that is not empty are refused too, and the reason names the field, because the document cannot hold them. A text with no locale of its own is sent.

A `background`, `border`, or scroll modifier directly on a text node is also refused ([issue #213](https://github.com/dev-tonholo/ssr-compose/issues/213)).

Workaround: wrap text in a `Box` for a background, border, or scroll container, and split styled runs into separate `BasicText` calls inside a `Row` or `Column`. See [TextReading.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/TextReading.kt).

### Relative text units

You cannot use `em` units for `fontSize` or `lineHeight` in server text ([issue #222](https://github.com/dev-tonholo/ssr-compose/issues/222)).

Workaround: use `sp` units. See [TextReading.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/TextReading.kt).

### Text scaling, autoSize, and text input

You cannot send Material `Text`, text from a module built without the `ssr-compose` compiler plugin, `BasicText` with `autoSize`, or text input fields (`TextField` and `BasicTextField`).

Custom text semantics are refused as unscaled because they lack the mark from the producer's `BasicText` rewrite. A local `LocalDensity` override is refused when the scaled font size (`density * fontScale * fontSize`) differs from the scene's expected scaled font size beyond `0.01 dp` (box dimensions are not checked, so a density override can change box size without failing this check).

Workaround: use `BasicText` in a module with the compiler plugin applied, avoid `autoSize` and `LocalDensity` overrides on server text, and use an app component for text input. See [TextReading.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/TextReading.kt).

### onTextLayout

Server text with `onTextLayout` is refused for now ([ADR 0038](adr/0038-server-text-refuses-ontextlayout-for-now.md)). Compose has no public API to report the layoutlib text engine's layout back through `TextLayoutResult` without racing other threads in the process.

Workaround: compute line or size-dependent layouts using `BoxWithConstraints` or app components instead of `onTextLayout`. See [TextReading.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/TextReading.kt).

### minLines

On `main`, `minLines` is not refused, and expands the text box height on the producer. However, the wire document only carries `maxLines` and the placed box height, with no separate `minLines` field. If the device wraps the text into fewer lines, the box stays at the server's minimum height. See [TextReading.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/TextReading.kt).

## Layout, styling, and components

### Material 3 components

You cannot build a server screen from Material 3 components yet ([issue #473](https://github.com/dev-tonholo/ssr-compose/issues/473)).

- `Text` is refused, because the compiler plugin only rewrites `BasicText` ([text scaling](#text-scaling-autosize-and-text-input)).
- `BasicText` with a Material text style is refused too, because every Material text style sets `letterSpacing` and `lineHeightStyle` ([text styles](#text-styles-and-decorations)).
- `Surface`, `Card` and `Scaffold` are refused, because they clip their content in a graphics layer ([graphics layers](#graphics-layers-and-transforms)).
- `HorizontalDivider` is custom drawing, so the line is missing on the device ([custom drawing](#custom-drawing)).

Workaround: use `BasicText` with your own `TextStyle` in the bundled Roboto family, `LocalConsumer.current.fonts.default` ([fonts and faces](#fonts-and-faces)), a `Box` with a solid `background` and a `border` for cards and surfaces ([brushes and shapes](#brushes-shapes-and-decorations)), and the plain line from [custom drawing](#custom-drawing) for dividers. For real Material components, declare an app component in your catalog.

### Images

You cannot render images directly from server composables. Any node with a paint modifier or `Role.Image` semantics is refused.

Workaround: declare an app component in your catalog and render the image on the consumer side. See [ScreenReader.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScreenReader.kt).

### Brushes, shapes, and decorations

You cannot use gradient or non-solid `Brush` values for `background` or `border`, shapes other than `RectangleShape` or `RoundedCornerShape`, or place `background` and `border` on different boxes or with different shapes on the same node.

Workaround: use solid `Color` values with `RectangleShape` or `RoundedCornerShape`, and keep `background` and `border` on the same `Box` with the same shape. See [DecorationReading.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/DecorationReading.kt).

### Graphics layers and transforms

You cannot use `Modifier.shadow` or `Modifier.graphicsLayer` when it scales, rotates, translates, fades, clips, or uses a lambda block, nor custom layouts that apply non-translation transforms. Alpha or clip changes inside a custom layout's `placeWithLayer` are silently ignored if they do not change the transform matrix.

Workaround: keep visual effects inside app components. See [LayerReading.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/LayerReading.kt).

### Custom drawing

The producer does not see what `Canvas` or `Modifier.drawBehind` draws yet ([issue #441](https://github.com/dev-tonholo/ssr-compose/issues/441)). The drawing is left out, and no producer event tells you. Supported content in the same element, such as a text inside a `Box` with `drawBehind`, is still sent. An element that only draws leaves an empty space.

Workaround: draw it in an app component. For a plain horizontal line, use a `Box` with `fillMaxWidth()`, a height and a `background`.

### Lists without keys

When a server screen changes, the producer sends only what changed. It finds a row again by the identity Compose gives it. Without `key(...)` around each row, that identity belongs to the position. A row added at the top then changes every row after it. When that is more than half of the screen, the whole screen is sent.

Workaround: put `key(item.id) { ... }` around each row you build in a loop.

### Clicks

A node is sent with one click and one tap area. So `clickable` works as usual on a box or a text, also inside a scroll container, a slot or another clickable box. The four cases below do not.

#### A click on the scroll container itself

Rows, cards and buttons inside a scroll container can be tapped. Only a click on the same node as the scroll modifier is left out. The screen is still sent, a tap there does nothing, and no producer event tells you.

```kotlin
// Works: the click is on a child of the scroll container.
Column(modifier = Modifier.verticalScroll(state = rememberScrollState())) {
    Box(modifier = Modifier.clickable { open(item) }) { /* ... */ }
}

// Left out: the click is on the container that scrolls.
Column(modifier = Modifier.clickable { close() }.verticalScroll(state = rememberScrollState())) { /* ... */ }
```

Workaround: put the click on a `Box` around the scroll container.

```kotlin
Box(modifier = Modifier.clickable { close() }) {
    Column(modifier = Modifier.verticalScroll(state = rememberScrollState())) { /* ... */ }
}
```

#### Two clicks on one node

A node with more than one of `clickable`, `combinedClickable`, `selectable`, `toggleable`, `triStateToggleable` and `switchTo` stops the screen with `ProducerEvent.ScreenNotSendable`. This can happen by accident, when a component adds its own `clickable` to a modifier that already has one.

```kotlin
// Stops the screen.
Box(modifier = Modifier.clickable { open() }.padding(all = 8.dp).clickable { select() })
```

Workaround: give each click its own `Box`.

```kotlin
Box(modifier = Modifier.clickable { open() }.padding(all = 8.dp)) {
    Box(modifier = Modifier.clickable { select() }) { /* ... */ }
}
```

#### Padding after a click on a text

A text with `clickable` before `padding` loses the padding. The tap area has the right size, but the device draws the text in its top left corner. With `padding` before `clickable`, the text is in the right place and the padding is not part of the tap area.

```kotlin
// The text is drawn without its padding.
val style = TextStyle(fontFamily = LocalConsumer.current.fonts.default)
BasicText(text = "Buy", style = style, modifier = Modifier.clickable { buy() }.padding(all = 16.dp))
```

Workaround: put the click and the padding on a `Box` around the text.

```kotlin
Box(modifier = Modifier.clickable { buy() }.padding(all = 16.dp)) {
    BasicText(text = "Buy", style = TextStyle(fontFamily = LocalConsumer.current.fonts.default))
}
```

#### Padding between a background and a click

When padding separates the click from the `background` or `border` of the same node, the device uses the whole background or border as the tap area.

```kotlin
// A tap on the red padding also counts.
Box(modifier = Modifier.background(color = Color.Red).padding(all = 8.dp).clickable { open() }) { /* ... */ }
```

Workaround: put the click on a `Box` inside the one with the background.

```kotlin
Box(modifier = Modifier.background(color = Color.Red).padding(all = 8.dp)) {
    Box(modifier = Modifier.clickable { open() }) { /* ... */ }
}
```

### Scroll containers and lazy lists

You cannot use `LazyColumn` or `LazyRow`, attach more than one scroll modifier to a single node, or put a `background` or `border` directly on a scroll container.

Workaround: use `Column` or `Row` with `verticalScroll` or `horizontalScroll`, and wrap the scroll container in a `Box` for a background or border. See [ScrollReading.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScrollReading.kt).

In a list whose rows can be added, removed or moved, give each row its own `key(...)`. The click of a row without a key belongs to its position. So a tap on a frame that is already old, or the second of two fast taps on "Delete", runs the lambda of the row that is at that position now.

The device always opens a scroll at the start of its content, so an initial position or a `scrollTo` on the server is not followed. With `reverseScrolling` the device also starts at the top or the start side (the left, or the right in a right to left layout) and not at the end. Containers that share one `ScrollState` on the server scroll on their own on the device.

On the consumer, every child of a scroll container is composed and measured, so app components far from the visible part keep their state and are still measured and reported. A child is placed only while its own box is within one viewport before or after what is visible ([ADR 0041](adr/0041-a-scroll-places-only-the-children-near-its-viewport.md)). A child outside that band has never been placed. The checks below ran on the Pixel Tablet emulator (Android 15, hardware keyboard), not on a phone.

- Code that scrolls to it by its position does nothing. `performScrollTo` in a Compose UI test is one case. Scroll with the container's own scroll actions instead, which is what TalkBack does.
- Keyboard focus search does not reach it from more than about one viewport away, and nothing scrolls to it. Tab and the arrow keys never reached a field three viewports down. On `main` they reach it and scroll to it. Once the user scrolls the field near, the keys reach it. Bring-into-view requests were not checked.
- Its `onPlaced` and `onGloballyPositioned` callbacks start when it comes within one viewport, stop at about one viewport past the screen, and start again on the way back. On `main` they never stop.
- A popup that opens from a child behaves as on `main`. It stays open, follows its anchor, and is back under its row when the screen scrolls back.
- Content it draws more than one viewport outside its own box is not shown while the child is outside the band. That takes content that leaves its box on purpose, such as `wrapContentHeight(unbounded = true)`, a `requiredSize` larger than the parent allows, or an `offset` or `graphicsLayer` move of more than a viewport. Shadows and glyphs that stick out a few pixels are always inside the band.
- A variant of a switcher that is taller than about one screen of a long scroll can disappear once its own row is far out of view.
- A variant that is larger than the one before covers the content after it until the server answers. Where the variant has no click, a tap goes to the content it covers, as in Compose. Where it has no background, that content shows through.
- A variant of a switcher inside the slot of an app component is placed over later content as if the slot starts at the component's top-left corner.
- A scroll inside the slot of an app component is not windowed. It places every child, as before, which costs speed only.
- A scroll draws at most 480 of the children near its viewport in a layer of their own. The children above that number look the same, but an update of one of them draws the others again, which costs speed only. A list gets there only with rows a few dp tall. A grid or children on top of each other can get there with larger ones.

### Dialogs and popups

You cannot open a `Dialog` or `Popup` from server code because it creates a second window, which the producer refuses.

On the consumer side, a `Dialog` or `Popup` inside an app component binding opens its own window outside the off-screen measuring tree. When a binding read fails, the dialog or popup can briefly show a stand-in value before the problem screen replaces it. In emulator observations ([issue #189](https://github.com/dev-tonholo/ssr-compose/issues/189)), a `Dialog` drew a stand-in value twice and a `Popup` once. See [ScreenReader.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ScreenReader.kt).

### App component intrinsic size

You cannot query an app component's intrinsic size from server layouts (for example inside `IntrinsicSize.Min` or `IntrinsicSize.Max`), which the producer refuses ([issue #280](https://github.com/dev-tonholo/ssr-compose/issues/280)).

Workaround: size app components using explicit constraints or let them measure normally without intrinsic queries. See [ComponentGuard.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/reader/ComponentGuard.kt).

### App components that change their own size

When an app component changes its size because of its own state, the server content below it may not move and can overlap it. The sample's `ExpandablePanel` shows this when you open it, and later server updates do not fix it. When a server update makes a component change its size only after its effects have waited for something, such as a frame, a delay, a network answer or work on another thread or dispatcher, or have handed the value from coroutine to coroutine many times, the update is shown with the component's old box until the server answers ([issue #474](https://github.com/dev-tonholo/ssr-compose/issues/474)). An app component that is already on the screen and that an update does not change is compared by the size of its last layout. When it changed its own size after that layout, the update is shown first and the new size is reported afterwards. The same can happen to an update that comes right after one whose sizes did not match, when another thread delivers the component's state change late.

A size change right after a component gets a new value is measured again before the update is shown. When the component changes its size a second time while that happens, the second change can show in the old box until the server answers, one round trip later. After the screen is shown, the same holds for every change, though for some components, such as `ExpandablePanel`, the answer does not fix it. Rule 3f of [the message contract](../specs/001-consumer-catalog-bridge/contracts/messages.md) has the details.

The sample app has a "State-led measurements" switch that makes the content move. It sets `LocalStateLedMeasurements`, which is an internal API and is off by default. The showcase sample always turns it on. See [LocalStateLedMeasurements.kt](../consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/LocalStateLedMeasurements.kt) and [SampleScreen.kt](../samples/app/src/main/kotlin/dev/tonholo/ssrcompose/samples/app/SampleScreen.kt).

### Catalog and bridge limits

The Gradle and compiler plugins enforce structural rules on app components and fail the build when any rule is violated:

- Catalog file size limit: each catalog manifest or part file has a 16 MiB limit (`ssrCompose.catalogFileSizeLimit` in [SsrComposeExtension.kt](../gradle-plugin/src/main/kotlin/dev/tonholo/ssrcompose/gradle/SsrComposeExtension.kt)), though the setting is not wired to any catalog task or reader yet, so changing it has no effect today.
- Fixed compiler and catalog limits: a bridge function can have at most 118 parameters, not counting optional slots with arguments, and a generated bridge class can hold at most 150 functions (composables only mentioned in code also count toward this limit). Component, parameter, and choice list names are limited to 64 characters, callbacks to 4 arguments, and fragment file names to 255 bytes.
- Parameter kinds: a created bridge takes text, whole numbers (`Long`), decimal numbers (`Double`), flags (`Boolean`) and lists of these, callbacks that are required and have one text argument, and slots without arguments. An optional slot with arguments is left out of the bridge. Calling the bridge of a component with any other parameter, such as a choice or a list of choices, fails the build. A decimal number must be finite: `NaN` or an infinity fails the composition that places it.
- A slot of an app component can pass text, whole and decimal numbers, flags, choices and lists of these to its content, and none of them can be null. The slot itself cannot be nullable and cannot have a receiver or a context parameter. The server cannot fill a slot that passes values yet. An optional one is left out of the bridge, however many values it passes, so the app uses its own default. A component with a required one cannot be placed, and it gets no bridge at all when that slot passes more than 10 values.
- An app component can have callback parameters, and the catalog lists them, but nothing calls them yet. A component with a callback gets no generated renderer, and a hand-written binding cannot read the callback. The server can place such a component only when each callback is a required `(String) -> Unit`.
- Bridge package rules: bridge package names are limited to 255 bytes, cannot have `java` as their first segment, cannot contain Windows reserved device names (`CON`, `PRN`, `AUX`, `NUL`, `COM1`-`COM9`, `LPT1`-`LPT9`), and must differ across held catalog versions ignoring case.
- Server module name rules: in a server module that holds a catalog, the name given by `producer { moduleName }`, or made from the module path, must be 1 to 64 characters from `a` to `z`, `0` to `9` and `_`, start with a letter, and be neither a Kotlin hard keyword nor a Windows device name. A bridge package must not be `<bridgePackage>.<moduleName>` of another held catalog, ignoring case.

See [BridgeLimits.kt](../compiler-plugin/src/main/kotlin/dev/tonholo/ssrcompose/compiler/producer/BridgeLimits.kt) and [CatalogLimits.kt](../catalog-model/src/main/kotlin/dev/tonholo/ssrcompose/catalog/validation/CatalogLimits.kt).

In consumer mode, the build rejects `choice` and `choiceOrNull` calls when the enum is known at the call site to have no entries ([issue #188](https://github.com/dev-tonholo/ssr-compose/issues/188)). See the [consumer API contract](../specs/001-consumer-catalog-bridge/contracts/consumer-api.md#reading-values) for the type-parameter limitation and runtime behavior. A server text in a font family the app did not give `SsrScreen` in `fonts` makes the screen `ScreenProblem.Mismatch`. When `fonts` changes, the shown screen keeps the fonts of its version until the server sends one for the new version. A mismatch that is already shown stays until the server sends another screen or the user retries, also when the new fonts have the family. A server that does not hold the app's font version refuses the app. If a screen places a component without a binding, `SsrScreen` displays `ScreenProblem.Mismatch`, but does not report the mismatch back to the producer ([issue #186](https://github.com/dev-tonholo/ssr-compose/issues/186)).

### LocalSwitcher

The producer sends a `LocalSwitcher` with all its variants, but the device does not switch yet: a tap on a `switchTo` node does nothing. A switcher has 2 to 16 variants. A variant cannot hold an app component, since a variant the device does not show is never measured. The switcher's `modifier` can size, pad and align it, but a background, border, scroll, click or semantics other than a `testTag` on it stops the screen; put them on a `Box` around it. See [LocalSwitcher.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/LocalSwitcher.kt) and [ADR 0018](adr/0018-local-switcher-for-interactions-without-a-round-trip.md).

## Screens and sessions

### Component, value, and document size limits

Fixed wire and protocol limits:

- The producer refuses an app's introduction with `RefusalKind.IntroductionNotValid` when its first frame is over 8,192 bytes, or when the app version, variant or flavor is over 64 characters or holds a control character.
- A screen cannot have more than 10,000 app components or more than 10,000 slots given to them. A single measurement message is capped at 10,000 measurements, 10,000 slot spaces, 118 slots per component, and 64-character slot names.
- Document bounds require finite, non-negative sizes (such as node dimensions, border widths, corner radii, scroll content sizes, component bounds, and slot sizes), positions within 100,000 dp either way, font sizes and line heights up to 1,000, and font weights in 1..1,000. A decimal value and a device density must be finite. On the consumer, `isMeasurableAt` also checks that Compose can hold every node, scroll content side, component bound, and slot size in pixels at the device density (`ScreenProblem.AnswerUnreadable`).
- Measurement reports, slot spaces, and viewports cap each side at 100,000 dp (with viewport sides above 0 dp). Documents outside document bounds are refused on the producer (`ProducerEvent.ScreenNotSendable` and `ScreenProblem.Unavailable`) or rejected on the consumer (`ScreenProblem.AnswerUnreadable`). A measurement above 100,000 dp fails decoding instead: the producer ignores the frame, may emit `ProducerEvent.MessageRefused`, and does not send `ScreenUnavailable`.
- A frame may have 128 levels of objects and arrays, and not one more. The array that CBOR puts around a sealed value to name its type does not count. On decode, a deeper frame is rejected: the producer reports it through `ProducerEvent.MessageRefused`, and the consumer shows `ScreenProblem.AnswerUnreadable`.
- The producer does not send a screen that is nested deeper than that. It closes the screen, emits `ProducerEvent.ScreenNotSendable`, and sends `ScreenUnavailable`. Boxes, the slots of app components and list values inside each other all add levels. With boxes alone, the limit is reached at about 60 boxes inside each other. A far deeper screen, from somewhere near 190 boxes, overflows the producer's stack first: the app gets the same `ScreenUnavailable`, and the event is `ProducerEvent.ScreenStopped`.

Configurable default:

- By default, an encoded screen frame cannot exceed 8 MiB (`ProducerLimits.documentBytes`). When a document exceeds this limit, the producer closes the open screen, emits `ProducerEvent.ScreenNotSendable`, and sends `ScreenUnavailable` (`ScreenProblem.Unavailable` on the device).

Invalid measurement frames (such as measurements for an unknown component or measurements too large for the layout) are ignored by the producer and reported through `ProducerEvent.MessageRefused`.

See [ProducerLimits.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/ProducerLimits.kt), [Conversation.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Conversation.kt), [DocumentChecks.kt](../core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/internal/DocumentChecks.kt), [MeasureChecks.kt](../core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document/internal/MeasureChecks.kt), [MeasurableDocument.kt](../consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/MeasurableDocument.kt), and [NestingDepth.kt](../core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message/NestingDepth.kt).

### Measuring rounds, rate limits, and ignored messages

Configurable `ProducerLimits` defaults:

- `measuringRounds` defaults to 4 extra measuring rounds beyond component nesting depth (with the 128-level decode limit capping slot nesting at 31 levels). If layout still has not settled after those rounds, the producer sends the latest sizes as not pending, emits `ProducerEvent.LayoutNotSettled`, holds later reports for components that already have a size, and applies them once no report arrives for one second ([ADR 0031](adr/0031-app-components-measured-under-the-producers-constraints.md)).
- `measurementsPerSecond` defaults to 30 measurement, viewport and device messages per second in all. Messages beyond that budget are coalesced (keeping only the latest device, the latest viewport, and the latest measurement per shown component with only its shown slots) and applied when the next one-second window starts.
- `callbacksPerSecond` defaults to 100 per second. Triggers, switches, font changes and the `ProducerEvent.MessageRefused` reports of an unreadable frame, a device out of bounds or a switch the screen cannot take share this budget. Over the limit a trigger is dropped (`ProducerEvent.TriggerDropped`), and the newest font change waits for the next window. A switch over it is not dropped: the latest variant of each switcher is applied when the next one-second window starts.
- At most 100 triggers wait to run on a screen; one more is dropped. An action ID longer than 32 characters is refused.
- Only remote clicks on server nodes can be triggered. A trigger with arguments is refused, and app component callbacks get no action ID yet.

Fixed consumer batching and ignored messages:

- On the consumer, `ConsumerSession` batches component measurement reports. Those reports and `ViewportChanged` share one limit of 20 messages per second.
- When the app cannot show a new `Screen` and shows a problem instead, a measurement report that is already waiting still leaves before `ScreenApplied`. With 20 messages sent in the last second, the producer can wait up to one second before it may send the `Screen` that clears the problem ([messages.md](../specs/001-consumer-catalog-bridge/contracts/messages.md#rules), rule 13).
- At most 32 taps on remote clicks wait on the device while the connection is busy; one more is lost, and the user has to tap again. Waiting taps are dropped when the user retries or the conversation ends. A tap that is already on its way to the producer is not.
- On `main`, the producer ignores `Introduce` messages after the handshake.

See [Conversation.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Conversation.kt), [Measurements.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Measurements.kt), [ReportLimiter.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/ReportLimiter.kt), and [ConsumerSession.kt](../consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSession.kt).

### One frame at a time

The producer sends one `Screen` and waits until the device says it is done with it (`ScreenApplied`) before it sends the next one. A screen therefore updates at most once per round trip plus the time the device takes to show a frame, so a slow network lowers the update rate. Changes that come while the producer waits are not sent one by one; the next `Screen` shows the latest state.

A device that never sends `ScreenApplied` gets no further updates of that screen. There is no timeout, by design ([ADR 0039](adr/0039-one-frame-in-flight-and-the-device-confirms.md)). The producer still takes every other message from the device while it waits. See [SendWindow.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/measuring/SendWindow.kt) and [messages.md](../specs/001-consumer-catalog-bridge/contracts/messages.md#rules), rules 13 and 14.

### Rare changes over Wi-Fi

A phone lets its Wi-Fi sleep when no message comes for a moment, and the next message waits until it is awake again. So a screen that changes once per second shows each change later than a screen that changes ten times per second. On the Moto G6 the small home screen showed a change after 184 to 214 ms (median) at one change per second, and after 47 to 49 ms at ten ([measurements](../specs/001-consumer-catalog-bridge/measurements.md#sc-019-at-ten-changes-per-second-moto-g6)). The library does not keep the Wi-Fi awake, because that costs battery.

### Viewport

On `main`, `OpenScreen` carries the space `SsrScreen` gets after its own `modifier`, with the window's side for a side that is not bounded, and each side capped at 100,000 dp. When that space changes later, the app tells the server once the size has been steady for 100 ms, and the server lays the screen out again with its state kept ([issue #340](https://github.com/dev-tonholo/ssr-compose/issues/340)):

- Until the new layout arrives, the old one stays in place. In a smaller space it draws past the edge, so clip the parent if that shows. While a person drags a divider, the screen follows when they pause.
- An Android `View` parent with `wrap_content` can keep the screen small after it shrank once. Give the `ComposeView` a set size or `match_parent`.
- A space only a few dp wide can make a document too large to send. The screen then becomes unavailable, and its state is lost.
- A screen with no space (0 dp on a side), such as one in a collapsed pane, does not connect until it gets space. Only the real layout pass counts. A target that a lookahead pass plans does not open a screen. An open screen whose space becomes empty sends no size for the empty space.
- A retry of the same screen opens with the room of its own loading layout, or with the last usable space when that room is 0, even if the pane has collapsed since. A different screen, catalog version or app at the same place starts again and waits for space of its own. It never opens with the space of the one before.
- While `SsrScreen` shows nothing, it reports at least the window's size as its intrinsic size, and the parent's constraints still cap it. A parent that sizes it by `IntrinsicSize.Min` or `IntrinsicSize.Max` therefore gives it room to load, and the screen opens with that room. A parent that gives it no room still gives none, and the screen waits. While it shows a document, it reports the window's size as its intrinsic size. While it shows a problem, its intrinsic size is that of the problem.

At a high density, a side within the cap can still be more pixels than Compose can lay out. Such a screen stops, when it opens and when it is resized: the app gets `ScreenUnavailable` and the server gets `ProducerEvent.ScreenStopped`.

See [ScreenSpaceModifier.kt](../consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/device/ScreenSpaceModifier.kt), [ViewportReports.kt](../consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ViewportReports.kt) and [ConsumerSession.kt](../consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSession.kt).

### Reconnects and connection ownership

When `SsrScreen` shows `ScreenProblem.Unavailable` or `ScreenProblem.Mismatch`, invoking `retry` asks for the screen again over the same connection. The retry does nothing while a newer screen that waits to be measured is behind the error, because that screen takes the error's place once it is measured. A retry works again if that screen is declined, a later problem replaces it, or the connection ends.

When the conversation has ended (`ScreenProblem.ConnectionEnded`, `ScreenProblem.Refused`, or `ScreenProblem.AnswerUnreadable`), `SsrScreen` does not reconnect automatically; invoking `retry` opens a fresh connection and re-introduces the app.

Each `SsrScreen` requires its own `Connection` because one conversation serves only one screen at a time: after the handshake, the producer ignores later `Introduce` messages, and a later `OpenScreen` closes and replaces the current screen. On the consumer side, `ConsumerSession.converse` closes each `Connection` returned by the `SsrScreen` factory when the conversation ends or the session is cancelled. On the producer side, `Producer.serve` never closes the `Connection`, so callers must close their own connections when `serve` returns ([ADR 0035](adr/0035-the-caller-owns-and-closes-a-connection.md)). See [SsrScreen.kt](../consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/SsrScreen.kt), [ConsumerSession.kt](../consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/ConsumerSession.kt), [Producer.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/Producer.kt), and [Conversation.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Conversation.kt).

### Single scene thread

The producer runs all scenes on a single `ssr-compose-scene` thread ([ADR 0021](adr/0021-producer-runs-every-scene-on-one-scene-thread.md)). A composable that blocks during composition stalls every screen in that producer process. The producer reports a task that holds the thread longer than `ProducerLimits.sceneTaskLimit` with `ProducerEvent.SceneThreadHeld`, but it cannot take the thread back.

Workaround: keep composition non-blocking and run I/O or heavy work inside `LaunchedEffect` with `withContext(Dispatchers.IO)`. Do not measure text there ([producer API](../specs/001-consumer-catalog-bridge/contracts/producer-api.md)).

The lambda of a click runs on that thread too, so it must not block either. Move slow work to a coroutine of the screen: take a scope with `rememberCoroutineScope()`, launch in it from the lambda, and call `withContext(Dispatchers.IO)` inside. Work started that way is not undone when the lambda throws.

## Platforms

### Consumer platforms

The consumer library targets Android (`minSdk` 23, built with `compileSdk` 37.1) and Compose Desktop on JVM (`jvmTarget` 17). On Compose Desktop, your app must supply a `Dispatchers.Main` provider (such as `kotlinx-coroutines-swing`) and the platform Skiko runtime. No desktop sample or desktop-specific transport is included yet ([ADR 0036](adr/0036-target-compose-desktop-in-the-consumer.md)). See [KmpLibraryConventionPlugin.kt](../build-logic/src/main/kotlin/dev/tonholo/ssrcompose/conventions/KmpLibraryConventionPlugin.kt).

### Producer hosts

`Producer { }` starts the layoutlib text engine and requires Java 21 or later at runtime. It starts only on Linux x86-64 and on Apple silicon macOS. Windows and Intel macOS cannot start it. See [ADR 0037](adr/0037-producer-unpacks-the-layoutlib-runtime-from-its-classpath.md) for server setup.

The producer measures supported server text with the pinned Layoutlib engine.

## Versions and compatibility

The project is experimental. No artifacts are published to Maven yet, and APIs will change without notice.

Current toolchain versions on `main`: Kotlin 2.5.0, Compose Multiplatform 1.13.0, Android Gradle Plugin 9.5.3, JVM target 17, and Android `minSdk` 23. See [libs.versions.toml](../gradle/libs.versions.toml).

Only contract version 1 and the CBOR codec are supported today ([ADR 0042](adr/0042-cbor-is-the-wire-codec.md)), and there is no setting to choose another. A producer refuses an app that speaks JSON with `RefusalKind.IntroductionNotValid`, and an app that gets a JSON frame shows `ScreenProblem.AnswerUnreadable`. An app that speaks JSON cannot read that refusal either, so it shows the same problem, and only the server's events name the refusal. During the handshake, the producer refuses mismatched clients with `RefusalKind.ContractVersionTooOld`, `RefusalKind.ContractVersionTooNew`, `RefusalKind.CatalogVersionNotSupported`, `RefusalKind.FontVersionNotSupported`, or `RefusalKind.IntroductionNotValid`. If a screen places an app component from a different catalog version's bridge, the producer sends `ScreenUnavailable` (`ScreenProblem.Unavailable` on the device). See [Conversation.kt](../producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/session/Conversation.kt).
