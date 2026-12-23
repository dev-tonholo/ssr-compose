package dev.tonholo.ssrcompose.producer.internal.font

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.core.font.FontBundleException
import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.core.font.FontBundleReader
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.font.FontEntry
import dev.tonholo.ssrcompose.core.font.FontVersionsIndex
import dev.tonholo.ssrcompose.producer.internal.text.EngineFonts
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr

private const val MANIFEST_CAP = FontBundleReader.MANIFEST_SIZE_CAP.toLong()
private const val REPLACE_FONT_ACTION =
    "Replace this font in the app, publish it under a new font version and hold that version on the server."

/**
 * Checks the font bundles the build packed into the server's resources and loads each distinct file into [engine],
 * where [builtInFonts] are loaded already.
 */
internal class HeldFontsLoader(
    private val engine: TextEngine,
    private val resources: FontResources = ClassLoaderFontResources(),
    private val builtInFonts: EngineFonts = EngineFonts.empty(),
    private val isReadableFont: (ByteArray) -> Boolean = ::isReadableBySkia,
) {
    fun load(): HeldFonts {
        val index = singleIndex() ?: return HeldFonts.Empty
        val engineFonts = mutableMapOf<String, TextFont>()
        val families = readVersions(index = index).associateWith { version ->
            loadVersion(version = version, root = index.root, engineFonts = engineFonts)
        }
        return HeldFonts(familiesByVersion = families, engineFonts = engineFonts)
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
        FontVersionsIndex.read(bytes = index.readAtMost(sizeCap = MANIFEST_CAP))
    }

    private fun loadVersion(
        version: FontBundleVersion,
        root: String,
        engineFonts: MutableMap<String, TextFont>,
    ): Map<String, FontFamily> {
        val subject = "font version ${version.value}, file ${FontBundleManifest.FILE_NAME}"
        val path = "${FontVersionsIndex.FOLDER}/${version.value}/${FontBundleManifest.FILE_NAME}"
        val resource = find(path = path, root = root, subject = subject)
        val found = "$subject at ${resource.location}"
        val manifest = failingAs(subject = found) {
            FontBundleReader.read(bytes = resource.readAtMost(sizeCap = MANIFEST_CAP))
        }
        check(manifest.version == version) {
            broken(problem = "$found is for font version ${manifest.version.value}")
        }
        return manifest.fonts.groupBy { it.family }.mapValues { (_, entries) ->
            FontFamily(
                entries.map { entry ->
                    loadFont(version = version, entry = entry, root = root, engineFonts = engineFonts)
                },
            )
        }
    }

    private fun loadFont(
        version: FontBundleVersion,
        entry: FontEntry,
        root: String,
        engineFonts: MutableMap<String, TextFont>,
    ): Font {
        val subject = "font version ${version.value}, family ${entry.family}, file ${entry.file}"
        val path = "${FontVersionsIndex.FOLDER}/${version.value}/${entry.file}"
        val resource = find(path = path, root = root, subject = subject)
        val found = "$subject at ${resource.location}"
        val bytes = resource.readFontBytes(subject = found)
        check(Fingerprint.of(bytes = bytes) == entry.fingerprint) {
            broken(problem = "$found does not match its fingerprint")
        }
        val file = FontFile(bytes = bytes, name = found) { problem ->
            broken(problem = problem, action = REPLACE_FONT_ACTION)
        }
        loadChecked(file = file, fingerprint = entry.fingerprint, engineFonts = engineFonts)
        return entry.toFont(getData = readerOf(resource = resource, subject = found))
    }

    private fun loadChecked(file: FontFile, fingerprint: String, engineFonts: MutableMap<String, TextFont>) {
        try {
            FontBundleReader.requireStaticFont(bytes = file.bytes)
        } catch (cause: FontBundleException) {
            val problem = "${file.name} cannot be used. ${cause.message?.removeSuffix(".")}"
            throw IllegalStateException(file.refusal(problem), cause)
        }
        check(isReadableFont(file.bytes)) {
            file.refusal("${file.name} cannot be read as a font")
        }
        val identity = fontIdentity(fingerprint = fingerprint)
        engineFonts.getOrPut(key = identity) {
            builtInFonts.fontOf(identity = identity) ?: loadIntoEngine(file = file)
        }
    }

    private fun loadIntoEngine(file: FontFile): TextFont = try {
        engine.loadFont(bytes = file.bytes)
    } catch (cause: IllegalArgumentException) {
        val problem = "${file.name} cannot be loaded into the text engine"
        throw IllegalStateException(file.refusal(problem), cause)
    }

    private fun readerOf(resource: FontResource, subject: String): () -> ByteArray =
        { resource.readFontBytes(subject = subject) }

    private fun FontResource.readFontBytes(subject: String): ByteArray =
        failingAs(subject = subject) { readAtMost(sizeCap = FontBundleReader.FONT_FILE_SIZE_CAP) }

    private fun find(path: String, root: String, subject: String): FontResource {
        val locations = failingAs(subject = subject) { resources.locationsOf(path = path) }
        return checkNotNull(locations.firstOrNull { it.root == root }) {
            broken(problem = "$subject is missing from $root")
        }
    }
}

/** The content of one font file. A failure calls it [name] and takes its message from [refusal]. */
private class FontFile(val bytes: ByteArray, val name: String, val refusal: (problem: String) -> String)

private fun FontEntry.toFont(getData: () -> ByteArray): Font = fingerprintedFont(
    fingerprint = fingerprint,
    weight = FontWeight(weight = weight),
    style = if (italic) FontStyle.Italic else FontStyle.Normal,
    getData = getData,
)

private fun isReadableBySkia(bytes: ByteArray): Boolean = Data.makeFromBytes(bytes = bytes).use { data ->
    FontMgr.default.makeFromData(data = data)?.use { true } == true
}
