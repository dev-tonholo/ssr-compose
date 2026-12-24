package dev.tonholo.ssrcompose.tooling

/** One catalog the server holds: its version and the address of its manifest. */
public data class HeldCatalog(
    val version: String,
    val location: String,
)
