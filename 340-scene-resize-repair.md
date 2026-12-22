Crew role: worker · Dispatched by: engineering-manager · Item: #340 (first slice: repair after the review)

# Goal and why

The review of `feat/340/scene-resize` found two faults in what a resize does to app components. Both must be fixed before the next slice, which lets the app resize a screen, can be used.

# Size

Medium: one class of the producer, its tests and a few lines of documents.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` before you change when a report is stale.

# Base

Branch `feat/340/scene-resize`, head `209a82e3`, two commits on `32636dd5`. Your branch: `crew/340-scene-resize-repair`, made from that head. Add your work as new commits on top and leave the two commits as they are.

# Read first

The review: `git fetch origin crew/report-340-scene-resize-review`, then `git show FETCH_HEAD:cloud-report.md`. Findings 1 to 4 and the nits. It gives the probes with their numbers. The rule behind the first two is `docs/adr/0031-app-components-measured-under-the-producers-constraints.md`.

# What to change

1. Finding 1, `producer/src/main/kotlin/dev/tonholo/ssrcompose/producer/internal/LiveScreen.kt`, `sendChanges`: a resize is a new change, so the count of measuring rounds starts again when a new setup is applied. The review shows a fix with `rounds.reset()`. That call also drops the reports that the screen was holding. Check this case before you use it: a component whose space does not change with the resize has a held report. The device sends that size again only when a new document shows another size for it. If the size can get lost, start the count again without dropping such a report. Write the test for it either way.
2. Findings 2 and 3, the same file: a new density makes every earlier report stale, as a device change does. Today the caller must know that and call `contextChanged()` first. Let the screen do it itself, on the scene thread, in the same step that applies a setup with another density. `resize` then needs no second call and nothing can be rendered between the two. A setup with the same density changes nothing about earlier reports. If `contextChanged()` was called just before, the screen must not lose more than it does today.
3. Finding 4: the sentence in `specs/001-consumer-catalog-bridge/research.md`, R22, slices, item 7. Use the review's text after checking it against the code. Move the new bullet out from under the "not proven" heading, or say there that it is proven now.
4. The nit on the KDoc of `SceneSetup.kt:13`: it is also what a resize gives.

# Tests first

1. The drag of finding 1: ten sizes, each applied before the screen settles. No `LayoutNotSettled`, every document stays pending until the last size is measured, and the last one has the last size.
2. The held report of a component that the resize does not touch.
3. A component that never settles still reaches the limit, also with one resize in the middle. The limit must not disappear.
4. Finding 2 without `contextChanged()`: after a resize to another density the document is pending and the component is not measured.
5. A resize with the same density keeps the measured size of a component whose space did not change.
6. A report that was sent for the old density and arrives after the new setup was applied is ignored as stale.

Break the code for each one and see it fail for its own reason.

# Commands

- `./gradlew :producer:test :producer:detekt --configuration-cache` while you work, and on each commit
- the full check of `common.md`, once, on the last code commit
- `python3 .ai/scripts/check-links.py` and `python3 .ai/scripts/sync-agents.py --check`

# Commit messages

- `fix(producer): start the measuring rounds again when a screen is resized`
- `fix(producer): treat reports as stale after a new density`
- `docs(spec): record that a live scene can be resized`

# Out of scope

Routing `ViewportChanged` or `DeviceChanged` from the session (another branch does the first), the consumer, `java.util.concurrent` in this file (another branch), the wire messages.

# When stuck

If a test of `MeasuringRounds` or `ReportApplier` that exists today must change its expected result, stop and say which one and why.

# Report

As in `common.md`, plus the review's two probes run again with their new numbers.
