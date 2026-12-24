package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.tooling.lock.LockFile

/** `ssr/catalogs.lock`: one entry per held catalog, with the fingerprint of its manifest. */
internal val catalogLock = LockFile(section = "catalogs")
