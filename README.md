# ssr-compose

[![CI](https://github.com/dev-tonholo/ssr-compose/actions/workflows/pull_request.yml/badge.svg?branch=main)](https://github.com/dev-tonholo/ssr-compose/actions/workflows/pull_request.yml) [![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE) [![Kotlin](https://img.shields.io/badge/kotlin-2.5.0-blue?logo=kotlin)](https://kotlinlang.org) [![Compose Multiplatform](https://img.shields.io/badge/Compose%20Multiplatform-1.13.0-blue)](https://www.jetbrains.com/compose-multiplatform/) ![Platforms](https://img.shields.io/badge/platform-Android%20%C2%B7%20JVM-blue) [![Status](https://img.shields.io/badge/status-experimental-orange)](#status)

Server-side rendering for Jetpack Compose.

> [!NOTE]
> This project is experimental and in early development. Nothing is published to Maven yet, and there is no stable API to depend on. See [Status](#status) for what exists today and what does not. Do not use this in an app yet; APIs will change without notice.

A server runs your composable logic: state, effects, lambdas, conditions and loops. The app shows the result. It renders the components it already has natively, and plays the parts it does not have from a document the server sends.

This is server-side rendering, not server-driven rendering. The server is not limited to arranging components the app already ships.

## Demo

<img src="docs/images/showcase-delivery.gif" width="320" alt="A food delivery screen. A courier moves along a map while the wait time counts down. A tap on a three dollar tip turns it green and shows a thank you line. The order card opens to show its items, and the offer below it moves down.">

The server runs this screen and updates it as the order moves. The map, the progress bar and the order card are the app's own composables. The rest, including the order lines inside the card, comes from the server.

```kotlin
// On the server, shortened from the sample
@Composable
fun DeliveryScreen() {
    var tick by remember { mutableIntStateOf(0) }
    var selectedTip by remember(orderNumberAt(tick)) { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(1500.milliseconds)
            tick++
        }
    }

    val state = deliveryAt(tick)
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        CourierMap(progress = state.progress) // app
        StatusBlock(state = state) // server
        DeliverySteps(labels = StageLabels, step = state.step) // app
        CourierRow(name = "Marta", rating = "4.9") // server
        TipChoices(courierName = "Marta", selectedTip = selectedTip, onSelectedTipChange = { selectedTip = it }) // server
        OrderCard(title = "Your order", subtitle = "4 items - $26.00") { // app
            OrderLines(order = SampleOrder) // server
        }
        OfferCard() // server
    }
}
```

`StageLabels` lists the stages of the order in the order they happen. The server sends them with the current step, so the app draws the labels from the same list that drives the status.

The app opens and closes the order card by itself and keeps it open while the server updates the screen, so those taps stay in the app. The tip choice under the courier is different: each tap on a tip runs on the server, which sends back what changed.

This sample turns on an experimental internal setting that moves the content below the card when it opens. Without it, that content [can overlap the open card](docs/limitations.md#app-components-that-change-their-own-size).

The full code is in [DeliveryScreen.kt](samples/server/src/main/kotlin/dev/tonholo/ssrcompose/samples/server/screen/DeliveryScreen.kt) on the server and in the [showcase](samples/app/src/main/kotlin/dev/tonholo/ssrcompose/samples/app/showcase) package in the app.

## Run the sample

You need JDK 21 or later, the Android SDK, the [`android` CLI](https://developer.android.com/tools/agents/android-cli), and an emulator or a phone.

The sample server runs on Linux x86-64 and on Apple silicon macOS only. It does not start on Windows or on Intel macOS. See [Producer hosts](docs/limitations.md#producer-hosts).

Start the server in one terminal:

```sh
./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish
./gradlew -p samples/server -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8" run
```

Build and open the app in a second terminal. Find `<serial>` with `adb devices`:

```sh
./gradlew -p samples/app -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8" assembleShowcaseDebug
adb -s '<serial>' reverse tcp:8788 tcp:8788
android run --device='<serial>' --apks=samples/app/build/outputs/apk/showcase/debug/sample-app-showcase-debug.apk --activity=dev.tonholo.ssrcompose.samples.app.MainActivity
```

Tap "Your order" to open the card while the order moves. Tap a tip to see the server answer.

## Limitations

See [docs/limitations.md](docs/limitations.md) for what is not supported yet, including server text constraints, component and document limits, and platform support.

See [docs/editor-setup.md](docs/editor-setup.md) for the IDE setting that shows what the compiler plugin creates, and how the editor behaves with it.

## Status

The library is in early development. Nothing is released yet, and there is no API to depend on.

The code is built by AI agents. The project owner writes the specs, directs the agents and reviews the work.

The idea was proven first in a proof of concept, kept in [poc](poc) as a reference. Its [README](poc/README.md) explains what was proven, the limits found, and how to run it.

The root Gradle build now holds the library modules, and the first feature is being built there. It is the consumer catalog and bridge. The [spec](specs/001-consumer-catalog-bridge/spec.md), the [plan](specs/001-consumer-catalog-bridge/plan.md) and the [task list](specs/001-consumer-catalog-bridge/tasks.md) show what is planned and what is done.

What exists today:

- The core protocol, catalog bundle format, and consumer bindings.
- The producer serves screens, and the consumer session and `SsrScreen` draw them.
- A tap on server content with a click runs its lambda on the producer, and the screen updates.
- The sample server and sample app run a screen end to end, with server state and effects updating it, and app components measured on the device and holding server content in slots.

What does not exist yet: the catalog build tasks (so the samples use hand-written bridges and bindings) and callbacks of app components. See [docs/limitations.md](docs/limitations.md) for current limits and the [task list](specs/001-consumer-catalog-bridge/tasks.md) for what is left.

## What is being built

- A consumer library for the app. It connects to a producer, tells it what the app can show, and renders what comes back.
- A producer library for the server. It runs composables and turns them into something a consumer can show.
- A core library with the code both sides share: the document format, the component catalog, the handshake and the messages.
- A Kotlin compiler plugin that generates the bindings between producer and consumer, such as action IDs, so they are not written by hand.

## How it works

1. The app connects and introduces itself: its screen, theme, language, version, and the catalog of components it has.
2. The producer runs a composable for that app and keeps it alive for the session.
3. For a component the app has, the producer sends a reference with its data, and the app renders its own composable.
4. For anything else, the producer sends a document, and the app renders it.
5. A click on server content goes back to the producer and runs the lambda there. The screen updates when state changes, whether a click or a server-side effect changed it. Callbacks of app components are planned.

## Principles

The rules this project is built by are in the [constitution](.specify/memory/constitution.md). The short version:

- Real server-side rendering, with composable logic on the producer.
- Our own document format, with no dependency on AndroidX Remote Compose.
- A catalog and a handshake before anything is rendered.
- A real-time connection that recovers by itself and is always encrypted.
- A versioned producer, so apps that did not update keep working.
- Tests first, and evidence over assumption.

## Platforms

- The consumer library is a Kotlin Multiplatform library for [Android and JVM desktop](docs/adr/0036-target-compose-desktop-in-the-consumer.md).
- The producer library runs on a plain JVM server.
- The libraries are meant to be consumable from Gradle and from the Kotlin toolchain.

## Contributing

Contributions are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md), and please follow the [Code of Conduct](CODE_OF_CONDUCT.md).

To report a security problem, see [SECURITY.md](SECURITY.md). Do not open a public issue for it.

## License

Licensed under the [Apache License, Version 2.0](LICENSE).
