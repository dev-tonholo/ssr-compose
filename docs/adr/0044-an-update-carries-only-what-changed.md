# 0044. An update carries only what changed

- Status: Proposed
- Date: 2026-12-24
- Modules: `core`, `producer`, `consumer`

## Context

Every update sends the whole screen. On the Moto G6 a 1,000-row screen is a frame of about 355 KB, and decoding it took 225.7 ms at the median, against the 50 ms that SC-020 allows for decoding and preparing. On a newer revision, with frames of about 249 KB, decoding and preparing together still took 118.4 ms at the median ([the run](../../specs/001-consumer-catalog-bridge/measurements.md#decoding-and-preparing-sc-020)). That revision met SC-017. SC-019 was met on an older one and not measured again. SC-020 says that the producer then sends only what changed.

What limits the answer:

- [ADR 0039](0039-one-frame-in-flight-and-the-device-confirms.md) keeps one frame in flight. After `shown = true` the device holds that revision, in its confirmed form if it was pending. After `shown = false` the producer does not know what the device holds.
- A problem can replace a shown screen, and no message says so.
- The document's rules must hold after each update, and a wrong picture must never be shown.
- The codec can change.

## Options

1. A patch by node id from the last shown revision, and a message with which the device asks for the whole screen. Cost: two new messages, a second way to build a document on the device, and more state on the producer.
2. A binary codec and whole screens. Cost: every node is still built and compared for each update.
3. Compression and whole screens. Cost: decoding stays.
4. Changed rows as whole subtrees. Cost: a list or a slot is sent whole whenever its own size changes.
5. A patch from the last sent revision, shown or not. Cost: after `shown = false` the producer cannot know whether the device still has it.
6. A patch with a hash of the result. Cost: a walk of the document on both sides for each update.

## Decision

Option 1. The rules are 15 to 18 of [contracts/messages.md](../../specs/001-consumer-catalog-bridge/contracts/messages.md#rules).

- `core` defines a patch and applies it, for both sides. The producer finds the changes in its own way, applies the patch to its base and compares before it sends it.
- The base is the last revision answered with `shown = true`. The device checks that it shows it.
- A patch that does not fit is answered with `PatchNotApplied`, and the whole screen follows with the same revision. Rule 14's window stays full meanwhile.
- The producer sends the whole screen when a patch would write more than half of the nodes.
- Contract version 1 changes in place, because nothing is released.

## Consequences

- Good: one changed text in a 1,000-row screen is about 230 bytes in place of 352,288.
- Good: an update that changes the size of a few nodes can send two small messages in place of two whole screens.
- Good: the producer encodes less. Finding, checking and encoding a patch took less time than encoding the whole screen, on a desktop at 1,000 and 10,000 rows.
- Bad: a row added at the top still moves every row after it, about 15.7 KB for 2,000 nodes. What that costs on a phone is in the [phone run](../../specs/001-consumer-catalog-bridge/measurements.md#decoding-and-preparing-with-patches-sc-020).
- Bad: in a list without `key(...)`, a row added or removed near the top changes every row after it. The whole screen is then sent when that is more than half of its nodes.
- Bad: the device builds a document in two ways, which must give the same result. A test compares them on random documents.
- Bad: the producer holds one more document while a frame waits for its answer.
- Amends ADR 0039: after `shown = false` a patch starts from the last shown revision. When there is none, the next frame is a whole `Screen`. A whole `Screen` can repeat the revision of a patch.
