package dev.tonholo.ssrcompose.producer.internal.font

import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.core.font.FontBundleException
import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.core.font.FontBundleReader
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.font.FontBundleWriter
import dev.tonholo.ssrcompose.core.font.FontEntry
import dev.tonholo.ssrcompose.core.font.FontVersionsIndex
import java.io.File
import java.io.IOException
import java.net.URLClassLoader
import java.nio.file.Files
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

private const val FAMILY = "brand"
private const val WEIGHT = 400
private const val FILE = "brand/400-normal.ttf"
private const val REBUILD = "Run ssrFontResources again and rebuild the server."
private const val REPLACE_FONT =
    "Replace this font in the app, publish it under a new font version and hold that version on the server."
private const val BRAND_IN_VERSION_1 = "font version 1, family $FAMILY, file $FILE"

class StartupFontBundlesTest {
    @TempDir
    lateinit var root: File

    @Test
    fun `given no index, when checked, then it succeeds`() {
        // Arrange
        val server = root.resolve("server").apply { mkdirs() }

        // Act
        check(server)

        // Assert
    }

    @Test
    fun `given an index that is not valid, when checked, then it fails naming the index`() {
        // Arrange
        val server = root.resolve("server")
        write(server = server, path = FontVersionsIndex.PATH, bytes = "{}".encodeToByteArray())

        // Act
        val failure = assertFailsWith<IllegalStateException> { check(server) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = FontVersionsIndex.PATH)
        assertIs<FontBundleException>(value = failure.cause)
        assertEndsWithAction(failure = failure, action = REBUILD)
    }

    @Test
    fun `given two indexes on the class path, when checked, then it fails naming both`() {
        // Arrange
        val first = root.resolve("first")
        val second = root.resolve("second")
        writeIndex(server = first)
        writeIndex(server = second)

        // Act
        val failure = assertFailsWith<IllegalStateException> { check(first, second) }

        // Assert
        val message = requireNotNull(failure.message)
        assertContains(charSequence = message, other = first.toURI().toURL().toString())
        assertContains(charSequence = message, other = second.toURI().toURL().toString())
        assertEndsWithAction(failure = failure, action = "Keep only one of them.")
    }

    @Test
    fun `given a parent and a child loader over one jar, when checked, then it succeeds`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server)
        val jar = jarOf(folder = server)

        // Act
        checkParentAndChild(parent = jar, child = jar)

        // Assert
    }

    @Test
    fun `given a child loader that reaches the parent's jar through a link, when checked, then it succeeds`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server)
        val jar = jarOf(folder = server)
        val link = Files.createSymbolicLink(root.resolve("link.jar").toPath(), jar.toPath()).toFile()

        // Act
        checkParentAndChild(parent = jar, child = link)

        // Assert
    }

    @Test
    fun `given one folder reached directly and through a link, when checked, then it succeeds`() {
        // Arrange
        val server = root.resolve("a server")
        writeIndex(server = server)
        val link = Files.createSymbolicLink(root.resolve("link").toPath(), server.toPath()).toFile()

        // Act
        check(server, link)

        // Assert
    }

    @Test
    fun `given a child loader with a copy of the parent's jar, when checked, then it fails naming both`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server)
        val jar = jarOf(folder = server)
        val copy = jar.copyTo(target = root.resolve("copy.jar"))

        // Act
        val failure = assertFailsWith<IllegalStateException> { checkParentAndChild(parent = jar, child = copy) }

        // Assert
        val message = requireNotNull(failure.message)
        assertContains(charSequence = message, other = jar.toURI().toURL().toString())
        assertContains(charSequence = message, other = copy.toURI().toURL().toString())
    }

    @Test
    fun `given an indexed version with no folder, when checked, then it fails naming the version`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "7")

        // Act
        val failure = assertFailsWith<IllegalStateException> { check(server) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "font version 7, file fonts.json")
        assertEndsWithAction(failure = failure, action = REBUILD)
    }

    @Test
    fun `given a fonts json of an unknown format, when checked, then it fails naming the version`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "3")
        val manifest = manifestBytes(version = "3").decodeToString().replace("\"format\": 1", "\"format\": 2")
        write(server = server, path = manifestPath(version = "3"), bytes = manifest.encodeToByteArray())

        // Act
        val failure = assertFailsWith<IllegalStateException> { check(server) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "font version 3, file fonts.json")
        assertIs<FontBundleException>(value = failure.cause)
    }

    @Test
    fun `given a folder holding another version's fonts json, when checked, then it fails naming the folder`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        write(server = server, path = manifestPath(version = "1"), bytes = manifestBytes(version = "2"))

        // Act
        val failure = assertFailsWith<IllegalStateException> { check(server) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "font version 1, file fonts.json")
        assertNamesLocation(failure = failure, file = server.resolve(manifestPath(version = "1")))
        assertEndsWithAction(failure = failure, action = REBUILD)
    }

    @Test
    fun `given a listed font that is missing, when checked, then it fails naming version, family and file`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = roboto())
        server.resolve(fontPath(version = "1")).delete()

        // Act
        val failure = assertFailsWith<IllegalStateException> { check(server) }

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
        val failure = assertFailsWith<IllegalStateException> { check(earlier, server) }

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
        check(earlier, server)

        // Assert
    }

    @Test
    fun `given a family named café in a folder, when checked, then it succeeds`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = roboto(), family = "café")

        // Act
        check(server)

        // Assert
    }

    @Test
    fun `given a family named café in a jar, when checked, then it succeeds`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = roboto(), family = "café")
        val jar = jarOf(folder = server)

        // Act
        check(jar)

        // Assert
    }

    @Test
    fun `given a font replaced by another real font, when checked, then it fails naming it`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = roboto())
        write(server = server, path = fontPath(version = "1"), bytes = openSans())

        // Act
        val failure = assertFailsWith<IllegalStateException> { check(server) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = BRAND_IN_VERSION_1)
        assertNamesLocation(failure = failure, file = server.resolve(fontPath(version = "1")))
        assertEndsWithAction(failure = failure, action = REBUILD)
    }

    @Test
    fun `given bytes that are not a font with their fingerprint, when checked, then it fails naming the file`() {
        // Arrange
        val server = root.resolve("server")
        writeIndex(server = server, "1")
        writeBundle(server = server, version = "1", font = "not a font".encodeToByteArray())

        // Act
        val failure = assertFailsWith<IllegalStateException> { check(server) }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = BRAND_IN_VERSION_1)
        assertNamesLocation(failure = failure, file = server.resolve(fontPath(version = "1")))
        assertEndsWithAction(failure = failure, action = REPLACE_FONT)
    }

    @Test
    fun `given two valid versions in a jar with the same file name, when checked, then it succeeds`() {
        // Arrange
        val server = twoVersions()
        val jar = jarOf(folder = server)

        // Act
        check(jar)

        // Assert
    }

    @Test
    fun `given two versions where only the second is damaged, when checked, then it fails naming the second`() {
        // Arrange
        val server = twoVersions()
        write(server = server, path = fontPath(version = "2"), bytes = "damaged".encodeToByteArray())

        // Act
        val failure = assertFailsWith<IllegalStateException> { check(server) }

        // Assert
        assertContains(
            charSequence = requireNotNull(failure.message),
            other = "font version 2, family $FAMILY, file $FILE",
        )
    }

    @Test
    fun `given a font that fails to be read, when checked, then it fails naming the file and keeps the cause`() {
        // Arrange
        val unreadable = IOException("Disk error")
        val resources = fakeBundle(font = FakeFontResource { throw unreadable })

        // Act
        val failure = assertFailsWith<IllegalStateException> { StartupFontBundles(resources = resources).check() }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = BRAND_IN_VERSION_1)
        assertSame(expected = unreadable, actual = failure.cause)
    }

    @Test
    fun `given a class path that cannot be searched, when checked, then it fails with that cause`() {
        // Arrange
        val unreadable = IOException("Broken jar")
        val resources = FakeFontResources().apply { lookupFailure = unreadable }

        // Act
        val failure = assertFailsWith<IllegalStateException> { StartupFontBundles(resources = resources).check() }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = FontVersionsIndex.PATH)
        assertSame(expected = unreadable, actual = failure.cause)
    }

    @Test
    fun `given a font that reports more than 16 MiB, when checked, then no byte of it is read`() {
        // Arrange
        val font = FakeFontResource(reportedSizeBytes = FontBundleReader.FONT_FILE_SIZE_CAP + 1) { ByteArray(size = 0) }
        val resources = fakeBundle(font = font)

        // Act
        val failure = assertFailsWith<IllegalStateException> { StartupFontBundles(resources = resources).check() }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = BRAND_IN_VERSION_1)
        assertEquals(expected = 0, actual = font.askedBytes)
    }

    @Test
    fun `given a font of unknown size that never ends, when checked, then at most 16 MiB and one byte is asked for`() {
        // Arrange
        val mostBytes = FontBundleReader.FONT_FILE_SIZE_CAP + 1
        val font = FakeFontResource { limit -> ByteArray(size = minOf(limit.toLong(), mostBytes + 1).toInt()) }
        val resources = fakeBundle(font = font)

        // Act
        val failure = assertFailsWith<IllegalStateException> { StartupFontBundles(resources = resources).check() }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "larger than")
        assertEquals(expected = mostBytes, actual = font.askedBytes)
    }

    @Test
    fun `given a font of exactly 16 MiB that is readable, when checked, then it succeeds`() {
        // Arrange
        val bytes = ByteArray(size = FontBundleReader.FONT_FILE_SIZE_CAP.toInt())
        val font = FakeFontResource(reportedSizeBytes = bytes.size.toLong()) { bytes }
        val resources = fakeBundle(font = font, fontBytes = bytes)

        // Act
        StartupFontBundles(resources = resources, isReadableFont = { true }).check()

        // Assert
    }

    @Test
    fun `given a font check that fails with an error, when checked, then that error escapes`() {
        // Arrange
        val error = AssertionError("Broken native library")
        val resources = fakeBundle(font = FakeFontResource { roboto() })
        val bundles = StartupFontBundles(resources = resources, isReadableFont = { throw error })

        // Act
        val failure = assertFailsWith<AssertionError> { bundles.check() }

        // Assert
        assertSame(expected = error, actual = failure)
    }

    @Test
    fun `given an index that reports more than 1 MiB, when checked, then no byte of it is read`() {
        // Arrange
        val index = oversizedJson()
        val resources = FakeFontResources().apply { put(path = FontVersionsIndex.PATH, resource = index) }

        // Act
        val failure = assertFailsWith<IllegalStateException> { StartupFontBundles(resources = resources).check() }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "larger than")
        assertEquals(expected = 0, actual = index.askedBytes)
    }

    @Test
    fun `given a fonts json that reports more than 1 MiB, when checked, then no byte of it is read`() {
        // Arrange
        val manifest = oversizedJson()
        val resources = fakeBundle(font = FakeFontResource { roboto() })
        resources.put(path = manifestPath(version = "1"), resource = manifest)

        // Act
        val failure = assertFailsWith<IllegalStateException> { StartupFontBundles(resources = resources).check() }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "font version 1, file fonts.json")
        assertEquals(expected = 0, actual = manifest.askedBytes)
    }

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

    private fun check(vararg classPath: File) {
        val urls = classPath.map { it.toURI().toURL() }.toTypedArray()
        URLClassLoader(urls, null).use { loader ->
            StartupFontBundles(resources = ClassLoaderFontResources(classLoader = loader)).check()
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

    private fun checkParentAndChild(parent: File, child: File) {
        URLClassLoader(arrayOf(parent.toURI().toURL()), null).use { parentLoader ->
            URLClassLoader(arrayOf(child.toURI().toURL()), parentLoader).use { childLoader ->
                StartupFontBundles(resources = ClassLoaderFontResources(classLoader = childLoader)).check()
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
