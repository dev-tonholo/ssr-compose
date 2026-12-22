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

    /** The most bytes asked for in one read, over every time the resource was opened. */
    var largestLimit: Int = 0
        private set

    override fun open(): OpenedFontResource = object : OpenedFontResource {
        override val reportedSizeBytes: Long? = this@FakeFontResource.reportedSizeBytes

        override fun readAtMost(limit: Int): ByteArray {
            largestLimit = maxOf(largestLimit, limit)
            return read(limit)
        }

        override fun close() = Unit
    }
}
