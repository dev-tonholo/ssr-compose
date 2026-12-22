Crew role: worker · Dispatched by: engineering-manager · Item: #340 (R3, slice 1: the screen answers a size question without its document)

# Goal and why

An app can ask the screen how tall or wide it wants to be (`IntrinsicSize`). While a document shows, the screen answers with the document's size. When the parent shrinks once, the document gets small, the answer gets small, and the screen never grows back. The owner approved that it answers with the window's side while a document shows.

# Size

Small to medium: about 150 lines in `consumer`.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the rule that only the server arranges a document.

# Base

`main`, newest commit. Name it in the report. Your branch: `feat/340/size-answers-without-document`.

# What to do

The design is approved. Read all of `git show origin/crew/cloud-briefs:340/design-2b.md`, and build "Slice 1: intrinsic answers without the document". Its probe, in the part "Unproven", comes first: put it in as a test, run it, and keep the output. If the probe passes on unchanged code, stop and report it, because then this slice is not needed.

The design was written at `411afd4e`. `main` has moved, so check each path and name before you use it.

"Text to land" holds the exact sentences for this slice: in `plan.md` the "Loading size" bullet, and in `docs/limitations.md` the last bullet of "Viewport". The other sentences belong to slice 2.

# Proof

Both tests of the slice, each red before the code, and each break the design names. Points 1, 2, 3 and 5 of the design's validation checklist hold: say for each one how you checked it.

# Commands

- `./gradlew :consumer:jvmTest --tests '*Viewport*'`
- `./gradlew :consumer:check :contract-tests:check`
- The full check of the common rules, once

# Out of scope

Slice 2: sending `ViewportChanged`, `ReportQueue`, `ConsumerSession`, both sample manifests.

# When stuck

If an existing test needs another change than the two that the design names, stop and report it.
