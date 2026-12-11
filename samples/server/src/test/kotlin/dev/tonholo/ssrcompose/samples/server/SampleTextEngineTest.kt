package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextRequest
import java.nio.file.Path
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val TABLET_DENSITY = 1.5f
private const val TABLET_WIDTH_PX = 1200
private const val TITLE_SIZE_SP = 24f
private const val SCREEN_PADDING_DP = 16f
private const val SAMPLE_TITLE_WIDTH_PX = 222
private const val NARROW_TITLE_BOX_PX = 221
private const val PADDING_SIDES = 2
private const val SINGLE_LINE = 1
private const val TWO_LINES = 2
private const val HOME_PROPERTY = "ssrcompose.layoutlib.home"
private const val USER_HOME_PROPERTY = "user.home"
private const val ROBOTO_REGULAR = "fonts/ttf/Roboto/Roboto-Regular.ttf"
private const val SAMPLE_TITLE = "Sample home"
private const val CONFIGURED_HOME = "/srv/layoutlib"
private const val USER_HOME = "/home/someone"

@OptIn(InternalSsrComposeApi::class)
class SampleTextEngineTest {
    @Test
    fun `given the sample title at 24 sp on the SM-P615, when the started engine measures it, then it is 222 px wide on one line`() {
        // Arrange
        val engine = startSampleTextEngine(log = {})
        val request = titleRequest(
            engine = engine,
            widthPx = TABLET_WIDTH_PX - (PADDING_SIDES * SCREEN_PADDING_DP * TABLET_DENSITY).toInt(),
        )

        // Act
        val measurement = engine.measure(request = request)

        // Assert
        assertEquals(expected = SAMPLE_TITLE_WIDTH_PX, actual = measurement.widthPx)
        assertEquals(expected = SINGLE_LINE, actual = measurement.lineCount)
    }

    @Test
    fun `given the same title in a 221 px box, when the started engine measures it, then it wraps to two lines`() {
        // Arrange
        val engine = startSampleTextEngine(log = {})
        val request = titleRequest(engine = engine, widthPx = NARROW_TITLE_BOX_PX)

        // Act
        val measurement = engine.measure(request = request)

        // Assert
        assertEquals(expected = TWO_LINES, actual = measurement.lineCount)
    }

    @Test
    fun `given a start, when the engine is ready, then the log says how long it took`() {
        // Arrange
        val lines = mutableListOf<String>()

        // Act
        startSampleTextEngine(log = lines::add)

        // Assert
        val line = lines.single()
        assertTrue(actual = Regex(pattern = """started in \d+ ms""").containsMatchIn(input = line), message = line)
    }

    @Test
    fun `given the home property, when the home is chosen, then the property is used`() {
        // Arrange
        val properties = mapOf(HOME_PROPERTY to CONFIGURED_HOME, USER_HOME_PROPERTY to USER_HOME)

        // Act
        val home = sampleLayoutlibHome(property = properties::get)

        // Assert
        assertEquals(expected = Path.of(CONFIGURED_HOME), actual = home)
    }

    @Test
    fun `given no home property, when the home is chosen, then it is inside the user home`() {
        // Arrange
        val properties = mapOf(USER_HOME_PROPERTY to USER_HOME)

        // Act
        val home = sampleLayoutlibHome(property = properties::get)

        // Assert
        assertTrue(actual = home.startsWith(Path.of(USER_HOME)), message = home.toString())
    }

    private fun titleRequest(engine: TextEngine, widthPx: Int): TextRequest = TextRequest(
        text = SAMPLE_TITLE,
        font = engine.loadFont(bytes = robotoRegular()),
        sizePx = TITLE_SIZE_SP * TABLET_DENSITY,
        widthPx = widthPx,
        locale = Locale.US,
    )

    private fun robotoRegular(): ByteArray {
        val loader = SampleTextEngineTest::class.java.classLoader
        val font = checkNotNull(value = loader.getResourceAsStream(ROBOTO_REGULAR)) { "no resource $ROBOTO_REGULAR" }
        return font.use { it.readBytes() }
    }
}
