package dev.tonholo.ssrcompose.producer.internal.font

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.LoadedFont
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.core.font.FontBundleException
import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.core.font.FontBundleReader
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.font.FontBundleWriter
import dev.tonholo.ssrcompose.core.font.FontEntry
import dev.tonholo.ssrcompose.core.font.FontVersionsIndex
import dev.tonholo.ssrcompose.producer.internal.runtime.TextEngineRuntime
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextMark
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextScene
import dev.tonholo.ssrcompose.producer.internal.text.ServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.FakeLoadingTextEngine
import dev.tonholo.ssrcompose.producer.testing.fakeServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.linearCurve
import dev.tonholo.ssrcompose.producer.testing.sha256Hex
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextRequest
import java.io.File
import java.io.IOException
import java.net.URLClassLoader
import java.nio.file.Files
import java.util.Locale
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

private const val FAMILY = "brand"
private const val WEIGHT = 400
private const val BOLD = 700
private const val SAMPLE_TEXT = "The quick brown fox jumps over the lazy dog 0123456789"
private const val HEADER_SIZE = 12
private const val TABLE_RECORD_SIZE = 16
private const val FILE = "brand/400-normal.ttf"
private const val REBUILD = "Run ssrFontResources again and rebuild the server."
private const val REPLACE_FONT =
    "Replace this font in the app, publish it under a new font version and hold that version on the server."
private const val BRAND_IN_VERSION_1 = "font version 1, family $FAMILY, file $FILE"

class HeldFontsLoaderTest {
    @TempDir
    lateinit var root: File

    @Test
    fun `given no index, when loaded, then it succeeds`() {
        // Arrange
        val server = root.resolve("server").apply { mkdirs() }

        // Act
        load(server)

        // Assert
    }

    @Test
    fun `given an index that is not valid, when loaded, then it fails naming the index`() {
        // Arrange
        val server = root.resolve("server")
        write(server = server, path = FontVersionsIndex.PATH, bytes = "{}".encodeToByteArray())

        // Act
        val failure = assertFailsWith<IllegalStateException> { load(server) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = FontVersionsIndex.PATH)
        assertIs<FontBundleException>(value = failure.cause)
        assertEndsWithAction(failure = failure, action = REBUILD)
    }

    @Test
    fun `given two indexes on the class path, when loaded, then it fails naming both`() {
        // Arrange
        val first = root.resolve("first")
        val second = root.resolve("second")
        writeIndex(server = first)
        writeIndex(server = second)

        // Act
        val failure = assertFailsWith<IllegalStateException> { load(first, second) }

        // Assert
        val message = requireNotNull(failure.message)
        assertContains(charSequence = message, other = first.toURI().toURL().toString())
        assertContains(charSequence = message, other = second.toURI().toURL().toString())
        assertEndsWithAction(failure = failure, action = "Keep only one of them.")
    }

    @Test
    fun `given a parent and a child loader over one jar, when loaded, then it succeeds`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server)
        val jar = jarOf(folder = server)

        // Act
        loadParentAndChild(parent = jar, child = jar)

        // Assert
    }

    @Test
    fun `given a child loader that reaches the parent's jar through a link, when loaded, then it succeeds`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server)
        val jar = jarOf(folder = server)
        val link = Files.createSymbolicLink(root.resolve("link.jar").toPath(), jar.toPath()).toFile()

        // Act
        loadParentAndChild(parent = jar, child = link)

        // Assert
    }

    @Test
    fun `given one folder reached directly and through a link, when loaded, then it succeeds`() {
        // Arrange
        val server = root.resolve("a server")
        writeIndex(server = server)
        val link = Files.createSymbolicLink(root.resolve("link").toPath(), server.toPath()).toFile()

        // Act
        load(server, link)

        // Assert
    }

    @Test
    fun `given a child loader with a copy of the parent's jar, when loaded, then it fails naming both`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server)
        val jar = jarOf(folder = server)
        val copy = jar.copyTo(target = root.resolve("copy.jar"))

        // Act
        val failure = assertFailsWith<IllegalStateException> { loadParentAndChild(parent = jar, child = copy) }

        // Assert
        val message = requireNotNull(failure.message)
        assertContains(charSequence = message, other = jar.toURI().toURL().toString())
        assertContains(charSequence = message, other = copy.toURI().toURL().toString())
    }

    @Test
    fun `given an indexed version with no folder, when loaded, then it fails naming the version`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "7")

        // Act
        val failure = assertFailsWith<IllegalStateException> { load(server) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "font version 7, file fonts.json")
        assertEndsWithAction(failure = failure, action = REBUILD)
    }

    @Test
    fun `given a fonts json of an unknown format, when loaded, then it fails naming the version`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "3")
        val manifest = manifestBytes(version = "3").decodeToString().replace("\"format\": 1", "\"format\": 2")
        write(server = server, path = manifestPath(version = "3"), bytes = manifest.encodeToByteArray())

        // Act
        val failure = assertFailsWith<IllegalStateException> { load(server) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "font version 3, file fonts.json")
        assertIs<FontBundleException>(value = failure.cause)
    }

    @Test
    fun `given a folder holding another version's fonts json, when loaded, then it fails naming the folder`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        write(server = server, path = manifestPath(version = "1"), bytes = manifestBytes(version = "2"))

        // Act
        val failure = assertFailsWith<IllegalStateException> { load(server) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "font version 1, file fonts.json")
        assertNamesLocation(failure = failure, file = server.resolve(manifestPath(version = "1")))
        assertEndsWithAction(failure = failure, action = REBUILD)
    }

    @Test
    fun `given a listed font that is missing, when loaded, then it fails naming version, family and file`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = roboto())
        server.resolve(fontPath(version = "1")).delete()

        // Act
        val failure = assertFailsWith<IllegalStateException> { load(server) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = BRAND_IN_VERSION_1)
        assertEndsWithAction(failure = failure, action = REBUILD)
    }

    @Test
    fun `given a whole bundle with no index earlier, when the indexed one lacks a font, then it fails naming it`() {
        // Arrange
        val earlier = root.resolve("earlier")
        val server = root.resolve("server")
        writeBundle(server = earlier, version = "1", font = roboto())
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = roboto())
        server.resolve(fontPath(version = "1")).delete()

        // Act
        val failure = assertFailsWith<IllegalStateException> { load(earlier, server) }

        // Assert
        val message = requireNotNull(failure.message)
        assertContains(charSequence = message, other = BRAND_IN_VERSION_1)
        assertContains(charSequence = message, other = "missing from ${server.toURI().toString().removeSuffix("/")}.")
    }

    @Test
    fun `given a broken fonts json with no index earlier, when the indexed bundle is whole, then it succeeds`() {
        // Arrange
        val earlier = root.resolve("earlier")
        val server = root.resolve("server")
        write(server = earlier, path = manifestPath(version = "1"), bytes = "{}".encodeToByteArray())
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = roboto())

        // Act
        load(earlier, server)

        // Assert
    }

    @Test
    fun `given a family named café in a folder, when loaded, then it succeeds`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = roboto(), family = "café")

        // Act
        load(server)

        // Assert
    }

    @Test
    fun `given a family named café in a jar, when loaded, then it succeeds`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = roboto(), family = "café")
        val jar = jarOf(folder = server)

        // Act
        load(jar)

        // Assert
    }

    @Test
    fun `given a font replaced by another real font, when loaded, then it fails naming it`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = roboto())
        write(server = server, path = fontPath(version = "1"), bytes = openSans())

        // Act
        val failure = assertFailsWith<IllegalStateException> { load(server) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = BRAND_IN_VERSION_1)
        assertNamesLocation(failure = failure, file = server.resolve(fontPath(version = "1")))
        assertEndsWithAction(failure = failure, action = REBUILD)
    }

    @Test
    fun `given bytes that are not a font with their fingerprint, when loaded, then it fails naming the file`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = fontWithNoTables())

        // Act
        val failure = assertFailsWith<IllegalStateException> { load(server) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = BRAND_IN_VERSION_1)
        assertNamesLocation(failure = failure, file = server.resolve(fontPath(version = "1")))
        assertEndsWithAction(failure = failure, action = REPLACE_FONT)
    }

    @Test
    fun `given a packaged variable font, when loaded, then it fails naming version, family and file`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = variableFont())

        // Act
        val failure = assertFailsWith<IllegalStateException> { load(server) }

        // Assert
        val message = requireNotNull(failure.message)
        assertContains(charSequence = message, other = BRAND_IN_VERSION_1)
        assertContains(charSequence = message, other = "variable font")
        assertFalse(actual = ".." in message, message = message)
        assertNamesLocation(failure = failure, file = server.resolve(fontPath(version = "1")))
        assertIs<FontBundleException>(value = failure.cause)
        assertEndsWithAction(failure = failure, action = REPLACE_FONT)
    }

    @Test
    fun `given two valid versions in a jar with the same file name, when loaded, then it succeeds`() {
        // Arrange
        val server = twoVersions()
        val jar = jarOf(folder = server)

        // Act
        load(jar)

        // Assert
    }

    @Test
    fun `given two versions where only the second is damaged, when loaded, then it fails naming the second`() {
        // Arrange
        val server = twoVersions()
        write(server = server, path = fontPath(version = "2"), bytes = "damaged".encodeToByteArray())

        // Act
        val failure = assertFailsWith<IllegalStateException> { load(server) }

        // Assert
        assertContains(
            charSequence = requireNotNull(failure.message),
            other = "font version 2, family $FAMILY, file $FILE",
        )
    }

    @Test
    fun `given a font that fails to be read, when loaded, then it fails naming the file and keeps the cause`() {
        // Arrange
        val unreadable = IOException("Disk error")
        val resources = fakeBundle(font = FakeFontResource { throw unreadable })

        // Act
        val failure = assertFailsWith<IllegalStateException> { loader(resources = resources).load() }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = BRAND_IN_VERSION_1)
        assertSame(expected = unreadable, actual = failure.cause)
    }

    @Test
    fun `given a class path that cannot be searched, when loaded, then it fails with that cause`() {
        // Arrange
        val unreadable = IOException("Broken jar")
        val resources = FakeFontResources().apply { lookupFailure = unreadable }

        // Act
        val failure = assertFailsWith<IllegalStateException> { loader(resources = resources).load() }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = FontVersionsIndex.PATH)
        assertSame(expected = unreadable, actual = failure.cause)
    }

    @Test
    fun `given a font that reports more than 16 MiB, when loaded, then no byte of it is read`() {
        // Arrange
        val font = FakeFontResource(reportedSizeBytes = FontBundleReader.FONT_FILE_SIZE_CAP + 1) { ByteArray(size = 0) }
        val resources = fakeBundle(font = font)

        // Act
        val failure = assertFailsWith<IllegalStateException> { loader(resources = resources).load() }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = BRAND_IN_VERSION_1)
        assertEquals(expected = 0, actual = font.askedBytes)
    }

    @Test
    fun `given a font of unknown size that never ends, when loaded, then at most 16 MiB and one byte is asked for`() {
        // Arrange
        val mostBytes = FontBundleReader.FONT_FILE_SIZE_CAP + 1
        val font = FakeFontResource { limit -> ByteArray(size = minOf(limit.toLong(), mostBytes + 1).toInt()) }
        val resources = fakeBundle(font = font)

        // Act
        val failure = assertFailsWith<IllegalStateException> { loader(resources = resources).load() }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "larger than")
        assertEquals(expected = mostBytes, actual = font.askedBytes)
    }

    @Test
    fun `given a font of exactly 16 MiB that is readable, when loaded, then it succeeds`() {
        // Arrange
        val bytes = fontWithNoTables().copyOf(newSize = FontBundleReader.FONT_FILE_SIZE_CAP.toInt())
        val font = FakeFontResource(reportedSizeBytes = bytes.size.toLong()) { bytes }
        val resources = fakeBundle(font = font, fontBytes = bytes)

        // Act
        HeldFontsLoader(engine = FakeLoadingTextEngine(), resources = resources, isReadableFont = { true }).load()

        // Assert
    }

    @Test
    fun `given a font check that fails with an error, when loaded, then that error escapes`() {
        // Arrange
        val error = AssertionError("Broken native library")
        val resources = fakeBundle(font = FakeFontResource { roboto() })
        val bundles = HeldFontsLoader(
            engine = FakeLoadingTextEngine(),
            resources = resources,
            isReadableFont = { throw error },
        )

        // Act
        val failure = assertFailsWith<AssertionError> { bundles.load() }

        // Assert
        assertSame(expected = error, actual = failure)
    }

    @Test
    fun `given an index that reports more than 1 MiB, when loaded, then no byte of it is read`() {
        // Arrange
        val index = oversizedJson()
        val resources = FakeFontResources().apply { put(path = FontVersionsIndex.PATH, resource = index) }

        // Act
        val failure = assertFailsWith<IllegalStateException> { loader(resources = resources).load() }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "larger than")
        assertEquals(expected = 0, actual = index.askedBytes)
    }

    @Test
    fun `given a fonts json that reports more than 1 MiB, when loaded, then no byte of it is read`() {
        // Arrange
        val manifest = oversizedJson()
        val resources = fakeBundle(font = FakeFontResource { roboto() })
        resources.put(path = manifestPath(version = "1"), resource = manifest)

        // Act
        val failure = assertFailsWith<IllegalStateException> { loader(resources = resources).load() }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "font version 1, file fonts.json")
        assertEquals(expected = 0, actual = manifest.askedBytes)
    }

    @Test
    fun `given a bundle with two weights, when loaded, then each face measures with its own file`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeFamily(server = server, face(bytes = roboto()), face(bytes = openSans(), weight = BOLD))
        val runtime = TextEngineRuntime()
        val engine = runtime.engine()

        // Act
        val held = load(server, engine = engine)

        // Assert
        val layout = runtime.textLayout().withFonts(fonts = held.engineFonts)
        val family = brandOf(held = held)
        val requests = listOf(FontWeight.Normal, FontWeight.Bold).map { weight ->
            requireNotNull(layout.requestFor(family = family, weight = weight))
        }
        val expected = listOf(roboto(), openSans()).zip(requests) { bytes, request ->
            engine.measure(request = request.copy(font = engine.loadFont(bytes = bytes))).lineRightsPx
        }
        assertNotEquals(illegal = expected.first(), actual = expected.last())
        assertEquals(expected = expected, actual = requests.map { layout.measure(request = it).lineRightsPx })
    }

    @Test
    fun `given two versions that share one file, when loaded, then the engine loads it once`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1", "2")
        writeBundle(server = server, version = "1", font = roboto())
        writeBundle(server = server, version = "2", font = roboto())
        val engine = FakeLoadingTextEngine()

        // Act
        load(server, engine = engine)

        // Assert
        assertEquals(expected = 1, actual = engine.loadedFiles.size)
    }

    @Test
    fun `given a file Skia reads and the engine refuses, when loaded, then it fails naming version, family and file`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = roboto())
        val engine = FakeLoadingTextEngine(refuses = { true })

        // Act
        val failure = assertFailsWith<IllegalStateException> { load(server, engine = engine) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = BRAND_IN_VERSION_1)
        assertNamesLocation(failure = failure, file = server.resolve(fontPath(version = "1")))
        assertEndsWithAction(failure = failure, action = REPLACE_FONT)
        assertIs<IllegalArgumentException>(value = failure.cause)
    }

    @Test
    fun `given a loaded packaged bundle, when no text uses Compose's resolver, then its file is opened once`() {
        // Arrange
        val font = FakeFontResource { roboto() }
        val resources = fakeBundle(font = font)

        // Act
        val held = loader(resources = resources).load()
        val layout = fakeServerTextLayout().withFonts(fonts = held.engineFonts)
        val request = layout.requestFor(family = brandOf(held = held), weight = FontWeight.Normal)

        // Assert
        assertNotNull(actual = request)
        assertEquals(expected = 1, actual = font.opens)
    }

    @Test
    fun `given a held family, when a face is read later, then it gives the bytes of its own file`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeFamily(server = server, face(bytes = roboto()), face(bytes = openSans(), weight = BOLD))
        val held = load(server)

        // Act
        val actual = facesOf(family = brandOf(held = held)).map { sha256Hex(data = it.data) }

        // Assert
        assertEquals(expected = listOf(roboto(), openSans()).map { sha256Hex(data = it) }, actual = actual)
    }

    @Test
    fun `given two entries of one family, when loaded, then the family keeps the order of fonts json`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeFamily(
            server = server,
            face(bytes = roboto()),
            face(bytes = openSans(), italic = true),
            face(bytes = roboto(), weight = BOLD),
        )

        // Act
        val held = load(server)

        // Assert
        val expected = listOf(
            FontWeight.Normal to FontStyle.Normal,
            FontWeight.Normal to FontStyle.Italic,
            FontWeight.Bold to FontStyle.Normal,
        )
        assertEquals(expected = expected, actual = facesOf(family = brandOf(held = held)).map { it.weight to it.style })
    }

    @Test
    fun `given a font that grew past 16 MiB after the start, when read later, then it fails naming it`() {
        // Arrange
        var bytes = roboto()
        val resources = fakeBundle(font = FakeFontResource { bytes })
        val held = loader(resources = resources).load()
        val face = facesOf(family = brandOf(held = held)).single()
        bytes = ByteArray(size = FontBundleReader.FONT_FILE_SIZE_CAP.toInt() + 1)

        // Act
        val failure = assertFailsWith<IllegalStateException> { face.data }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = BRAND_IN_VERSION_1)
    }

    private fun load(server: File, engine: TextEngine = FakeLoadingTextEngine()): HeldFonts =
        URLClassLoader(arrayOf(server.toURI().toURL()), null).use { classLoader ->
            val resources = ClassLoaderFontResources(classLoader = classLoader)
            loader(resources = resources, engine = engine).load()
        }

    private fun brandOf(held: HeldFonts): FontFamily {
        val families = requireNotNull(held.familiesOf(version = FontBundleVersion(value = "1")))
        return families.getValue(FAMILY)
    }

    private fun facesOf(family: FontFamily): List<LoadedFont> =
        assertIs<FontListFontFamily>(value = family).fonts.map { assertIs<LoadedFont>(value = it) }

    private fun ServerTextLayout.requestFor(family: FontFamily, weight: FontWeight): TextRequest? = requestFor(
        text = SAMPLE_TEXT,
        mark = ScaledTextMark(
            style = TextStyle(fontFamily = family, fontWeight = weight),
            maxLines = 1,
            overflow = TextOverflow.Clip,
            softWrap = false,
        ),
        scene = ScaledTextScene(curve = linearCurve(scale = 1f), fontScale = 1f, locale = Locale.US),
        density = 1f,
        layoutDirection = LayoutDirection.Ltr,
        constraints = Constraints(),
    )

    private fun face(bytes: ByteArray, weight: Int = WEIGHT, italic: Boolean = false): Pair<FontEntry, ByteArray> {
        val file = FontEntry.fileNameOf(family = FAMILY, weight = weight, italic = italic, extension = "ttf")
        val fingerprint = Fingerprint.of(bytes = bytes)
        val entry =
            FontEntry(family = FAMILY, weight = weight, italic = italic, file = file, fingerprint = fingerprint)
        return entry to bytes
    }

    private fun writeFamily(server: File, vararg faces: Pair<FontEntry, ByteArray>) {
        val manifest = manifestBytes(version = "1", fonts = faces.map { it.first })
        write(server = server, path = manifestPath(version = "1"), bytes = manifest)
        faces.forEach { (entry, bytes) ->
            write(server = server, path = fontPath(version = "1", file = entry.file), bytes = bytes)
        }
    }

    private fun loader(resources: FontResources, engine: TextEngine = FakeLoadingTextEngine()): HeldFontsLoader =
        HeldFontsLoader(engine = engine, resources = resources)

    private fun write(server: File, path: String, bytes: ByteArray) {
        val file = server.resolve(path)
        file.parentFile.mkdirs()
        file.writeBytes(bytes)
    }

    private fun writeIndex(server: File, vararg versions: String) {
        val index = FontVersionsIndex.write(versions = versions.map { FontBundleVersion(value = it) })
        write(server = server, path = FontVersionsIndex.PATH, bytes = index)
    }

    private fun manifestBytes(version: String, fonts: List<FontEntry> = emptyList()): ByteArray {
        val manifest = FontBundleManifest.sortedOf(version = FontBundleVersion(value = version), fonts = fonts)
        return FontBundleWriter.write(manifest = manifest)
    }

    private fun manifestPath(version: String): String =
        "${FontVersionsIndex.FOLDER}/$version/${FontBundleManifest.FILE_NAME}"

    private fun writeBundle(server: File, version: String, font: ByteArray, family: String = FAMILY) {
        val entry = entryOf(font = font, family = family)
        val manifest = manifestBytes(version = version, fonts = listOf(entry))
        write(server = server, path = manifestPath(version = version), bytes = manifest)
        write(server = server, path = fontPath(version = version, file = entry.file), bytes = font)
    }

    private fun entryOf(font: ByteArray, family: String = FAMILY): FontEntry = FontEntry(
        family = family,
        weight = WEIGHT,
        italic = false,
        file = FontEntry.fileNameOf(family = family, weight = WEIGHT, italic = false, extension = "ttf"),
        fingerprint = Fingerprint.of(bytes = font),
    )

    private fun fontPath(version: String, file: String = FILE): String =
        "${FontVersionsIndex.FOLDER}/$version/$file"

    private fun fontWithNoTables(): ByteArray = byteArrayOf(0, 1, 0, 0).copyOf(newSize = HEADER_SIZE)

    private fun variableFont(): ByteArray {
        val header = byteArrayOf(0, 1, 0, 0, 0, 1).copyOf(newSize = HEADER_SIZE)
        return header + "fvar".encodeToByteArray().copyOf(newSize = TABLE_RECORD_SIZE)
    }

    private fun roboto(): ByteArray = fontResource(name = "fonts/ttf/Roboto/Roboto-Regular.ttf")

    private fun openSans(): ByteArray = fontResource(name = "fonts/ttf/OpenSans/OpenSans-Regular.ttf")

    private fun fontResource(name: String): ByteArray {
        val stream = checkNotNull(javaClass.classLoader.getResourceAsStream(name)) { "Missing test font $name" }
        return stream.use { it.readBytes() }
    }

    private fun twoVersions(): File {
        val server = root.resolve("server")
        writeIndex(server = server, "1", "2")
        writeBundle(server = server, version = "1", font = roboto())
        writeBundle(server = server, version = "2", font = openSans())
        return server
    }

    private fun fakeBundle(font: FakeFontResource, fontBytes: ByteArray = roboto()): FakeFontResources {
        val resources = FakeFontResources()
        val index = FontVersionsIndex.write(versions = listOf(FontBundleVersion(value = "1")))
        val manifest = manifestBytes(version = "1", fonts = listOf(entryOf(font = fontBytes)))
        resources.put(path = FontVersionsIndex.PATH, resource = FakeFontResource { index })
        resources.put(path = manifestPath(version = "1"), resource = FakeFontResource { manifest })
        resources.put(path = fontPath(version = "1"), resource = font)
        return resources
    }

    private fun oversizedJson(): FakeFontResource =
        FakeFontResource(reportedSizeBytes = FontBundleReader.MANIFEST_SIZE_CAP + 1L) { ByteArray(size = 0) }

    private fun load(vararg classPath: File) {
        val urls = classPath.map { it.toURI().toURL() }.toTypedArray()
        URLClassLoader(urls, null).use { loader ->
            loader(resources = ClassLoaderFontResources(classLoader = loader)).load()
        }
    }

    private fun jarOf(folder: File): File {
        val jar = root.resolve("server.jar")
        JarOutputStream(jar.outputStream()).use { output ->
            folder.walkTopDown().filter { it.isFile }.forEach { file ->
                output.putNextEntry(JarEntry(file.relativeTo(base = folder).invariantSeparatorsPath))
                output.write(file.readBytes())
                output.closeEntry()
            }
        }
        return jar
    }

    private fun loadParentAndChild(parent: File, child: File) {
        URLClassLoader(arrayOf(parent.toURI().toURL()), null).use { parentLoader ->
            URLClassLoader(arrayOf(child.toURI().toURL()), parentLoader).use { childLoader ->
                loader(resources = ClassLoaderFontResources(classLoader = childLoader)).load()
            }
        }
    }

    private fun assertEndsWithAction(failure: IllegalStateException, action: String) {
        val message = requireNotNull(failure.message)
        assertTrue(actual = message.endsWith(suffix = action), message = message)
    }

    private fun assertNamesLocation(failure: IllegalStateException, file: File) {
        val message = requireNotNull(failure.message)
        assertContains(charSequence = message, other = file.toURI().toURL().toString())
    }
}
