package dev.tonholo.ssrcompose.producer.text.layoutlib

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createFile
import kotlin.io.path.name
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class IcuDataFileTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `given one ICU data file, when it is looked up, then that file is found`() {
        // Arrange
        val folder = tempDir.resolve("icu").createDirectories()
        val data = folder.resolve("icudt99l.dat").createFile()
        folder.resolve("readme.txt").createFile()

        // Act
        val found = icuDataFile(icuFolder = folder)

        // Assert
        assertEquals(expected = data, actual = found)
    }

    @Test
    fun `given no ICU folder, when it is looked up, then it is refused naming the folder`() {
        // Arrange
        val folder = tempDir.resolve("icu")

        // Act
        val failure = assertFailsWith<IllegalStateException> { icuDataFile(icuFolder = folder) }

        // Assert
        assertTrue(actual = folder.toString() in failure.message.orEmpty(), message = failure.message)
    }

    @Test
    fun `given no ICU data file, when it is looked up, then it is refused naming the folder`() {
        // Arrange
        val folder = tempDir.resolve("icu").createDirectories()

        // Act
        val failure = assertFailsWith<IllegalStateException> { icuDataFile(icuFolder = folder) }

        // Assert
        assertTrue(actual = folder.toString() in failure.message.orEmpty(), message = failure.message)
    }

    @Test
    fun `given two ICU data files, when it is looked up, then it is refused naming both`() {
        // Arrange
        val folder = tempDir.resolve("icu").createDirectories()
        val files: List<Path> = listOf("icudt76l.dat", "icudt78l.dat").map { folder.resolve(it).createFile() }

        // Act
        val failure = assertFailsWith<IllegalStateException> { icuDataFile(icuFolder = folder) }

        // Assert
        files.forEach { file ->
            assertTrue(actual = file.name in failure.message.orEmpty(), message = failure.message)
        }
    }
}
