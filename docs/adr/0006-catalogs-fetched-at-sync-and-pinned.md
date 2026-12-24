# 0006. Catalogs are fetched at sync and pinned

- Status: Accepted
- Date: 2026-11-15
- Modules: `tooling`, `gradle-plugin`

## Context

A server project builds against catalogs that an app publishes at a web address or a file path. See [R6](../../specs/001-consumer-catalog-bridge/research.md#r6-fetching-at-sync) and the [build tooling contract](../../specs/001-consumer-catalog-bridge/contracts/build-tooling.md).

## Options

1. A sync step fetches, checks, saves and pins each catalog. Cost: the saved catalogs and the lock file are committed, and a changed manifest waits for `--update`.
2. Fetching during a build. Cost, as read here since the sources state none: a build would need the network, and two builds of the same commit could use different catalogs.

## Decision

Option 1. `ssrCatalogSync` fetches each manifest and its parts, checks them, saves them in `ssr/catalogs/<version>/` and writes the location and the SHA-256 of the manifest to `ssr/catalogs.lock`. A catalog is saved whole or not at all. Builds read the saved copies only. The sync also runs on IDE import.

Only `https` addresses and file paths are accepted, unless the developer opts in to something else. A manifest or a part over the size cap, 16 MiB each by default, is refused before it is read.

## Consequences

- Good: the same commit builds the same way, with or without a network.
- Bad: a developer has to sync and commit to get a new catalog. The sync on IDE import relies on the JetBrains `idea-ext` plugin and is not checked in an IDE.
- Follow-up: the sync itself is not built yet. In `gradle-plugin`, `ssrCatalogSync` is a stand-in that only logs a line (T046, T047).
