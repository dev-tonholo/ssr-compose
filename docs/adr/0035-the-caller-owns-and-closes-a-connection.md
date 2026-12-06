# 0035. The caller owns and closes a Connection

- Status: Accepted
- Date: 2026-12-06
- Modules: `core`, `producer`, `consumer`

## Context

The previous R22 design assigned connection cleanup to the producer session on every path. That made the session catch transport failures to close the connection, attach a close failure as suppressed, and tell a dead connection from a real failure. The connection can start closing without suspending. Each transport handles any asynchronous cleanup in its own scope.

The caller that opens a connection must close it. The producer session must return after refusal or when the app side ends. Transport failures must reach the caller, and cancellation must still propagate.

## Options

1. The previous R22 design has the producer close the connection. This keeps cleanup inside the session, but makes it catch generic failures and manage close failures.
2. A suspend helper that rebuilds `use`. This can close after a suspending block, but duplicates the standard library's `use` and needs its own failure handling.
3. `Connection` is `AutoCloseable` and the caller closes it. This uses the standard `use`, but callers must close every connection they open.

## Decision

Choose option 3. `Connection` extends `AutoCloseable`, and `close()` is a plain function. Whoever opens a connection closes it with `use`. Server code calls `connection.use { producer.serve(it) }`, and the consumer session closes the connection it opened the same way.

`Producer.serve` never closes the connection. It returns when the session ends, including after a refusal or when the app's side ends. A failure from `send` or from the incoming side that is not a normal end propagates to the caller. While a reply is being sent in a child coroutine, the session keeps reading `incoming`; only the conversation coroutine decides what to send. When `incoming` completes, the session cancels the pending send and `serve` returns normally. A cancelled `serve` rethrows its cancellation.

This changes [ADR 0032](0032-one-coroutine-owns-each-producer-session.md): the session no longer closes the connection.

## Consequences

- Good: callers use the standard `use` to close connections.
- Good: the session has no generic catch for transport failures or close failures.
- Bad: each caller that opens a connection must close it.
- Bad: transports that need asynchronous cleanup must start it in their own scope.
