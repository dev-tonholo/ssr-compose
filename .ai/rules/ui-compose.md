# UI with Compose

Rules for Compose code and the required visual check. The consumer library renders with Compose, and the constitution asks for a composable friendly API.

## Rules

1. The consumer library is Kotlin Multiplatform with Android and JVM desktop as its targets. Put everything that does not need a platform in common code.
2. Public API does not expose an Android-only type where a common one exists.
3. A composable that draws takes `modifier: Modifier = Modifier` as its first optional parameter and applies it to its root, as `poc/app/src/main/kotlin/dev/tonholo/ssrcompose/app/presentation/ui/components/GreetingCard.kt` does.
4. Hoist state. A composable gets its data and its callbacks as parameters.
5. Keep sizes density independent. Never size anything in raw pixels.
6. The consumer app can supply its own error composable. Never hard-code the only error screen.
7. Look at every rendering change on a device or emulator before you report it done. Compare spacing, colour, text and behaviour, in light and dark theme.
8. Composable parameters and UI state use `ImmutableList`, `ImmutableMap` or `ImmutableSet` from kotlinx-collections-immutable, never `List`, `Map`, `Set` or `Collection`. Signatures show `Immutable*`, never `Persistent*`. Build them with `persistentListOf`, `persistentMapOf`, `persistentSetOf`, `toImmutableList()` or `toImmutableMap()`. Use the factories that keep insertion order, never `persistentHashMapOf`, `persistentHashSetOf` or `toPersistentHashMap()`. Copy with the 0.5 names (`adding`, `putting`), not the deprecated ones. The same holds for every collection in a `@Serializable` type of core's `data`, `document` and `message` packages. Core marks each of those types that a composable takes `@Immutable`, and only when all its fields are immutable. Two exceptions: overrides of Compose's own interfaces, such as `MeasurePolicy.measure`, and `ScaledBasicText`, which keeps `BasicText`'s parameters so the compiler plugin can rewrite `BasicText` into it. See [ADR 0033](../../docs/adr/0033-ui-inputs-use-immutable-collections.md), which also names [the one type marked against the immutable-fields rule](../../docs/adr/0033-ui-inputs-use-immutable-collections.md#the-one-exception-datavaluebytes), `DataValue.Bytes`.

## Visual check

Use the `android` CLI. Pass the device every time.

- Screenshot: `android screen capture --device=<serial> -o <file>.png`
- Tap: `android input --device=<serial> tap 'text=Add one'`
- Read the screen: `android layout --device=<serial>`
- Dark theme: `adb -s <serial> shell cmd uimode night yes`

## Required skills

| When you are | Use skill |
|---|---|
| Driving a device or emulator | `android-cli` |
| Writing layout and modifier parameters | `compose-modifier-and-layout-style` |
| Deciding where state lives | `compose-state-hoisting` |
| Writing Compose UI tests | `compose-ui-testing-patterns` |
| Choosing parameter and state types | `compose-stability-diagnostics` |

## Known violations (do not copy them)

- `poc/server/src/main/kotlin/dev/tonholo/ssrcompose/server/screen/CounterBanner.kt` sizes its fragment in raw pixels, so it looks different on each screen density.
- `poc/app/src/main/kotlin/dev/tonholo/ssrcompose/app/presentation/ScreenRoute.kt` hard-codes the error screen.
- Until the slices of [research.md R21](../../specs/001-consumer-catalog-bridge/research.md#r21-immutable-collections-for-ui-inputs-294) land, `core`, `producer` and `consumer` still take and hold plain `List` and `Map` collections in the places rule 8 covers.

## Check

- The report for a rendering change names the device and has a screenshot.
- `grep -rn 'android\.' --include='*.kt' <commonMain folder>` finds nothing in common code.
- `./gradlew check` runs `verifyComposeStability`, which fails on an unstable composable parameter in `producer` or `consumer`. R21 slice F adds it.
- `git grep -n -E 'val [a-zA-Z]+: (List|Map|Set)<' -- core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/document core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/data core/src/commonMain/kotlin/dev/tonholo/ssrcompose/core/message` finds nothing.
