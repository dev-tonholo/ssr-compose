package dev.tonholo.ssrcompose.producer.text.layoutlib

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val CACHE_MARKER = ".complete"
private const val CLASSIFIER = "linux"
private const val VERSION = "0.0.1"
private const val FONT_ENTRY = "data/fonts/font.ttf"
private const val CONCURRENT_WORKERS = 2
private const val TIMEOUT_SECONDS = 10L

class LayoutlibRuntimeUnpackTest {
    @TempDir
    lateinit var folder: Path

    @Test
    fun `given two unpackers sharing a home, when run together, then both use the one complete folder`() {
        // Arrange
        val jar = runtimeJar()
        val home = Files.createDirectory(folder.resolve("cache"))
        val together = CyclicBarrier(CONCURRENT_WORKERS)

        // Act
        val calls = List(CONCURRENT_WORKERS) {
            Callable {
                together.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                unpack(jar = jar, home = home)
            }
        }
        val workers = Executors.newFixedThreadPool(CONCURRENT_WORKERS)
        val roots = try {
            workers.invokeAll(calls, TIMEOUT_SECONDS, TimeUnit.SECONDS).map { it.get() }
        } finally {
            workers.shutdownNow()
        }

        // Assert
        val root = roots.distinct().single()
        assertEquals(expected = listOf(root), actual = Files.list(home).use { it.toList() })
        assertTrue(actual = Files.isRegularFile(root.resolve(CACHE_MARKER)))
        assertEquals(expected = "font data", actual = Files.readString(root.resolve(FONT_ENTRY)))
    }

    @Test
    fun `given a read-only home with no cache, when unpacked, then the error names the home and property`() {
        // Arrange
        val jar = runtimeJar()
        val home = Files.createDirectory(folder.resolve("read-only"))

        // Act
        val failure = withReadOnlyHome(home) {
            assertFailsWith<IllegalStateException> { unpack(jar = jar, home = home) }
        }

        // Assert
        assertTrue(actual = home.toString() in failure.message.orEmpty(), message = failure.message)
        assertTrue(actual = "ssrcompose.layoutlib.home" in failure.message.orEmpty(), message = failure.message)
    }

    @Test
    fun `given a complete cache in a read-only home, when unpacked again, then it is reused`() {
        // Arrange
        val jar = runtimeJar()
        val home = Files.createDirectory(folder.resolve("read-only"))
        val root = unpack(jar = jar, home = home)

        // Act
        val reused = withReadOnlyHome(home) { unpack(jar = jar, home = home) }

        // Assert
        assertEquals(expected = root, actual = reused)
        assertTrue(actual = Files.isRegularFile(reused.resolve(FONT_ENTRY)))
    }

    @Test
    fun `given an entry that escapes the unpack folder, when unpacked, then it is refused by name`() {
        // Arrange
        val entry = "data/../../escape"
        val jar = runtimeJar(extraEntry = entry)
        val home = folder.resolve("cache")

        // Act
        val failure = assertFailsWith<IllegalStateException> { unpack(jar = jar, home = home) }

        // Assert
        assertTrue(actual = entry in failure.message.orEmpty(), message = failure.message)
        assertTrue(actual = Files.notExists(home.resolve("escape")))
    }

    @Test
    fun `given an absolute jar entry, when unpacked, then it is refused by name`() {
        // Arrange
        val entry = "/escape"
        val jar = runtimeJar(extraEntry = entry)
        val home = folder.resolve("cache")

        // Act
        val failure = assertFailsWith<IllegalStateException> { unpack(jar = jar, home = home) }

        // Assert
        assertTrue(actual = entry in failure.message.orEmpty(), message = failure.message)
    }

    @Test
    fun `given a dot segment in unrelated metadata, when unpacked, then the runtime is usable`() {
        // Arrange
        val entry = "./META-INF/x"
        val jar = runtimeJar(extraEntry = entry)
        val home = folder.resolve("cache")

        // Act
        val root = unpack(jar = jar, home = home)

        // Assert
        assertEquals(expected = "font data", actual = Files.readString(root.resolve(FONT_ENTRY)))
        assertTrue(actual = Files.notExists(root.resolve(entry)))
    }

    @Test
    fun `given a cache folder with no complete marker, when unpacked again, then it is refused`() {
        // Arrange
        val jar = runtimeJar()
        val home = Files.createDirectory(folder.resolve("cache"))
        val root = unpack(jar = jar, home = home)
        Files.deleteIfExists(root.resolve(CACHE_MARKER))

        // Act
        val failure = assertFailsWith<IllegalStateException> { unpack(jar = jar, home = home) }

        // Assert
        assertTrue(actual = root.toString() in failure.message.orEmpty(), message = failure.message)
    }

    @Test
    fun `given jars with the same version and library but different fonts, when unpacked, then each has a cache`() {
        // Arrange
        val firstJar = runtimeJar(font = "first font")
        val secondJar = runtimeJar(font = "second font")
        val home = folder.resolve("cache")

        // Act
        val first = unpack(jar = firstJar, home = home)
        val second = unpack(jar = secondJar, home = home)

        // Assert
        assertNotEquals(illegal = first, actual = second)
        assertEquals(expected = "first font", actual = Files.readString(first.resolve(FONT_ENTRY)))
        assertEquals(expected = "second font", actual = Files.readString(second.resolve(FONT_ENTRY)))
    }

    private fun runtimeJar(font: String = "font data", extraEntry: String? = null): Path {
        val jar = Files.createTempFile(folder, "runtime", ".jar")
        val entries = mapOf(
            "build.prop" to "ro.build.version.sdk=36",
            "data/$CLASSIFIER/lib64/libandroid_runtime.so" to "native library",
            FONT_ENTRY to font,
        )
        JarOutputStream(Files.newOutputStream(jar)).use { output ->
            entries.forEach { (name, contents) -> output.writeEntry(name = name, contents = contents) }
            extraEntry?.let { output.writeEntry(name = it, contents = "outside") }
        }
        return jar
    }

    private fun JarOutputStream.writeEntry(name: String, contents: String) {
        putNextEntry(JarEntry(name))
        write(contents.encodeToByteArray())
        closeEntry()
    }

    private fun unpack(jar: Path, home: Path): Path = JarFile(jar.toFile()).use {
        unpackLayoutlibRuntime(jar = it, home = home, version = VERSION, classifier = CLASSIFIER)
    }

    private fun <T> withReadOnlyHome(home: Path, block: () -> T): T {
        val permissions = Files.getPosixFilePermissions(home)
        Files.setPosixFilePermissions(home, PosixFilePermissions.fromString("r-x------"))
        return try {
            block()
        } finally {
            Files.setPosixFilePermissions(home, permissions)
        }
    }
}
