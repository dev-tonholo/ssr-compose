# Data Model: Consumer Catalog and Bridge

Entities from the spec with their fields and rules. Kotlin names are proposals. Each section says which module an entity lives in:

- `core`: what the app and the producer use at run time.
- `catalog-model`: the catalog, used only at build time by `tooling`, `compiler-plugin` and the two build-tool plugins (these two only for the compiler plugin's id and option names). `core`, `consumer` and `producer` never depend on it.
- `producer`: what only the producer library has.

## Catalog

### CatalogVersion (`core`)

A label the app developer sets: 1 to 64 characters of lowercase ASCII letters, digits, dots, hyphens and underscores, neither starting nor ending with a dot, and never a Windows device name alone or before a dot, since it names the folder `ssr/catalogs/<version>/` on file systems that may ignore case or drop a trailing dot ([contracts/catalog-bundle.md](contracts/catalog-bundle.md#manifest-fields)). The check is the same one `FontBundleVersion` uses, written once in `core`. No order: only equal or not equal matters. It lives in `core` so the handshake can carry it. `catalog-model` uses this same type.

### ValueKind (`core`)

The one definition of the kinds of values: text, whole number, decimal number, yes or no (`flag` in the file), choice (names a choice list by its `listName`), list of one value kind, and bytes. A list holds a text, a whole number, a decimal number, a flag or a choice, never bytes or another list. It lives in `core`, next to `DataValue`, because both build-time and run-time code need it: `catalog-model` uses it for parameters and callback arguments, and the producer uses it to declare and check callback arguments. Neither defines a list of kinds of its own. Where bytes may appear (only as a callback argument) is a catalog rule, checked in `catalog-model`.

### ChoiceList (`catalog-model`)

| Field | Rule |
|---|---|
| `name` | a valid identifier, unique in its part |
| `entries` | at least one, valid identifiers, unique, in declaration order |

### Parameter (`catalog-model`)

| Field | Meaning |
|---|---|
| `name` | a valid identifier, unique in its component |
| `kind` | a value kind, a callback, or a slot |
| `required` | false when the composable gives the parameter a default. The default itself is not in the catalog. |
| `nullable` | true when a value or choice parameter's type is nullable |

A callback parameter lists the kinds of the arguments it carries, none to four. A slot parameter says what it accepts (`any`, `consumer`, `producer`) and may list the value kinds it passes to its content.

### ComponentDescriptor (`catalog-model`)

| Field | Rule |
|---|---|
| `name` | a valid identifier, unique across the whole catalog |
| `parameters` | in declaration order. No hard limit on how many. |

### PartName (`catalog-model`)

Lowercase letters, digits and hyphens, 1 to 64 characters. By default it comes from the module's path in the build: lowercased, every run of characters other than ASCII letters and digits (`a` to `z`, `0` to `9` once lowercased) turned into one hyphen, hyphens at both ends dropped. `:feature:home` and `:feature_home` give `feature-home`, `:featureHome` gives `featurehome`, and the root module, whose path is `:`, gives `root`. The app developer can set another one. A derived name over 64 characters, or equal to a Windows device name (`con`, `prn`, `aux`, `nul`, `com1` to `com9`, `lpt1` to `lpt9`), fails the build and asks for one to be set. A reader rejects such a name too. Two modules whose parts get the same name fail the bundle step and both are named.

### CatalogPart (`catalog-model`)

The components of one app module.

| Field | Rule |
|---|---|
| `format` | the part format version |
| `part` | its `PartName` |
| `choices` | every choice list its components use, sorted by name |
| `components` | sorted by name |

A part stands on its own: it lists every choice list its components use, even when another part lists the same one.

### CatalogFragment (`catalog-model`)

The marked composables of one source file. The compiler plugin writes one for each source file it sees that has any, in a folder for the compilation, and the module's `ssrCatalogPart` step reads them and merges them into the part. The compiler plugin and the step share this one definition.

| Field | Rule |
|---|---|
| `format` | the same format version as a part |
| `source` | the folders of the file's package and its name, such as `app/home/Banner.kt`. Never a path of the machine that built it, so the same sources give the same fragment on every machine. Not empty, no leading `/`, no backslash or colon, and no segment that is empty, starts or ends with a dot, or holds two dots in a row. The fragment's file name must fit in 255 bytes of UTF-8. |
| `choices` | the choice lists its components use, sorted by name and written the same way as in a part. A component can only name a choice list the fragment holds. Left out when empty, so a fragment with no choice list has the bytes it had before, and a file without the field reads as one with no choice list |
| `components` | sorted by name, written the same way as in a part |

The fragment's file name is `source` with each `/` turned into `..`, followed by `.fragment.json`. A segment never holds two dots in a row, so two sources never share a file name, even when one has a dot in its file name and the other a package, on a file system that tells upper and lower case apart. On one that does not, `Home.kt` and `home.kt` in one package share a file. The writer refuses a file over the size cap of a part, 16 MiB by default, and the reader refuses it before parsing, with the same canonical form as a part file.

### PartEntry (`catalog-model`)

One line of the manifest.

| Field | Rule |
|---|---|
| `name` | a `PartName`, unique in the manifest |
| `file` | always `<name>.part.json`, unique in the manifest, never empty, a dot or `manifest.json`. The part is found next to the manifest under this name. |
| `fingerprint` | lowercase hexadecimal SHA-256 of the part's bytes |

### CatalogManifest (`catalog-model`)

| Field | Rule |
|---|---|
| `format` | the manifest format version |
| `version` | `CatalogVersion` |
| `parts` | `PartEntry` list, sorted by `name`. Empty when the app has no marked composable. |

### Catalog (`catalog-model`)

A manifest and its parts, read and checked together. Rules across parts:

- A component name is unique across all parts.
- A choice list that appears in two parts is identical in both: same name, same entries in the same order.
- Every part the manifest lists is present and matches its fingerprint.

A `Catalog` has no folder, so it cannot check that no other part file is present. The verify step, T035, checks that the saved folder holds no part file the manifest does not list.

Its fingerprint is the SHA-256 of the manifest's bytes. A reader refuses a manifest or a part larger than its size cap, 16 MiB each by default, before parsing it. See [contracts/catalog-bundle.md](contracts/catalog-bundle.md).

### CatalogIndex (`catalog-model`, internal)

What the compiler plugin reads to create one bridge, produced from one saved catalog by a cacheable build step. Internal, never shared between builds and never committed. Its format is binary ([research.md R16](research.md#r16-scale-and-build-performance)).

### SavedCatalog and lock file (server project)

One folder per held catalog version inside the server project, `ssr/catalogs/<version>/`, with `manifest.json` and one `<name>.part.json` file per part. One lock file lists, for each held version: the version, the location of its manifest, and the manifest's `fingerprint`. See [contracts/build-tooling.md](contracts/build-tooling.md).

## Font bundle (`core`)

The app's font files for the producer, separate from the catalog ([contracts/font-bundle.md](contracts/font-bundle.md), [ADR 0017](../../docs/adr/0017-app-fonts-travel-in-a-pinned-font-bundle.md)). Its format lives in `core`, in `dev.tonholo.ssrcompose.core.font`, because the build tooling and the running producer both read it.

### FontBundleVersion

A label the app developer sets: 1 to 64 characters of lowercase ASCII letters, digits, dots, hyphens and underscores, neither starting nor ending with a dot, and never a Windows device name alone or before a dot, since it names a folder on file systems that may ignore case or drop a trailing dot ([contracts/font-bundle.md](contracts/font-bundle.md#fields)). Only equal or not equal matters. The introduction carries it.

### FontBundleManifest and FontEntry

`fonts.json`: `format`, `version` (a `FontBundleVersion`) and `fonts`, a list of `FontEntry`, sorted by family, weight and italic.

| Field | Rule |
|---|---|
| `family` | a plain identifier of at most 64 characters, never `default`, never a Windows device name in any case, and never differing only by case from another family of the bundle |
| `weight` | 1 to 1,000 |
| `italic` | true or false |
| `file` | always `<family>/<weight>-<normal or italic>.<ttf or otf>` |
| `fingerprint` | lowercase hexadecimal SHA-256 of the file's bytes |

`fonts.json` is capped at 1 MiB and each font file at 16 MiB by default. A reader refuses a larger file before reading it.

### Writers and indexes

- `FontBundleWriter` writes a `fonts.json` in its one fixed form, so the same manifest always gives the same bytes.
- `FontVersionResource` is the generated resource `ssrcompose/font-version`, which carries the app's font version label from the build to the consumer and nothing else.
- `FontVersionsIndex` is the index at `ssrcompose/font-versions.json` in the server's resources, which lists the font versions held in `ssrcompose/fonts/<version>/`, sorted, each once.

### Font registration (`producer`)

The font versions the producer holds, each with its families, loaded at start from the resources `ssrFontResources` wrote, or given by hand in the `fonts` block of `Producer { }`. A packaged file is checked against its fingerprint. Every file is refused when it is over 16 MiB, it is a variable font, read by Skia as a font and loaded into Layoutlib once per distinct file, or `Producer { }` fails at start and names the version, the family and the file. The bundled Roboto is always held as the default family, which server code reaches through `LocalConsumer.current.fonts`; a text with no family, or with `FontFamily.Default`, is refused ([ADR 0020](../../docs/adr/0020-bundle-roboto-as-the-default-font.md)).

## Registration (`producer`)

What the producer is given at start: for each served catalog version, its screens by name, and the contract versions it supports.

| Field | Rule |
|---|---|
| catalog version | a `CatalogVersion`, registered once |
| screens | screen name to the screen's content, each name once per version |
| `supportedContractVersions` | the contract versions the producer accepts. By default, every version the library has a codec for. A server developer stops a contract version by leaving it out. An app whose version is not in the set is refused as "too old" when its version is below the highest in the set, gaps included, and as "too new" when it is above the highest. |

Rules: a version or a screen name inside one version registered twice, or a `supportedContractVersions` that is empty or holds a version the library has no codec for, makes `Producer` fail at once. The producer serves exactly the catalog versions that have at least one screen, and accepts exactly the contract versions in `supportedContractVersions`. It holds no catalog.

## Handshake (`core`)

### ContractVersion

A whole number. Versions are in order.

### DeviceContext

Can change during a session.

| Field | Rule |
|---|---|
| `density` | above 0, at most 10 |
| `orientation` | portrait or landscape, derived from the size |
| `screenWidthPx`, `screenHeightPx` | 1 to 100,000 |
| `theme` | light or dark |
| `language` | a language tag, at most 35 characters |
| `fontScale` | the user's font scale, above 0, at most 4 ([research.md R20](design/R20-server-rendered-content.md#server-rendered-content-194)) |
| `fontScaleCurve` | the device's own sp to dp curve, sampled at `FontScaleCurve.SAMPLED_SIZES`, since Android 14 and later scale text non-linearly ([research.md R20](design/R20-server-rendered-content.md#server-rendered-content-194)). 1 to 32 points; each sp above 0 and at most 1,000, strictly increasing; each dp above 0, never smaller than the one before, and at most 10 times its sp. A curve that breaks a rule makes the message unreadable. |
| `layoutDirection` | `Ltr` or `Rtl` |

### AppIdentity

Fixed for a session. Self-declared and not proven. `version`, `variant`, `flavor`: each at most 64 characters with no control characters, `flavor` may be empty.

### Introduction

`contractVersion`, `catalogVersion`, `fontVersion` (a `FontBundleVersion`, absent when the app declares no font), `app`, `device`. It never carries a catalog or a font file.

### Answer

A sealed type with two cases: `Accepted` with the contract version, or `Refused` with a `RefusalKind` and a reason for the user.

`RefusalKind`: contract version too old, contract version too new, catalog version not known or no longer supported, font version not supported, introduction not valid.

## Messages and frames (`core`)

### ConsumerMessage and ProducerMessage

The messages of [contracts/messages.md](contracts/messages.md). In code, the producer message that carries an answer, `ProducerMessage.Answered`, wraps an `Answer`. On the wire, `Accepted` and `Refused` are messages of their own, at the same level as `Screen` and `ScreenUnavailable`.

### First frame

The consumer's first frame, the one that carries `Introduce`, is a 4-byte big-endian contract version followed by the codec's payload. No other frame has a prefix. The receiver knows which frame is the first from its position in the connection, never from its bytes. The prefix must equal the contract version inside `Introduce`. `MessageFrame` holds this layout.

### MessageCodec

Turns messages into frames and back for one contract version, with its own pair of functions for the first frame. Every decoding failure is one error type, `MessageDecodingException`. The wire codec is `MessageCodec.cbor()`. `MessageCodec.json()` gives the JSON codec for debugging and tests ([ADR 0042](../../docs/adr/0042-cbor-is-the-wire-codec.md)).

## Screen

### DataValue (`core`)

The neutral model for values on the wire: text, whole number, decimal number, flag, choice entry (by name), list, bytes, nothing.

### ScreenDocument (`core`, on the wire)

What a `Screen` message carries: `root`, a `DocumentNode.Box` with the size of the viewport, which the producer wraps around every screen. Its nodes were composed, measured and placed by the producer. The consumer places each node at its box and decides nothing about order, size or position. See [research.md R20](research.md#r20-server-rendered-content-194) and [contracts/messages.md](contracts/messages.md#screen-content).

### DocumentNode (`core`, on the wire)

A sealed type. Every case has `id` (an `Int`, unique in the document, the producer's semantics id, or its negative for the text inside the box of a clickable text), and `x`, `y`, `width`, `height` in dp from the top-left corner of its parent. `x` and `y` can be negative; `width` and `height` cannot.

| Case | Fields |
|---|---|
| `Box` | `decoration` (`Decoration`, optional), `click` (`Click`, optional), `semantics` (`NodeSemantics`, optional), `children` |
| `Text` | `text`, `style` (`TextStyleSpec`), `maxLines` (at least 1, optional), `overflow` (`Clip` or `Ellipsis`), `click`, `semantics` |
| `Scroll` | `orientation` (`Vertical` or `Horizontal`), `contentWidth`, `contentHeight`, `children` |
| `Switcher` | `selected` (the variant the producer laid the screen out with; the box is its size), `largestWidth`, `largestHeight` (the size of the largest variant), `variants`: 2 to 16 lists of `DocumentNode` |
| `Component` | `name`, `values` (`Map<String, DataValue>`), `callbacks` (`Map<String, ActionId>`), `slots` (`Map<String, SlotContent>`), the constraints the producer measured it with ([ADR 0031](../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md)): `minWidth`, `minHeight` (0 by default) and `maxWidth`, `maxHeight` (null when unbounded), each minimum at most its maximum, and `measured` (true by default; false while the producer holds no report for what it shows now). `width` and `height` are the size the device last reported, within those constraints, or the minimum. |

A parameter the screen did not give is absent from `values`, `callbacks` and `slots`, and the app's composable uses its own default. The consumer reads a `Component` through `PlacedComponentScope`, its own type in `consumer`. There is no `PlacedComponent` type any more, on the wire or in `core` (T125).

### SlotContent (`core`, on the wire)

`width`, `height`, `nodes` (a list of `DocumentNode`, any case, positioned from the slot's top-left corner) and `space` (a `SlotSpace`, absent when the device reported none). The producer lays it out in the space the device reported for the slot, and `space` repeats that space. A slot given but not laid out yet, or one the app does not show, is sent with no nodes and no `space` ([ADR 0031](../../docs/adr/0031-app-components-measured-under-the-producers-constraints.md)).

### DocumentPatch (`core`, on the wire)

What a `ScreenPatch` changes in a document: `nodes`, the nodes whose own fields changed, with empty child lists, and `lists`, one `ChildListPatch` per changed child list (`parent`, `slot` or `variant`, `splices`, `places`). The meaning of each field and the limits are in [contracts/messages.md](contracts/messages.md#sending-only-what-changed). `IndexedDocument` applies one and refuses one that does not fit with `PatchDoesNotFitException`.

### Document values (`core`, on the wire)

- `DocumentColor`: 32-bit ARGB, written `"#AARRGGBB"`.
- `Decoration`: `background` (a color, optional), `border` (`width` in dp and `color`, optional), `shape` (`Rectangle`, or `Rounded` with `topStart`, `topEnd`, `bottomEnd`, `bottomStart` in dp).
- `Click`: `Remote` (`action`, `label` optional, `role` optional) or `Local` (`switcher`, a node id, and `variant`). A local click shows the variant on the device at once, in a box of the largest variant's size, and sends `Switched`; the producer lays out again ([contracts/messages.md](contracts/messages.md#screen-content)).
- `NodeSemantics`: `description`, `heading`, `role`, `selected`, `toggleState`, each optional.
- `TextStyleSpec`: `family` (a family name from the session's font bundle, absent for the default family, the bundled Roboto; the producer refuses a server text that names no family), `size` in sp (above 0, at most 1,000), `weight` (1 to 1,000), `italic` (the producer only sends a weight and italic its family has a file for, [ADR 0020](../../docs/adr/0020-bundle-roboto-as-the-default-font.md)), `color`, `lineHeight` in sp (optional, above 0, at most 1,000), `align` (`Start`, `Center`, `End`, `Justify`).
- `Viewport`: `width` and `height` in dp, each above 0 and at most 100,000.
- `Measurement`: `id`, `width`, `height`, `slots` (the name of each slot the app shows, to its `SlotSpace`: `minWidth` and `minHeight`, 0 by default, and `maxWidth` and `maxHeight`, null when unbounded, each minimum at most its maximum). At most 118 slots, each name at most 64 characters. A `ComponentMeasured` holds at most one per app component, at most 10,000, and at most 10,000 slot spaces in all ([contracts/messages.md](contracts/messages.md#rules), rule 5a).

Rules checked while decoding, so a document that breaks one is unreadable: sizes finite and not negative, a component's or a slot space's minimum at most its maximum, positions finite and within 100,000 dp either way (a position can be negative, where Compose placed a node past its parent's top or left edge), ids unique, a `Local` click names a switcher and a variant the document has, a switcher's `selected` variant exists, and its largest size is at least each variant's box. See [contracts/messages.md](contracts/messages.md#rules), rule 3a.

### Hole and reader (`producer`, internal)

The producer no longer builds its own node tree. Each open screen lives in a Compose UI desktop scene that lays out and never draws, behind the producer's internal `SceneHost`, and an internal reader turns its semantics tree into a `ScreenDocument` ([research.md R20](design/R20-server-rendered-content.md#4-constraints-and-non-functional-requirements)). `ConsumerComponent` is a Compose UI `Layout` with a semantics property that holds:

| Field | Meaning |
|---|---|
| `name` | the component's name |
| `catalogVersion` | the `CatalogVersion` constant the bridge passed to `ConsumerComponent`, read by the guard |
| `values` | `Map<String, DataValue>` in parameter order; `null` entries given to `ConsumerComponent` are dropped (omitted optional parameters), while `DataValue.None` entries are kept |
| `callbacks` | the non-null callbacks given to `ConsumerComponent` (until T065/T067 introduces `Callback`, held as `actions: Map<String, RemoteAction1<String>>`) |
| `size` | the size the device reported, as snapshot state, so a report lays the scene out again |
| `slotSpaces` | the space the device reported for each slot it shows, as snapshot state |
| `constraints` | the constraints of the hole's latest measure, sent as its minimum and maximum size |
| `intrinsicsAsked` | whether a layout asked the hole for an intrinsic size; such a screen is not sent, a current limitation that [#280](https://github.com/dev-tonholo/ssr-compose/issues/280) lifts |

Each non-null slot given to `ConsumerComponent` is a child `Layout` with a slot semantics property, composed at once and measured in its reported space, or within the hole's own maximum before one. `size` and `slotSpaces` live in the composition and go with the hole. The open screen keeps, per component of its latest document, the component's input and the revision it first appeared in, to decide staleness and pending ([research.md R20, "T125, app components as holes (#194)"](design/T125-app-components.md#t125-app-components-as-holes-194)). See [contracts/producer-api.md](contracts/producer-api.md#what-a-bridge-function-is).

### Callback (`producer`)

What a bridge function gives `ConsumerComponent` for one callback parameter. A sketch of the shape, not final signatures:

| Field | Meaning |
|---|---|
| `arguments` | the kinds of the callback's arguments, as core's `ValueKind`. Empty when the callback has none. |
| `convert` | a conversion from the received `DataValue`s to the lambda's typed arguments, which returns the call to run: a choice entry to its enum, a whole number to `Int` or `Long`, a decimal to `Float` or `Double`, a list to a typed list. It wraps the `RemoteAction` the server developer wrote. |

The producer holds no catalog, so for each trigger it first checks the number and the kinds of the values against `arguments`, then runs `convert`, then runs the returned call. A failure in the check or in the conversion, such as an unknown choice entry, a whole number out of range for `Int`, or a list with one wrong element, is a refused trigger: nothing runs, the session carries on, and a `TriggerRefused` event is emitted. Only a call that fails while it runs is a failed action, and an `ActionFailed` event is emitted. See [contracts/producer-api.md](contracts/producer-api.md).

### ActionId (`core`)

A short text the producer assigns to one callback of one placed component. Unique inside a session.

## What is public in `core`

This is the one list of public `core` types. The API contracts point here and do not keep their own copy. Everything else in `core` is internal, and T108 checks `core` against this list.

Used by app and server developers:

- `@ConsumerComposable`, `@ProducerComposable`
- `CatalogVersion`, `ContractVersion`, `FontBundleVersion`
- `AppIdentity`, `DeviceContext` (with `Orientation`, `Theme`, `LayoutDirection`, `FontScaleCurve` and `FontScalePoint`), `Introduction`, `RefusalKind`
- `ValueKind`, `DataValue`, `ActionId`
- `Connection`

`Connection` extends `AutoCloseable`. `send` may suspend, and `close()` is a plain function. Whoever opens a connection closes it with `use` ([ADR 0035](../../docs/adr/0035-the-caller-owns-and-closes-a-connection.md)).

`InMemoryConnection` is not in `core`. It lives in the `core-testing` module, which other modules and library users add as a test dependency.

Public only because other modules of this repo use it across the module boundary, since Kotlin's `internal` does not cross modules:

- `Answer` (with `Accepted` and `Refused`)
- `ConsumerMessage` and `ProducerMessage`, with their cases
- `MessageFrame`, `MessageCodec`, `MessageDecodingException`, `MAX_NESTING_DEPTH`
- `ScreenDocument`, `DocumentNode` with its cases, `SlotContent`, and the document values above (`DocumentColor`, `Decoration`, `Click`, `NodeSemantics` with `NodeRole`, `TextStyleSpec`, `Viewport`, `Measurement` with `SlotSpace`)
- `DocumentPatch`, `ChildListPatch`, `Splice`, `Places`, `IndexedDocument`, `PatchedDocument`, `PatchDoesNotFitException` and `BuiltBytes`
- `Fingerprint`, which `catalog-model`, `tooling` and `producer` call ([research.md R17](research.md#r17-the-catalog-is-build-time-only))

The second group carries the opt-in marker `InternalSsrComposeApi` ([ADR 0014](../../docs/adr/0014-one-opt-in-marker-for-internal-api.md)). ADR 0014 has `core`, `consumer`, `producer` and `contract-tests` opt in once in their build files. `catalog-model` and `tooling` do the same since `Fingerprint` moved to `core`. The ADR's test of public signatures does not read those two modules.

`FontBundleManifest`, `FontEntry`, `FontBundleReader`, `FontBundleException`, `FontBundleWriter`, `FontVersionResource` and `FontVersionsIndex` are public too, with no marker, and ADR 0014 does not list them. They are the font bundle format and its [writers and indexes](#writers-and-indexes), public because other modules use them. Today `tooling` does, and so does a `gradle-plugin` test. `producer` reads them at start. The reader in `consumer` is designed ([contracts/font-bundle.md](contracts/font-bundle.md)) but not built yet.

`isKotlinIdentifier`, `isKotlinPackageName` and `MAX_IDENTIFIER_LENGTH` are public too, with no marker: they are the one identifier rule, which `catalog-model` and `compiler-plugin` call and the font bundle reader uses for family names, and `compiler-plugin` does not opt in.

## Session (`producer`)

One accepted connection between one app and the producer.

```text
Connected -> Accepted -> Open(screen) -> Closed
         \-> Refused -> Closed
```

| From | Event | To | What happens |
|---|---|---|---|
| Connected | a valid introduction for a served catalog version and a contract version in `supportedContractVersions` | Accepted | `Accepted` is sent |
| Connected | an invalid introduction, an unserved catalog version, a font version the producer does not hold, a contract version not in `supportedContractVersions` (too old when below its highest version, gaps included; too new when above it), or any other message | Refused | `Refused` is sent and the session ends |
| Accepted or Open | the app opens a name registered for its catalog version | Open | the open screen, if any, is disposed; the new one is composed and sent |
| Accepted or Open | the app opens a name with no screen for its catalog version | Accepted | `ScreenUnavailable` is sent and reported |
| Open | `FontVersionChanged` with a font version the producer holds | Open | the session's fonts switch to that bundle, the screen is laid out again with its state kept, and sent naming the new `fontVersion`; every earlier report becomes stale, so a screen with app components is pending until the device reports again |
| Open or Accepted | `FontVersionChanged` with a font version the producer does not hold | Refused | `Refused` with the kind "font version not supported" is sent and the session ends |
| Open | a device change or a viewport change | Open | the scene's size, density, font scale or direction changes, the screen is laid out again and sent, state is kept; after a device change every earlier report becomes stale, so a screen with app components is pending until the device reports again |
| Open | `ComponentMeasured` | Open | each measurement for a component that has not changed since the revision the message names is written into its hole, and the screen is laid out again and sent; it stays pending while a component it shows has no report for what it shows now; one change may take the deepest nesting of components plus the measuring round limit in rounds, after which the latest reported sizes are sent, not pending, `LayoutNotSettled` is emitted, and later reports for components that have one are held until none has come for one second |
| Open | `ScreenApplied` naming an unacknowledged `Screen` of the open screen | Open | that `Screen` and every one sent before it are acknowledged, so the window has room and the next `Screen` can be rendered and sent; with `shown = true` that the producer can match, the last `Screen` counts as sent not pending in its confirmed form, the round count resets and no second document is sent ([contracts/messages.md](contracts/messages.md#rules), rules 3f and 14) |
| Open | `ScreenApplied` naming any other revision | Open | ignored, with no report |
| Open | the scene has a new document, and the app showed an earlier one of this screen | Open | a `ScreenPatch` from the last shown one is sent, or a `Screen` when [rule 15 or 16](contracts/messages.md#rules) asks for it |
| Open | `PatchNotApplied` naming the unacknowledged `ScreenPatch` | Open | the same document is sent as a `Screen` with the same revision; named again, or any other revision, it is ignored |
| Open | `ComponentMeasured` naming a component that changed after its revision | Open | that measurement is ignored |
| Open | `ComponentMeasured` naming an id that is not a component of the latest revision | Open | ignored; reported through `MessageRefused` only when the message names the latest revision |
| Open | a frame that cannot be decoded, or a `ComponentMeasured` or `ViewportChanged` that fails its checks | Open | refused, nothing is laid out, and `MessageRefused` is emitted |
| Open | `Switched` for a switcher of the open screen | Open | the switcher's selected variant becomes the one sent, the screen is laid out again and sent with the content around the switcher placed for it; counts against the trigger limit, and over it the latest variant of each switcher is kept and applied when the next second starts, never dropped |
| Open | `Switched` for a switcher the screen no longer has, or a variant it does not have | Open | ignored or refused, and reported |
| Open | `ComponentMeasured` or `ViewportChanged` over their own limit (30 per second by default) | Open | nothing is dropped: the latest size of each component and the latest viewport are kept and applied when the next second starts |
| Open | the screen holds content a document cannot express, or its document is over the limit | Accepted | the screen is not sent, `ScreenUnavailable` is sent and `ScreenNotSendable` is emitted |
| Open | a trigger for an action the screen has | Open | the arguments are checked against the `Callback`'s kinds and converted; the returned call runs; if state changed, the screen recomposes and is sent |
| Open | a trigger for an action the screen does not have | Open | ignored and reported |
| Open | a trigger whose arguments go over the size limit, do not match the `Callback`'s number or kinds, or cannot be converted | Open | refused and reported through `TriggerRefused`; nothing runs |
| Open | a trigger whose call fails while it runs | Open | the changes it made are thrown away, the screen stays as it was, and the failure is reported through `ActionFailed` |
| Open | triggers arrive over the limit, "100 per second by default" | Open | the extra ones are dropped and reported |
| Open | the screen places a component from another catalog version's bridge, or the screen's code fails | Accepted | the screen is not sent, `ScreenUnavailable` is sent and reported |
| any | the connection ends | Closed | the composition is disposed |

A session holds: its catalog version, the screens registered for it, its contract version, the app identity, the current device context, the scene of the open screen with its last revision, the last document the app showed, the revisions of the `Screen` messages the app has not acknowledged yet and the reported sizes of its app components, and that screen's actions. Nothing in it is shared with another session.

One coroutine owns all of it and is the only one that sends, and replacing or closing the open screen waits for its scene to close, so a session holds at most one scene ([ADR 0032](../../docs/adr/0032-one-coroutine-owns-each-producer-session.md)). Which task builds each row of the table above is in [research.md R22](design/T051-producer-and-session.md#r22-who-builds-each-case).

## The guard

Each time a screen is about to be sent, the producer compares the catalog version of every app component in the document, at any depth, inside other nodes and inside slots, with the session's catalog version.

1. All equal: the screen is sent.
2. Any different: the screen is not sent, the app gets `ScreenUnavailable`, the session stays accepted, and `ComponentFromOtherCatalog` is emitted with the component, the screen, the session's version and the version of the bridge that placed it.

A screen registered for one version and written with that version's bridge never trips the guard. It catches a screen that mixes bridges by mistake.
