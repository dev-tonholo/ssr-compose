# 0007. Module layout, targets and a build time catalog model

- Status: Accepted
- Date: 2026-11-15
- Modules: `core`, `core-testing`, `catalog-model`, `consumer`, `producer`, `producer-text-layoutlib`, `compiler-plugin`, `tooling`, `gradle-plugin`, `contract-tests`

## Context

The app, the server and the build each need a different part of the library. The catalog is needed only while building, to create types. See [R11](../../specs/001-consumer-catalog-bridge/research.md#r11-modules-and-targets) and [R17](../../specs/001-consumer-catalog-bridge/research.md#r17-the-catalog-is-build-time-only).

## Options

1. A separate `catalog-model` library for the build. Cost: one more artifact, which depends on `core` for the types both sides share.
2. Catalog code in `core`. Cost: its JSON reader and validation would be in every app and every server at run time, where nothing uses them.

## Decision

Option 1. The catalog model, its validation, the manifest and part reader and writer and the index live in `catalog-model`, a JVM library for build time only. `core`, `consumer` and `producer` never depend on it.

The modules are those in `settings.gradle.kts`: `core`, `core-testing`, `catalog-model`, `consumer`, `producer`, `producer-text-layoutlib`, `compiler-plugin`, `tooling`, `gradle-plugin` and `contract-tests`. `consumer` targets Android and JVM desktop. [ADR 0036](0036-target-compose-desktop-in-the-consumer.md) made the desktop target part of the library later. The producer renders screens with Compose UI ([ADR 0015](0015-producer-renders-with-compose-ui-foundation.md)). A `toolchain-plugin` module is planned and does not exist yet.

## Consequences

- Good: apps and servers carry no catalog code, and each shared type has one definition.
- Bad: the running producer cannot look anything up in a catalog.
- Follow-up: the Kotlin toolchain plugin adds the `toolchain-plugin` module (T101).
