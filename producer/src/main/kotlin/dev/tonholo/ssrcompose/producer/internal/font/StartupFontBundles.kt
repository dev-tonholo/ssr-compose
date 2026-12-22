package dev.tonholo.ssrcompose.producer.internal.font

import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.core.font.FontBundleException
import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.core.font.FontBundleReader
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.font.FontEntry
import dev.tonholo.ssrcompose.core.font.FontVersionsIndex
import java.io.IOException
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr

private const val MANIFEST_CAP = FontBundleReader.MANIFEST_SIZE_CAP.toLong()
private const val REBUILD_ACTION = "Run ssrFontResources again and rebuild the server."
private const val REPLACE_FONT_ACTION =
    "Replace this font in the app, publish it under a new font version and hold that version on the server."

/** Checks the font bundles the build packed into the server's resources. */
internal class StartupFontBundles(
    private val resources: FontResources = ClassLoaderFontResources(),
    private val isReadableFont: (ByteArray) -> Boolean = ::isReadableBySkia,
) {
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
        FontVersionsIndex.read(bytes = index.readBytes(sizeCap = MANIFEST_CAP))
    }

    private fun checkVersion(version: FontBundleVersion, root: String) {
        val subject = "font version ${version.value}, file ${FontBundleManifest.FILE_NAME}"
        val path = "${FontVersionsIndex.FOLDER}/${version.value}/${FontBundleManifest.FILE_NAME}"
        val resource = find(path = path, root = root, subject = subject)
        val found = "$subject at ${resource.location}"
        val manifest = failingAs(subject = found) {
            FontBundleReader.read(bytes = resource.readBytes(sizeCap = MANIFEST_CAP))
        }
        check(manifest.version == version) {
            broken(problem = "$found is for font version ${manifest.version.value}")
        }
        manifest.fonts.forEach { entry -> checkFont(version = version, entry = entry, root = root) }
    }

    private fun checkFont(version: FontBundleVersion, entry: FontEntry, root: String) {
        val subject = "font version ${version.value}, family ${entry.family}, file ${entry.file}"
        val path = "${FontVersionsIndex.FOLDER}/${version.value}/${entry.file}"
        val resource = find(path = path, root = root, subject = subject)
        val found = "$subject at ${resource.location}"
        val bytes = failingAs(subject = found) {
            resource.readBytes(sizeCap = FontBundleReader.FONT_FILE_SIZE_CAP)
        }
        check(Fingerprint.of(bytes = bytes) == entry.fingerprint) {
            broken(problem = "$found does not match its fingerprint")
        }
        check(isReadableFont(bytes)) {
            broken(problem = "$found cannot be read as a font", action = REPLACE_FONT_ACTION)
        }
    }

    private fun find(path: String, root: String, subject: String): FontResource {
        val locations = failingAs(subject = subject) { resources.locationsOf(path = path) }
        return checkNotNull(locations.firstOrNull { it.root == root }) {
            broken(problem = "$subject is missing from $root")
        }
    }

    private fun FontResource.readBytes(sizeCap: Long): ByteArray = open().use { opened ->
        opened.reportedSizeBytes?.let { reported -> requireWithin(sizeBytes = reported, sizeCap = sizeCap) }
        opened.readAtMost(limit = Math.toIntExact(sizeCap + 1))
            .also { bytes -> requireWithin(sizeBytes = bytes.size.toLong(), sizeCap = sizeCap) }
    }

    private fun requireWithin(sizeBytes: Long, sizeCap: Long) {
        if (sizeBytes > sizeCap) {
            throw FontBundleException(message = "It is larger than $sizeCap bytes")
        }
    }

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

private fun isReadableBySkia(bytes: ByteArray): Boolean = Data.makeFromBytes(bytes = bytes).use { data ->
    FontMgr.default.makeFromData(data = data)?.use { true } == true
}

private fun broken(problem: String, action: String = REBUILD_ACTION): String = "Broken font bundle: $problem. $action"
