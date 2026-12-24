package dev.tonholo.ssrcompose.tooling

import com.sun.net.httpserver.HttpServer
import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleFiles
import dev.tonholo.ssrcompose.catalog.bundle.CatalogBundleWriter
import dev.tonholo.ssrcompose.catalog.bundle.SizeCap
import dev.tonholo.ssrcompose.catalog.model.Catalog
import dev.tonholo.ssrcompose.catalog.model.CatalogPart
import dev.tonholo.ssrcompose.catalog.model.ComponentDescriptor
import dev.tonholo.ssrcompose.catalog.model.PartName
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.tooling.fetch.LocationFetcher
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress

private const val OK = 200
private const val NOT_FOUND = 404
private const val NO_BODY = -1L

/**
 * An app's published catalogs behind a local web server that records each request, next to a server folder that
 * syncs them.
 */
internal class CatalogServerFixture(root: File) : AutoCloseable {
    val published: File = root.resolve("app/catalogs").apply { mkdirs() }
    val server: File = root.resolve("server").apply { mkdirs() }
    val savedRoot: File = server.resolve("ssr/catalogs")
    val lockFile: File = server.resolve("ssr/catalogs.lock")
    val reports = mutableListOf<String>()

    /** The `<version>/<file>` of each request the web server got. */
    val requests = mutableListOf<String>()

    /** Files that answer with this length and no content. */
    val declaredLengths = mutableMapOf<String, Long>()

    private val web = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/") { exchange ->
            val path = exchange.requestURI.path.removePrefix(prefix = "/")
            requests += path
            val declared = declaredLengths[path]
            val file = published.resolve(path)
            when {
                declared != null -> {
                    exchange.sendResponseHeaders(OK, declared)
                    exchange.responseBody.flush()
                }
                !file.isFile -> exchange.sendResponseHeaders(NOT_FOUND, NO_BODY)
                else -> {
                    exchange.sendResponseHeaders(OK, file.length())
                    exchange.responseBody.write(file.readBytes())
                }
            }
            exchange.close()
        }
        start()
    }

    fun locationOf(version: String): String = "http://127.0.0.1:${web.address.port}/$version/manifest.json"

    /** Publishes a catalog with one component in each of [parts]. A part's component is named from its value. */
    fun publish(version: String, vararg parts: Pair<String, String>): CatalogBundleFiles {
        val catalog = Catalog(
            version = CatalogVersion(value = version),
            parts = parts.map { [name, component] ->
                CatalogPart(
                    name = PartName(value = name),
                    choices = emptyList(),
                    components = listOf(ComponentDescriptor(name = component, parameters = emptyList())),
                )
            },
        )
        return CatalogBundleWriter.write(catalog = catalog).also { files -> write(version = version, files = files) }
    }

    fun write(version: String, files: CatalogBundleFiles) {
        val folder = published.resolve(version)
        folder.deleteRecursively()
        folder.mkdirs()
        folder.resolve("manifest.json").writeBytes(files.manifest)
        files.parts.forEach { [name, bytes] -> folder.resolve(name).writeBytes(bytes) }
    }

    fun sync(
        vararg versions: String,
        update: Boolean = false,
        sizeCap: SizeCap = SizeCap.DEFAULT,
        allowCleartext: Boolean = true,
    ) {
        sync(
            held = versions.map { HeldCatalog(version = it, location = locationOf(version = it)) },
            update = update,
            sizeCap = sizeCap,
            allowCleartext = allowCleartext,
        )
    }

    fun sync(
        held: List<HeldCatalog>,
        update: Boolean = false,
        sizeCap: SizeCap = SizeCap.DEFAULT,
        allowCleartext: Boolean = true,
    ) {
        CatalogSync(
            fetcher = LocationFetcher(baseFolder = server, allowCleartext = allowCleartext),
            savedRoot = savedRoot,
            lockFile = lockFile,
            report = { message -> reports += message },
            sizeCap = sizeCap,
        ).run(held = held, update = update)
    }

    fun savedFiles(version: String): Map<String, List<Byte>> = filesOf(folder = savedRoot.resolve(version))

    fun publishedFiles(version: String): Map<String, List<Byte>> = filesOf(folder = published.resolve(version))

    private fun filesOf(folder: File): Map<String, List<Byte>> = folder.walkTopDown()
        .filter { it.isFile }
        .associate { it.relativeTo(folder).invariantSeparatorsPath to it.readBytes().toList() }

    override fun close() {
        web.stop(0)
    }
}
