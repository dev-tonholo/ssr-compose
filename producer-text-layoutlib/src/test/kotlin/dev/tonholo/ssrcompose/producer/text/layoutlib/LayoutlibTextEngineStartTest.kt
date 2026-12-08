package dev.tonholo.ssrcompose.producer.text.layoutlib

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LayoutlibTextEngineStartTest {
    @TempDir
    lateinit var home: Path

    @Test
    fun `given a runtime jar and empty home, when the engine starts, then it measures a tablet row`() {
        // Arrange
        val row = DeviceRecording.tablet().row("roboto-regular/latin-short/12sp/x1.0")

        // Act
        val engine = startLayoutlibTextEngine(home = home)
        val font = engine.loadFont(classpathBytes(row.fontFile))
        val measurement = engine.measure(row.request(font))

        // Assert
        assertEquals(expected = row.measurement(), actual = measurement)
        assertNull(LayoutlibTextEngineStartTest::class.java.classLoader.getResource("app/cash/paparazzi/PaparazziSdk.class"))
    }
}
