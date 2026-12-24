# Architecture decision records

This folder holds the decisions that shape <project>. Each file is one decision.

## Rules

- File name: `NNNN-short-title.md` (four digits, next free number, lowercase words with hyphens).
- Start from [0000-template.md](0000-template.md). Copy it; do not edit the template.
- Status is one of `Proposed`, `Accepted`, `Rejected`, `Deprecated`, `Superseded by NNNN`.
- Do not rewrite an accepted ADR. Write a new one and change only the old status line.
- Add every new ADR to the index below.

How to write one: [.ai/blueprints/adr.md](../../.ai/blueprints/adr.md).

## Index

| Number | Title | Status |
|--------|-------|--------|
| [0001](0001-keep-the-poc-in-a-folder.md) | Keep the proof of concept in a folder and build the library from a clean root | Accepted |
| [0002](0002-ksp-for-tests-only.md) | Use KSP in tests only | Accepted |
| [0003](0003-compiler-created-bridge-per-catalog.md) | The compiler creates one bridge for each held catalog | Accepted |
| [0004](0004-catalog-bundle-with-parts-and-manifest.md) | The catalog is a bundle with a part per module and a manifest | Accepted |
| [0005](0005-build-tool-plugins-over-shared-tooling.md) | Thin build-tool plugins over one shared tooling library | Accepted |
| [0006](0006-catalogs-fetched-at-sync-and-pinned.md) | Catalogs are fetched at sync and pinned | Accepted |
| [0007](0007-module-layout-and-targets.md) | Module layout, targets and a build time catalog model | Accepted |
| [0008](0008-screens-per-catalog-version.md) | Screens are registered per catalog version | Accepted |
| [0009](0009-androidx-compose-test-libraries-for-device-tests.md) | Use the AndroidX Compose test libraries for consumer device tests | Superseded by 0027 |
| [0010](0010-per-module-choice-enums-in-bridge-subpackage.md) | Place per-module choice enums in a bridge subpackage | Accepted |
| [0011](0011-replaceable-text-through-a-string-manager.md) | Replace the consumer's text through a string manager | Accepted |
| [0012](0012-problem-message-style-parameters.md) | Style the default problem message with Material's shape of style parameters | Accepted |
| [0013](0013-preview-annotation-as-compile-only.md) | Set up Compose previews as the Kotlin Multiplatform guide shows, off what apps receive | Accepted |
| [0014](0014-one-opt-in-marker-for-internal-api.md) | One opt-in marker for the library's internal API, in core | Accepted |
| [0015](0015-producer-renders-with-compose-ui-foundation.md) | The producer renders with Compose UI foundation and sends a positioned document | Accepted |
| [0016](0016-app-components-measured-on-the-device.md) | App components are measured on the device and reported to the producer | Superseded by 0031 |
| [0017](0017-app-fonts-travel-in-a-pinned-font-bundle.md) | The app's fonts travel in a pinned font bundle | Accepted |
| [0018](0018-local-switcher-for-interactions-without-a-round-trip.md) | A local switcher is the minimal interaction with no round trip | Accepted |
| [0019](0019-contract-version-1-carries-the-document.md) | Contract version 1 carries the server-rendered document | Accepted |
| [0020](0020-bundle-roboto-as-the-default-font.md) | Bundle Roboto as the default font | Accepted |
| [0021](0021-producer-runs-every-scene-on-one-scene-thread.md) | The producer runs every scene on one scene thread | Accepted |
| [0022](0022-android-variant-api-for-generated-resources.md) | Add generated resources to Android variants through the Android Gradle plugin's variant API | Accepted |
| [0023](0023-producer-converts-text-sizes-with-the-font-scale-curve.md) | The producer converts text sizes with the font scale curve | Accepted, amended by 0026 |
| [0024](0024-text-gate-producer-half-in-contract-tests-jvm.md) | The text gate's producer half runs in a JVM target of contract-tests | Rejected |
| [0025](0025-device-measures-server-text.md) | The device measures server text and reports its sizes | Not chosen; fallback D of 0026 |
| [0026](0026-producer-measures-text-with-layoutlib.md) | The producer measures text with layoutlib's Android text classes | Accepted (L2b) |
| [0027](0027-compose-decides-the-versions-of-libraries-tied-to-it.md) | Let Compose decide the versions of the libraries tied to it | Accepted |
| [0028](0028-live-session-wakes-on-its-own-scene-invalidations.md) | A live session wakes only when its own scene reports a change | Accepted |
| [0029](0029-one-font-resolver-keyed-by-file-fingerprint.md) | One font resolver for every scene, with each font named by its file's fingerprint | Superseded by 0030 |
| [0030](0030-one-font-resolver-per-font-bundle-version.md) | One font resolver per font bundle version, loaded up front in a fixed order | Replaced in part by 0043 |
| [0031](0031-app-components-measured-under-the-producers-constraints.md) | App components are measured under the producer's constraints, against what the document holds | Accepted, amended by 0039 |
| [0032](0032-one-coroutine-owns-each-producer-session.md) | One coroutine owns each producer session | Accepted |
| [0033](0033-ui-inputs-use-immutable-collections.md) | UI inputs use immutable collections, and core marks its UI types immutable | Accepted |
| [0034](0034-producer-reports-events-through-a-flow.md) | The producer reports events through a Flow | Accepted |
| [0035](0035-the-caller-owns-and-closes-a-connection.md) | The caller owns and closes a Connection | Accepted |
| [0036](0036-target-compose-desktop-in-the-consumer.md) | Target Compose Desktop in the consumer | Accepted |
| [0037](0037-producer-unpacks-the-layoutlib-runtime-from-its-classpath.md) | The producer unpacks the layoutlib runtime from its class path | Accepted |
| [0038](0038-server-text-refuses-ontextlayout-for-now.md) | Server text refuses onTextLayout for now | Accepted |
| [0039](0039-one-frame-in-flight-and-the-device-confirms.md) | One frame in flight per screen, and the device confirms a pending document | Accepted |
| [0040](0040-the-consumer-session-is-main-thread-only.md) | The consumer session is main-thread-only | Accepted |
| [0041](0041-a-scroll-places-only-the-children-near-its-viewport.md) | A scroll places only the children near its viewport | Accepted |
| [0042](0042-cbor-is-the-wire-codec.md) | CBOR is the wire codec | Accepted |
| [0043](0043-each-screen-scene-has-its-own-font-resolver.md) | Each screen scene has its own font resolver | Accepted |
| [0044](0044-an-update-carries-only-what-changed.md) | An update carries only what changed | Proposed |
