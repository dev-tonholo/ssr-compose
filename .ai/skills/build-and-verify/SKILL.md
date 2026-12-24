---
name: build-and-verify
description: Build, test and run this repository, and read the common failures. Use before reporting any change as done, when a build or test fails, or when you need to run the samples or the proof of concept.
---

# Build and verify

How to build and check this repository. The rules are in [testing](../../rules/testing.md) and [ui-compose](../../rules/ui-compose.md).

The root is a Gradle build with the modules `:core`, `:core-testing`, `:catalog-model`, `:consumer`, `:producer`, `:producer-text-layoutlib`, `:compiler-plugin`, `:tooling`, `:gradle-plugin` and `:contract-tests`. The samples in `samples/` are separate builds. The proof of concept in `poc/` is a separate Gradle project with the modules `:protocol`, `:server` and `:app`. Run every command from the repo root.

Before the first Gradle command, run `export LANG=C.UTF-8 LC_ALL=C.UTF-8` in that shell.

## Steps

1. Fast loop, a JVM module: `./gradlew :catalog-model:test`, and the same for `producer`, `producer-text-layoutlib`, `compiler-plugin`, `tooling` and `gradle-plugin`. `./gradlew :producer:test` leaves out `skikoRegisteredTest`, `brokenPackagedFontsTest` and `loadHarnessTest`. `./gradlew :producer:check` runs them all.
2. Fast loop, a multiplatform module: `./gradlew :core:jvmTest`, and the same for `core-testing`, `consumer` and `contract-tests`.
3. Android host tests, which the `jvmTest` tasks do not run: `./gradlew :contract-tests:testAndroidHostTest` and `./gradlew :consumer:testAndroidHostTest`, and the same for `core` and `core-testing`.
4. Everything in the root modules: `./gradlew build`. The tests of `build-logic` are not part of it: `./gradlew -p build-logic test`.
5. A faster run without the Gradle TestKit tests: `./gradlew build -x functionalTest --continue --configuration-cache`.
6. Gradle plugin TestKit tests: `./gradlew :gradle-plugin:functionalTest`.
7. Consumer device tests: `./gradlew :consumer:compileAndroidDeviceTest` compiles them. `ANDROID_SERIAL='<serial>' ./gradlew :consumer:connectedAndroidDeviceTest` runs them and needs a device. The device tests of `contract-tests` are in [Text layout checks](../../../specs/001-consumer-catalog-bridge/quickstart.md#1b-text-layout-checks).
8. Producer measurements, which `check` does not run: `./gradlew :producer:scaleTest` and `./gradlew :producer:loadTest`. See `producer/build.gradle.kts`.
9. Run the samples: see [Run the sample](../../../README.md#run-the-sample).

## Common failures

- `BridgeLimitsTest` fails with `NoClassDefFoundError`: the shell has no UTF-8 locale. Export `LANG` and `LC_ALL` as above.
- `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", fails when the build runs as root, since root can write to a read-only folder.
- detekt fails on a long test name: shorten the name.

## Verify

Run these before you report. Step 5 does not replace `./gradlew build`.

```sh
./gradlew build
./gradlew -p build-logic test
python3 .ai/scripts/check-links.py
python3 .ai/scripts/sync-agents.py --check
```

## Proof of concept

### Steps

1. Fast loop, one module: `./poc/gradlew -p poc :server:test`, `./poc/gradlew -p poc :protocol:test` or `./poc/gradlew -p poc :app:testDebugUnitTest`.
2. Full check: `./poc/gradlew -p poc build detekt`.
3. Run the server: `./poc/gradlew -p poc :server:run`. It listens on port 8787. Port 8080 on the owner's machine belongs to another project. Stop the server with `kill $(lsof -ti tcp:8787 -sTCP:LISTEN)`.
4. Find the device serial with `adb devices`. Pass the serial to every device command. Ask the owner before you touch a physical phone.
5. Forward the server port to the device: `adb -s <serial> reverse tcp:8787 tcp:8787`.
6. Build the app: `./poc/gradlew -p poc :app:assembleDebug`.
7. Install and launch it: `android run --device=<serial> --apks=poc/app/build/outputs/apk/debug/app-debug.apk --activity=dev.tonholo.ssrcompose.app.MainActivity`. Not verified: not run with the `android` CLI when this file was written. The Gradle form `ANDROID_SERIAL=<serial> ./poc/gradlew -p poc :app:installDebug` was run and works.
8. Look at the result: `android screen capture --device=<serial> -o <file>.png`.
9. See the session traffic: `adb -s <serial> logcat -d -s SsrSession:D`.
10. UI tests: `ANDROID_SERIAL=<serial> ./poc/gradlew -p poc :app:connectedDebugAndroidTest`. It needs a device.

### Common failures

- The app shows "Failed to connect": the server is not running, or the port forward is gone. Run steps 3 and 5 again.
- The app shows "The server closed the connection": the server stopped. Start it and tap Retry.
- A Kotlin version error from kotlinx.rpc: check that the kotlinx.rpc version in `poc/gradle/libs.versions.toml` supports the PoC's Kotlin version (0.10.4 supports Kotlin 2.5.0).

### Verify

```sh
./poc/gradlew -p poc build detekt
```

## Report

Say which commands you ran and their result, which device you used, and which steps you could not run and why.
