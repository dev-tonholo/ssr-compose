# 0034. The producer reports events through a Flow

- Status: Accepted
- Date: 2026-12-06
- Modules: `producer`

## Context

`ProducerObserver` reports refusals, screen problems and trigger outcomes through callbacks. The
producer calls it from sessions and from the scene watchdog. A slow callback can hold a session
worker, and a callback that throws can end a session. The watchdog must also call the same interface
from the scene thread.

This changes [ADR 0032](0032-one-coroutine-owns-each-producer-session.md): the observer is no longer
called from the session, and a throwing observer no longer ends a session. It changes
[ADR 0021](0021-producer-runs-every-scene-on-one-scene-thread.md): the watchdog emits
`SceneThreadHeld` instead of calling `onSceneThreadHeld`.

## Options

1. Keep the observer interface. It is familiar and direct, but callbacks can block a session or
   throw into it, and callbacks come from different threads.
2. A Flow of sealed events. It gives callers one stream to collect and one typed event per report.
   The producer can publish without waiting for collectors, but a full buffer drops old events and
   events with no collector are lost.

## Decision

Choose a Flow of sealed events. `Producer` exposes `events: Flow<ProducerEvent>` beside `serve`,
and the builder no longer accepts an observer. `ProducerEvent` is a public sealed interface with a
data class for each reported event. The producer owns one `MutableSharedFlow` with no replay and a
fixed buffer of 64 events that drops the oldest event when full.

Sessions and the scene watchdog publish with `tryEmit`. Publishing never suspends or blocks a
session or the scene thread. Events published while nobody collects are lost. A collector's
exception does not reach a session through the flow. The server must keep collection separate from
serving, such as with its own `SupervisorJob`, or catch failures in the collector, so a collector
failure cannot cancel the sessions.

## Consequences

- Good: sessions and the scene thread never wait for event collectors.
- Good: a collector exception does not reach a session through the flow.
- Good: callers can handle all reports through one typed stream.
- Bad: events are best effort. A slow collector can miss older events when the buffer fills.
- Bad: events published with no active collector are lost.
- Bad: callers must collect the stream to receive reports.
