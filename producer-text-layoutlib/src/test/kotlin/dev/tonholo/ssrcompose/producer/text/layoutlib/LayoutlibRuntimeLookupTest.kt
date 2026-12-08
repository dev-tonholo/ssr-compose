package dev.tonholo.ssrcompose.producer.text.layoutlib

import org.junit.jupiter.api.io.TempDir
import java.net.URLClassLoader
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class LayoutlibRuntimeLookupTest {
    @TempDir
    lateinit var folder: Path

    @Test
    fun `given no runtime on the classpath, when looked up, then the error names the coordinate`() {
        // Arrange
        val classifier = layoutlibRuntimeName(os = System.getProperty("os.name"), arch = System.getProperty("os.arch"))

        // Act
        val failure = URLClassLoader(emptyArray(), null).use { loader ->
            assertFailsWith<IllegalStateException> { findLayoutlibRuntime(home = folder, classLoader = loader) }
        }

        // Assert
        val coordinate = Regex("""com\.android\.tools\.layoutlib:layoutlib-runtime:\d+(?:\.\d+)+:$classifier""")
        val message = failure.message.orEmpty()
        assertFalse(actual = $$"${" in message, message = message)
        assertTrue(actual = coordinate.containsMatchIn(message), message = message)
    }

    @Test
    fun `given a runtime unpacked on the classpath, when looked up, then its own folder is used`() {
        // Arrange
        val runtime = Files.createDirectory(folder.resolve("runtime"))
        val classifier = layoutlibRuntimeName(os = System.getProperty("os.name"), arch = System.getProperty("os.arch"))
        val suffix = if (classifier == "linux") "so" else "dylib"
        val library = runtime.resolve("data/$classifier/lib64/libandroid_runtime.$suffix")
        Files.createDirectories(library.parent)
        Files.createFile(library)

        // Act
        val root = URLClassLoader(arrayOf(runtime.toUri().toURL()), null).use { loader ->
            findLayoutlibRuntime(home = folder.resolve("unused"), classLoader = loader)
        }

        // Assert
        assertEquals(expected = runtime, actual = root)
    }
}
