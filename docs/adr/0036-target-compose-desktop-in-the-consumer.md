# 0036. Target Compose Desktop in the consumer

- Status: Accepted
- Date: 2026-12-07
- Modules: `consumer`

## Context

Compose Desktop apps need to show the same server-rendered documents as Android apps. The contract tests also need to run the producer and consumer together on one desktop Compose runtime, without swapping Compose jars.

## Options

1. Keep the consumer on Android and swap Compose jars in host tests. This keeps the current target list and leaves desktop apps without a consumer.
2. Add a JVM target to the consumer. Desktop apps and the contract tests can use the same library and Compose runtime.

## Decision

Choose option 2. The consumer targets Android and JVM desktop. The JVM target exposes the shared consumer API, including `SsrScreen`, and loads its bundled Roboto family from JVM resources as specified in [ADR 0020](0020-bundle-roboto-as-the-default-font.md).

## Consequences

- Desktop apps supply a `Connection` and use the same document renderer as Android apps.
- Desktop apps supply the platform Skiko runtime and a coroutines main dispatcher, such as `kotlinx-coroutines-swing`.
- The consumer ships without a desktop sample or a desktop-specific transport.
- Moving the contract tests to the JVM target is a follow-up.
