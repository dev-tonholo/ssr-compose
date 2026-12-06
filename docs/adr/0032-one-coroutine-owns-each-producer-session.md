# 0032. One coroutine owns each producer session

- Status: Accepted
- Changed part: sessions publish events through `Producer.events`; a throwing collector cannot end a session under [ADR 0034](0034-producer-reports-events-through-a-flow.md).
- Date: 2026-11-29
- Modules: `producer`

## Context

T051 builds the producer's session: one connection, its handshake, its open screen and everything it sends ([research.md R22](../../specs/001-consumer-catalog-bridge/research.md#r22-the-producer-its-builder-and-the-session-t051-55)). Several things happen to a session at once. Frames arrive from the app. The open screen's `LiveScreen` produces documents on the producer's one scene thread ([ADR 0021](0021-producer-runs-every-scene-on-one-scene-thread.md)). Later tasks add triggers (T067), device changes (T097), measurements (T125) and font changes (T128). Each of them reads or changes the session's state: its introduction, its open screen, its language and its rate budgets.

The forces:

- The connection delivers frames in order and expects them sent in order ([messages.md](../../specs/001-consumer-catalog-bridge/contracts/messages.md#rules) rule 12). `Accepted` must come first, and no frame of a replaced screen may follow the reply to the `OpenScreen` that replaced it.
- One process holds up to 10,000 open sessions (SC-011, T129). A session must cost no thread, no timer while idle, and no queue that grows.
- Scene work must stay on the scene thread, and encoding and sending must stay off it (ADR 0021).
- A server developer calls `serve(connection)` from whatever their server runs on, which may be an event loop that must not run CPU work such as encoding an 8 MiB document.
- A screen that fails, or holds what a document cannot express, must not end the session (the session state table in [data-model.md](../../specs/001-consumer-catalog-bridge/data-model.md#session-producer)).

## Options

1. One coroutine owns the session. It selects over the next incoming frame and the open screen's next event and handles one at a time. It is the only code that touches the session's state and the only one that sends. Incoming frames arrive through a channel with no buffer, and the screen's frames through a conflated channel. It runs on `Dispatchers.Default`, inside `serve`'s own coroutine scope. Correct by confinement, with no lock. A slow send holds the session's reading, which is the back pressure the transport expects. Each later task adds one branch to its `when` and a file of its own.
2. A reader coroutine and a writer coroutine that share the session's state under a lock. Reading goes on while a large document is sent. Every later task must take the lock right, two coroutines can send, so the order of `Accepted`, `Screen` and `ScreenUnavailable` needs its own rule, and a lock held across a suspending send can block the other side.
3. The session on the scene thread, next to its scene. No hop between the session and its screen. Encoding, decoding and sending would hold the scene thread that every screen of the process shares, which ADR 0021 rules out.
4. The session on the caller's dispatcher, as option 1 but without the switch to `Dispatchers.Default`. One fewer hop. A server that calls `serve` from an event loop would encode documents on it, and the library cannot see which kind of dispatcher it was given.

## Decision

Option 1, accepted on 2026-12-05. `serve` switches to the session context, `Dispatchers.Default` unless a test gives another, and opens a `coroutineScope`, so every coroutine of the session is a child of the caller's and none is stored. One conversation coroutine owns all of the session's state and is the only sender after acceptance. Replacing or closing a screen cancels its collecting job and waits for it, so a session holds at most one scene and no frame of an old screen is sent after it. The `ProducerObserver` is called only from the session's own coroutine, never from the scene thread; R20 slice 3a's watchdog is the one other caller.

It is the only option where the order of what a session sends follows from its structure instead of a rule every later task must keep, and it costs no thread and no lock.

## Consequences

- Good: no lock and no shared mutable state in the session; each later task adds a branch and a file.
- Good: a slow app or network slows only its own session, and its screen sends the latest document, never a backlog.
- Good: the server's own dispatcher never encodes a document.
- Bad: while a large document is sent, the session reads nothing from the app. Frames wait in the transport, as the connection allows.
- Bad: replacing or closing a screen waits for the scene thread. While a composition blocks it, every session that opens, replaces or closes a screen waits too (ADR 0021).
- Bad: an observer that blocks holds a `Dispatchers.Default` worker. Its KDoc says it must be thread safe and must not block.
- Follow-up: T051 builds it in slices 2 to 4 of R22; T125 slice 11 part A adds measurements, and T067, T097, T125 slice 11 part B, T127 and T128 add their branches.
