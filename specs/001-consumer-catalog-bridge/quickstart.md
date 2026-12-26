# Quickstart: checking that the feature works

How to prove the feature end to end once it is built. Types are in [data-model.md](data-model.md) and the [contracts](contracts/).

The library modules (`core`, `core-testing`, `catalog-model`, `consumer`, `producer`, `producer-text-layoutlib`, `compiler-plugin`, `tooling`, `gradle-plugin`, `contract-tests`) and the `samples/app` and `samples/server` builds exist now. `ssrCatalogSync` exists today as a stand-in that only logs, and the real `ssrCatalog*` Gradle tasks (`ssrCatalogDump`, `ssrCatalogSync`) are not built yet.

## Before you start

- JDK 21 or later to run the producer and its tests. The consumer, core and plugins target Java 17.
- The Android SDK to build and test the app.
- An emulator or a phone. Find its serial with `adb devices` and pass it to every device command. Ask the owner before using a physical phone.
- The `android` CLI for screenshots and taps.
- In the IDE registry, `kotlin.k2.only.bundled.compiler.plugins.enabled` turned off, to see what the compiler creates.

## 1. The libraries build and their tests pass

```sh
./gradlew build detekt
```

Expected: it passes, including the compiler plugin's compile tests, the unit tests and the contract tests. The Gradle samples use the root build as an included build. Only `samples/server` needs a publication, of `producer-text-layoutlib`, described in the next section.

## 1a. Story 1: the server renders a screen

The `emptyCatalog` app flavor introduces itself with catalog version `empty` and empty bindings. The producer registers `server-only` for that version. This fixture uses no catalog files.

For your own producer server, add Google's Maven repository (`google()` in Gradle) and add
`com.android.tools.layoutlib:layoutlib-runtime:17.0.4:linux` (Linux x86-64) or
`com.android.tools.layoutlib:layoutlib-runtime:17.0.4:mac-arm` (macOS arm64) as a runtime dependency.
Start the server on JDK 21 or later with `--enable-native-access=ALL-UNNAMED`.

Publish the layoutlib text engine locally and start the server in one terminal. The server needs JDK 21 or later.

```sh
./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish
./gradlew -p samples/server -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8" run
```

In a second terminal, replace `<serial>` with the device serial, then build, install and launch the app.

```sh
./gradlew -p samples/app -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8" assembleEmptyCatalogDebug
adb -s '<serial>' reverse tcp:8788 tcp:8788
android run --device='<serial>' --apks=samples/app/build/outputs/apk/emptyCatalog/debug/sample-app-emptyCatalog-debug.apk --activity=dev.tonholo.ssrcompose.samples.app.MainActivity
android screen capture --device='<serial>' -o story-1.png
```

Watch the `Server update` count change, then scroll through the numbered boxes. Use the device accessibility service to check that it can read the text. Record the revision, device and results in `research.md`.

Expected: the screen opens with no marked app composables. The app shows the layout and text from the producer, scrolling reveals the remaining content in the expected order, and the server’s text update appears without reopening the screen.

## 1b. Text layout checks

Two device tests check how text is measured. Run each one with its class filter, and pass the serial of the device it runs on. Find serials with `adb devices`.

`TextGateDeviceTest` measures text and writes the results to a file. It runs on the emulator only, never on a physical phone.

```sh
ANDROID_SERIAL=emulator-5554 ./gradlew :contract-tests:connectedAndroidDeviceTest -Pandroid.testInstrumentationRunnerArguments.class=dev.tonholo.ssrcompose.contracttests.textgate.TextGateDeviceTest
```

`EllipsisFixDeviceTest` passes or fails. It runs on any available Android test device. Replace `<serial>` in the command with that device's serial, keeping the quotes, which stop the shell from reading the angle brackets as redirection.

```sh
ANDROID_SERIAL='<serial>' ./gradlew :contract-tests:connectedAndroidDeviceTest -Pandroid.testInstrumentationRunnerArguments.class=dev.tonholo.ssrcompose.contracttests.textgate.EllipsisFixDeviceTest
```

If the old line limit does not reproduce the failure on that device, the test skips instead of passing, because the control is inconclusive. A Gradle exit code of 0 does not prove a pass. Check the result XML under `contract-tests/build/outputs/androidTest-results/connected/` for one test with zero failures, zero errors and zero skipped.

## 2. Story 2: a server screen places an app composable

The sample server uses hand-written bridges for the composables of `samples/app`, so this story runs today without catalog files. The Gradle tasks that carry a catalog from the app to the server are not built yet: see [the planned catalog steps](#planned-catalog-steps-t047) below.

The two samples are separate builds that share none of their own code: each uses only the root build and its version catalog.

Publish the layoutlib text engine and start the server in one terminal. The server keeps running.

```sh
./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish
./gradlew -p samples/server -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8" run
```

In a second terminal, replace `<serial>` with the device serial, then build, install and launch the app.

```sh
./gradlew -p samples/app -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8" assembleCurrentDebug
adb -s '<serial>' reverse tcp:8788 tcp:8788
android run --device='<serial>' --apks=samples/app/build/outputs/apk/current/debug/sample-app-current-debug.apk --activity=dev.tonholo.ssrcompose.samples.app.MainActivity
android screen capture --device='<serial>' -o story-2.png
```

The `publish` line writes `producer-text-layoutlib` to `build/layoutlib-publication/`, which `samples/server` can read as a Maven repository. Run it again after the module changes. The server needs JDK 21 or later because layoutlib's classes are compiled for it.

Expected: the screenshot shows the sample composables, drawn by the app's own code, with the text the server gave. No producer event reports an accepted introduction yet.

### Connect over Wi-Fi

Run the `publish` line above first, on the server's machine. There,
find its LAN IP with `ipconfig getifaddr en0` on macOS or `hostname -I` on Linux.

Start the server in one terminal.

```sh
SSRCOMPOSE_SAMPLE_HOST='<server-lan-ip>' SSRCOMPOSE_SAMPLE_PORT=8788 ./gradlew -p samples/server run
```

To try a slow network, add `SSRCOMPOSE_SAMPLE_DELAY_MS=150` before the command. The server then holds every
message for 150 ms in each direction, so the answer to the app's first message comes 300 ms later.

The server command keeps running. In another terminal, build the debug APK.

```sh
./gradlew -p samples/app assembleCurrentDebug -PssrComposeSampleServer='ws://<server-lan-ip>:8788'
```

Allow TCP port 8788 in the server firewall only from `<lan-subnet>` (for example,
`192.168.1.0/24`). The sample server has no login, so anyone on the network can
connect while the port is open. Release builds require a `wss://` endpoint.

With the phone on the same Wi-Fi network, install and run the APK as in Story 2.

```sh
android run --device='<serial>' --apks=samples/app/build/outputs/apk/current/debug/sample-app-current-debug.apk --activity=dev.tonholo.ssrcompose.samples.app.MainActivity
```

### Planned catalog steps (T047)

Not built yet: `ssrCatalogDump` fails, so there is no catalog to copy, and `ssrCatalogSync` only logs. Once T047 is done, these commands run before the server starts. The samples then also share the folder of catalogs, `samples/catalogs/`, with one subfolder per catalog version.

```sh
./gradlew -p samples/app ssrCatalogDump
cp -R samples/app/ssr/catalogs/1 samples/catalogs/1
./gradlew -p samples/server ssrCatalogSync
```

Expected, on top of the result above:

- `samples/app/ssr/catalogs/1/` holds `manifest.json` and one part per sample app module with marked composables, together describing every marked sample composable, and running the dump twice gives the same bytes.
- `samples/server` builds with no dependency on `samples/app`. Its `ssr/catalogs/1/` matches the app's folder, and its `ssr/catalogs.lock` holds the fingerprint of that `manifest.json`.
- The server's event output shows one accepted introduction with the device values, the app identity, the catalog version and the contract version, and no catalog in it.

Then break each of these in the sample server, one at a time, and build: a component name that does not exist, a missing required parameter, a text where a choice is expected. Expected: each fails to compile at that line.

## 3. Story 3: a tap runs a lambda on the server

Not built yet: the sample server has no screen for this step, and callbacks of app components are not built (T067 to T070).

```sh
android input --device=<serial> tap 'text=Add one'
android screen capture --device=<serial> -o story-3.png
```

Expected: the count on screen goes up, and the server's output shows the lambda ran in that session. Record the time from the tap to the updated screen from the session log.

## 4. Story 4: server content inside an app composable

The sample screen for this step is not built yet (T079, T080): the sample home screen fills one slot with one text.

Open the sample screen that fills a container's slot with two other composables.

Expected: both appear inside the container, where the app places its slot, in the order the server wrote them.

Then try to fill a slot that passes arguments in the sample server. Expected: a compile error that names the component and the slot, and says that slots with arguments are not supported yet.

## 5. Story 5: apps that did not update keep working

Not built yet (T069, T079, T093, T094): both flavors send catalog version 1, and the sample server has no catalog of version 2 or 3.

Build the sample app's `catalogV1` flavor, which is built from an older set of marked composables and has catalog version 1, and the `current` flavor, which has catalog version 3. Run both against one server that holds the catalogs of versions 1, 2 and 3, each with its own bridge, and registers a `home` screen for version 1 and for version 3.

Expected: each app shows the `home` screen written for its own catalog version, drawn only from what its catalog has.

On the older app, open the sample screen registered for version 1 that, by mistake, places a composable from the version 3 bridge. Expected: "This screen cannot be shown", no partial screen, and a server event that names the composable, the screen, catalog version 1 and catalog version 3.

On the older app, open a screen name that is registered only for version 3. Expected: "This screen cannot be shown", and the app can still open `home`.

Restart the server without the version 1 registration and reopen the older app. Expected: a refusal with a reason and what to do.

## 6. Story 6: a screen follows the device

Not built yet (T099, T100): there is no adaptive sample screen.

With the adaptive sample screen open and its counter above zero:

```sh
adb -s <serial> shell cmd uimode night yes
android screen capture --device=<serial> -o dark.png
```

Then rotate the device and capture again. Expected: the screen matches the theme and the orientation within a second, and the counter keeps its value.

## 7. Same result with no network

While the network is still up, write the layoutlib publication that `samples/server` reads, and keep the `build/layoutlib-publication/` folder:

```sh
./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish
```

Run `./gradlew -p samples/server build` once, so that its dependencies are cached. Then disconnect the machine from the network and run it again. Expected: it builds, and the output is the same as with a network.

Not built yet (T047): the same check for a server that uses saved catalogs. Expected then: it builds from the saved catalogs, with no network.

## 8. Limits and load

`loadTest` holds sessions on one catalog version and prints the memory after each stage. Below are a small run and the full run, which is for Linux, with no swap and the memory limit you give it:

```sh
./gradlew :producer:loadTest -PloadArgs="sessions=60 stage=20"
systemd-run --user --scope -p MemoryMax=<limit> -p MemorySwapMax=0 ./gradlew --no-daemon :producer:loadTest -PloadHeap=10g -PloadArgs="sessions=10000 stage=1000"
```

With `rate=<sessions per second>`, a run then opens `arrivals=<count>` more sessions at that rate (ten seconds of them by default), each at its planned time, and prints one line with the time from there to its first screen, the screens made a second and whether SC-005 is met for the server's share: every first screen in under 1 second. For example, `./gradlew :producer:loadTest -PloadArgs="sessions=60 stage=20 rate=20"`.

A run of the `rows` screen ends by writing one state that every screen shows, 20 times after 5 writes that do not count, and prints until when the first, half and the last session had the new frame, the time for each session and the frames a second.

With `answer=shown`, `answer=waiting` or `answer=declined`, each stage writes once after opening its sessions so every session reaches that state before the memory is read, the client keeps no document, and the run ends without the arrivals or write cost. Use `screen=rows-1000` for the 1,000-row screen.

A report that the scene thread was held is printed as a `NOTE` and does not end the run. Any other event of the producer does.

When the full run goes over the limit, Linux kills it: the command ends with exit code 143, Gradle prints no error and `journalctl --user` says `oom-kill`.

Not built yet (T103). Expected then: a report with 10,000 sessions held at once over 10 served catalog versions, the time to accept an app and send its first screen, and that 1,000 healthy sessions saw no error and no more than 100 milliseconds of extra delay while another session sent invalid and oversized introductions and callback data. Until this runs, those numbers are targets and not facts.

## 9. The Kotlin toolchain

Not built yet (T101, T102): `samples/toolchain-server` does not exist.

In `samples/toolchain-server`, a copy of the sample server set up for the Kotlin toolchain. The Gradle samples use the root build as an included build; the Kotlin toolchain cannot, so it reads the published artifacts. Maven local `0.1.0-SNAPSHOT` resolution with `repositories: [mavenLocal]` and `-Dmaven.repo.local=<disposable-m2>` is verified on the `samples/toolchain-probe/` probe ([research.md R2](design/R2-plugin-order.md#the-order-of-the-two-compiler-plugins-is-a-correctness-matter) and [R5](design/R5-build-tool-plugins.md#the-kotlin-toolchain-probe-t030)). The end-to-end `samples/toolchain-server/` sample (T101/T102), `ssrCatalogSync`, and automatic injection of `-Xcompiler-plugin-order` by a toolchain plugin are not verified yet; today the probe sets `-Xcompiler-plugin-order` in `module.yaml`.

```sh
./gradlew publishToMavenLocal
kotlin do ssrCatalogSync
kotlin build
```

Expected: the same saved catalogs and the same bridges as the Gradle sample. Until T101 and T102 run, the end-to-end Kotlin toolchain sample path is not verified.

## 10. Build performance

Not built yet (T047, T114): there is no `CatalogBuildCacheTest`, so the first command fails, and there is no catalog step. The two sample builds pass.

```sh
./gradlew :gradle-plugin:functionalTest --tests '*CatalogBuildCacheTest*'
./gradlew -p samples/app assembleCurrentDebug
./gradlew -p samples/app assembleCurrentDebug
```

Expected: the functional tests pass: a build with nothing changed runs no catalog step, a change in one module runs only that module's part step and the bundle step, and a second checkout in another folder takes every catalog output from the build cache. The second sample build reports every catalog step as up to date. The numbers for a catalog of 20,000 components are written in research.md R16 with the machine and the commands. T031a measured a prototype first. T115 confirms the numbers on the finished build.
