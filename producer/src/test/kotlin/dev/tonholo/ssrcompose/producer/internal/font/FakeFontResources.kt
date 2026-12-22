package dev.tonholo.ssrcompose.producer.internal.font

internal class FakeFontResources : FontResources {
    private val resources = mutableMapOf<String, FontResource>()

    var lookupFailure: Exception? = null

    fun put(path: String, resource: FakeFontResource) {
        resources[path] = resource
    }

    override fun locationsOf(path: String): List<FontResource> {
        lookupFailure?.let { throw it }
        return listOfNotNull(resources[path])
    }
}

internal class FakeFontResource(
    private val reportedSizeBytes: Long? = null,
    private val read: (limit: Int) -> ByteArray,
) : FontResource {
    override val location: String = "fake"

    override val root: String = "fake"

    override val identity: String = "fake"

    /** The bytes asked for by every read so far. */
    var askedBytes: Long = 0
        private set

    /** How many times it was opened. */
    var opens: Int = 0
        private set

    override fun open(): OpenedFontResource = object : OpenedFontResource {
        init {
            opens++
        }

        override val reportedSizeBytes: Long? = this@FakeFontResource.reportedSizeBytes

        override fun readAtMost(limit: Int): ByteArray {
            askedBytes += limit
            return read(limit)
        }

        override fun close() = Unit
    }
}
