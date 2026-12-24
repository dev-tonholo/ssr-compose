# 0008. Screens are registered per catalog version

- Status: Accepted
- Date: 2026-11-15
- Modules: `producer`

## Context

Apps of several catalog versions talk to one server, and an app must never receive a component its catalog does not have. See [R10](../../specs/001-consumer-catalog-bridge/research.md#r10-screens-per-catalog-version-and-the-guard).

## Options

1. Screens registered for each catalog version. Cost: screens for two versions repeat their layout, because the two bridges are different functions.
2. One bridge, with automatic adaptation of a screen to an older catalog and replacements for missing composables. Cost: the server would not choose what an older app shows or when to stop serving it. The owner turned it down on 2026-11-15.
3. A run time `has` check. Cost: every screen would have to ask before it uses a composable. The owner turned it down on 2026-11-15.

## Decision

Option 1. A server developer registers screens for each catalog version. An app of a version with no screens is refused at the introduction. An app that asks for a name with no screen for its version is told the screen cannot be shown, and its session stays accepted.

Every placed component carries the catalog version of its bridge. Before a screen is sent, the producer compares it with the session's version. On a mismatch it does not send the screen, tells the app the screen cannot be shown and reports a `ProducerEvent`. The version is not part of the message on the wire.

## Consequences

- Good: an app never receives a component its catalog does not have, and a server developer stops serving a version by removing its registration.
- Bad: screens repeat their layout across versions. State and logic can be shared as plain Kotlin.
- Follow-up: the spec states this cost. The user documentation does not yet.
