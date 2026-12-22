package dev.tonholo.ssrcompose.producer.internal.font

import java.io.File
import java.io.InputStream
import java.net.JarURLConnection
import java.net.URISyntaxException
import java.net.URL

private const val FILE_PROTOCOL = "file"

/** Where the packaged font bundles are read from. */
internal interface FontResources {
    /** Every place [path] is found, in class path order. */
    fun locationsOf(path: String): List<FontResource>
}

internal interface FontResource {
    val location: String

    /** The class path entry that holds it. */
    val root: String

    /** Equal for one file that is reached in two ways, such as through a link. */
    val identity: String

    /** Opens the resource. The caller closes it. */
    fun open(): OpenedFontResource
}

internal interface OpenedFontResource : AutoCloseable {
    /** The size the source reports, or null when it does not know. */
    val reportedSizeBytes: Long?

    /** Reads at most [limit] bytes. */
    fun readAtMost(limit: Int): ByteArray
}

internal class ClassLoaderFontResources(
    private val classLoader: ClassLoader = ClassLoaderFontResources::class.java.classLoader,
) : FontResources {
    override fun locationsOf(path: String): List<FontResource> =
        classLoader.getResources(path).asSequence().map { url -> UrlFontResource(url = url, path = path) }.toList()
}

private class UrlFontResource(private val url: URL, path: String) : FontResource {
    override val location: String = url.toString()

    override val root: String = path.split("/").fold(initial = location) { found, _ ->
        found.substringBeforeLast(delimiter = "/")
    }

    override val identity: String get() = when (val connection = url.openConnection()) {
        is JarURLConnection -> "${connection.jarFileURL.realLocation()}!/${connection.entryName}"
        else -> url.realLocation()
    }

    override fun open(): OpenedFontResource {
        val connection = url.openConnection().apply { useCaches = false }
        return OpenedUrlFontResource(stream = connection.getInputStream(), length = connection.contentLengthLong)
    }
}

private fun URL.realLocation(): String {
    val isLocalFile = protocol == FILE_PROTOCOL && host.isNullOrEmpty()
    if (!isLocalFile) return toString()
    return try {
        File(toURI()).canonicalPath
    } catch (_: URISyntaxException) {
        toString()
    }
}

private class OpenedUrlFontResource(private val stream: InputStream, length: Long) : OpenedFontResource {
    override val reportedSizeBytes: Long? = length.takeIf { it >= 0 }

    override fun readAtMost(limit: Int): ByteArray = stream.readNBytes(limit)

    override fun close(): Unit = stream.close()
}
