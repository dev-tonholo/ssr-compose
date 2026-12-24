# 0040. The consumer session is main-thread-only

- Status: Accepted
- Date: 2026-12-11
- Modules: `consumer`

## Context

The consumer session, its documents, its report queue and its handled-frame tracker keep plain mutable state. The screen calls into them from the main thread, and the session runs its conversation as coroutines. Nothing stopped a caller from running the session on another dispatcher, where two threads would touch that state.

## Options

1. Make the state thread-safe with locks, atomics or a channel that owns it. Any dispatcher is safe, but every field and every wait needs care, and the session is easy to break.
2. Keep the session on the main thread, switch to it inside `ConsumerSession.run`, and mark the classes `@MainThread`. No locks, one owner, and no caller can pick the wrong dispatcher. Decoding and encoding still run in the decoding context.

## Decision

Choose option 2. `ConsumerSession.run` switches to its main context, which defaults to `Dispatchers.Main.immediate` and which tests can replace the way they replace the decoding context. `ConsumerSession`, `SessionDocuments`, `ReportQueue` and `HandledFrames` are marked `@MainThread`, and so are the session functions the screen calls.

The marks come from `androidx.annotation:annotation`, which publishes JVM and Android artifacts and is used from the consumer's common code. The owner approved it for this and for later androidx.annotation annotations.

Amended on 2026-12-23 for [#343](https://github.com/dev-tonholo/ssr-compose/issues/343). The session also collects the connection's frames in the decoding context, so an app's connection that copies a large frame does not do it on the main thread. What a frame says is still handled on the main thread, one frame at a time. The session also encodes and sends in the decoding context, one message at a time and in the order they were given, and the main thread does not wake up when an acknowledgement has left, unless the screen did not show that frame or something else waits to be sent. What is sent, and when, is still decided on the main thread.

## Consequences

- The session state needs no locks.
- Hosts on JVM desktop supply a main dispatcher, as they already do for `SsrScreen`.
- A session that runs for a long time on the main thread must not block it. Heavy work stays in the decoding context.
- `@MainThread` is a lint hint on Android and documentation elsewhere. A test runs the session from another dispatcher and checks that its work stays on the main context.
