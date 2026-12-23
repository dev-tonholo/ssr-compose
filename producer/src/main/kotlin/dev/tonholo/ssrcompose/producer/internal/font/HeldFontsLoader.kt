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

private const val MANIFEST_CAP = FontBundleReader.MANIFEST_SIZE_CAP.toLong()
private const val GIVE_OTHER_FONT_ACTION = "Give a static TTF or OTF font of at most 16 MiB."
private const val REPLACE_FONT_ACTION =
    "Replace this font in the app, publish it under a new font version and hold that version on the server."

/**
 * Checks the font bundles the build packed into the server's resources, or the fonts given by hand, and loads each
 * distinct file into [engine], where [builtInFonts] are loaded already.
 */
internal class HeldFontsLoader(
    engine: TextEngine,
    private val resources: FontResources = ClassLoaderFontResources(),
    builtInFonts: EngineFonts = EngineFonts.empty(),
    isReadableFont: (ByteArray) -> Boolean = ::isReadableBySkia,
) {
    private val checks = FontFileChecks(engine = engine, builtInFonts = builtInFonts, isReadableFont = isReadableFont)

    fun load(): HeldFonts {
        val index = singleIndex() ?: return HeldFonts.Empty
        val engineFonts = mutableMapOf<String, TextFont>()
        val families = readVersions(index = index).associateWith { version ->
            loadVersion(version = version, root = index.root, engineFonts = engineFonts)
        }
        return HeldFonts(familiesByVersion = families, engineFonts = engineFonts)
    }

    /** The [packaged] fonts and the [given] ones, whose versions [packaged] does not hold. */
    fun loadGiven(given: List<GivenFontVersion>, packaged: HeldFonts): HeldFonts {
        val engineFonts = packaged.engineFonts.toMutableMap()
        val families = given.associate { version ->
            version.manifest.version to loadGivenVersion(given = version, engineFonts = engineFonts)
        }
        return packaged.plus(families = families, engineFonts = engineFonts)
    }

    private fun loadGivenVersion(
        given: GivenFontVersion,
        engineFonts: MutableMap<String, TextFont>,
    ): Map<String, FontFamily> = given.files.groupBy { it.entry.family }.mapValues { (_, files) ->
        FontFamily(files.map { loadGivenFont(version = given.manifest.version, given = it, engineFonts = engineFonts) })
    }

    private fun loadGivenFont(
        version: FontBundleVersion,
        given: GivenFontFile,
        engineFonts: MutableMap<String, TextFont>,
    ): Font {
        val entry = given.entry
        val face = entry.file.substringBeforeLast(delimiter = ".")
        val name = "font version ${version.value}, family ${entry.family}, face $face"
        val file = FontFile(bytes = given.bytes, name = name) { problem ->
            "Unusable font given by hand: $problem. $GIVE_OTHER_FONT_ACTION"
        }
        try {
            FontBundleReader.requireFontFileSize(sizeBytes = given.bytes.size.toLong())
        } catch (cause: FontBundleException) {
            throw file.unusable(cause = cause)
        }
        checks.load(file = file, fingerprint = entry.fingerprint, engineFonts = engineFonts)
        return entry.toFont(getData = given::bytes)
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
        checks.load(file = file, fingerprint = entry.fingerprint, engineFonts = engineFonts)
        return entry.toFont(getData = readerOf(resource = resource, subject = found))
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

private fun FontEntry.toFont(getData: () -> ByteArray): Font = fingerprintedFont(
    fingerprint = fingerprint,
    weight = FontWeight(weight = weight),
    style = if (italic) FontStyle.Italic else FontStyle.Normal,
    getData = getData,
)
