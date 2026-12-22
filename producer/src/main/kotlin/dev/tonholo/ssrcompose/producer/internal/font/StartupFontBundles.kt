package dev.tonholo.ssrcompose.producer.internal.font

import dev.tonholo.ssrcompose.core.font.FontBundleException
import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.core.font.FontBundleReader
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.font.FontVersionsIndex
import java.io.IOException

private const val REBUILD_ACTION = "Run ssrFontResources again and rebuild the server."

/** Checks the font bundles the build packed into the server's resources. */
internal class StartupFontBundles(private val resources: FontResources = ClassLoaderFontResources()) {
    fun check() {
        val index = singleIndex() ?: return
        readVersions(index = index).forEach { version -> checkVersion(version = version, root = index.root) }
    }

    private fun singleIndex(): FontResource? {
        val indexes = failingAs(subject = FontVersionsIndex.PATH) {
            resources.locationsOf(path = FontVersionsIndex.PATH).distinctBy { it.identity }
        }
        check(indexes.size <= 1) {
            "More than one font versions index is on the class path: " +
                indexes.joinToString { it.location } + ". Keep only one of them."
        }
        return indexes.singleOrNull()
    }

    private fun readVersions(index: FontResource): List<FontBundleVersion> = failingAs(subject = index.location) {
        FontVersionsIndex.read(bytes = index.readBytes())
    }

    private fun checkVersion(version: FontBundleVersion, root: String) {
        val subject = "font version ${version.value}, file ${FontBundleManifest.FILE_NAME}"
        val path = "${FontVersionsIndex.FOLDER}/${version.value}/${FontBundleManifest.FILE_NAME}"
        val resource = find(path = path, root = root, subject = subject)
        val found = "$subject at ${resource.location}"
        val manifest = failingAs(subject = found) { FontBundleReader.read(bytes = resource.readBytes()) }
        check(manifest.version == version) {
            broken(problem = "$found is for font version ${manifest.version.value}")
        }
    }

    private fun find(path: String, root: String, subject: String): FontResource {
        val locations = failingAs(subject = subject) { resources.locationsOf(path = path) }
        return checkNotNull(locations.firstOrNull { it.root == root }) {
            broken(problem = "$subject is missing from $root")
        }
    }

    private fun FontResource.readBytes(): ByteArray = open().use { it.readAtMost(limit = Int.MAX_VALUE) }

    private fun <T> failingAs(subject: String, block: () -> T): T = try {
        block()
    } catch (cause: FontBundleException) {
        throw brokenBundle(subject = subject, cause = cause)
    } catch (cause: IOException) {
        throw brokenBundle(subject = subject, cause = cause)
    }

    private fun brokenBundle(subject: String, cause: Exception): IllegalStateException =
        IllegalStateException(broken(problem = "$subject cannot be used. ${cause.message}"), cause)
}

private fun broken(problem: String): String = "Broken font bundle: $problem. $REBUILD_ACTION"
