Crew role: worker · Dispatched by: engineering-manager · Item: #385 (T128, slice 1: check the packaged fonts at start)

# Goal and why

A server can hold font bundles that the build packed. Nobody checks them when the server starts, so a broken font would show up later, on a user's screen. The owner approved that the server does not start and says which font is broken.

# Size

Medium: two new internal classes, one seam in `Producer.kt`, about 16 tests.

# Skills

`build-and-verify` before the first Gradle command, `system-architecture` for the module boundaries.

# Base

`main`, newest commit. Name it in the report. Your branch: `feat/385/check-fonts-at-start`.

# What to do

The design is approved. Read all of `git show origin/crew/cloud-briefs:385/slice-1.md` and build "First slice". It was written at an older commit. `git show origin/crew/cloud-briefs:385/design.md` says in "What changed since slice 1 was designed" what is old in it: read that part too, and check each path and name before you use it.

The owner decided three points that the design leaves open:

- a broken font stops the start, with the version, the family and the file in the message
- two font indexes on the class path stop the start
- fonts are read through the library's own class loader

# Proof

Every test of the design's two tables, each red first and red again under its own break.

# Commands

- `./gradlew :producer:test --tests '*StartupFontBundlesTest' --tests '*ProducerStartupTest'`
- `./gradlew :producer:check :contract-tests:check`
- The full check of the common rules, once

# Out of scope

Admitting a font version, Layoutlib, a resolver, the public `fonts(version) { }` builder, `core`, `tooling`, `gradle-plugin`, `consumer`.

# When stuck

If a check needs something that only `tooling` has, stop and report it: `producer` cannot depend on `tooling`.
