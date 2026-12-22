package dev.tonholo.ssrcompose.producer.internal.font

import dev.tonholo.ssrcompose.core.font.FontBundleException
import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.font.FontBundleWriter
import dev.tonholo.ssrcompose.core.font.FontEntry
import dev.tonholo.ssrcompose.core.font.FontVersionsIndex
import java.io.File
import java.net.URLClassLoader
import java.nio.file.Files
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

private const val REBUILD = "Run ssrFontResources again and rebuild the server."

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
