package dev.tonholo.ssrcompose.core.catalog

/**
 * The generated resource that carries the app's catalog version from the build to the consumer. It holds the
 * version's label as UTF-8 and nothing else.
 */
public object CatalogVersionResource {
    /** Where the build puts the resource among the app's Java resources. */
    public const val PATH: String = "ssrcompose/catalog-version"

    public fun write(version: CatalogVersion): ByteArray = version.value.encodeToByteArray()

    /**
     * Reads the catalog version from the resource's [bytes].
     *
     * @throws IllegalArgumentException when the bytes are not a catalog version label.
     */
    public fun read(bytes: ByteArray): CatalogVersion = CatalogVersion(value = bytes.decodeToString())
}
