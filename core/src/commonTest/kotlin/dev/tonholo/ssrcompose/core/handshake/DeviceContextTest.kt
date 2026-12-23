package dev.tonholo.ssrcompose.core.handshake

import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.internal.JsonMessageCodec
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class DeviceContextTest {
    private val codec = JsonMessageCodec()

    private fun deviceChanged(
        density: Float = 2.5f,
        screenWidthPx: Int = 1080,
        screenHeightPx: Int = 2400,
        fontScale: Float? = 1f,
        direction: String? = "Rtl",
        curve: JsonArray? = ONE_POINT_CURVE,
    ): String = buildJsonObject {
        put(key = "type", value = "DeviceChanged")
        put(
            key = "device",
            element = buildJsonObject {
                put(key = "density", value = density)
                put(key = "screenWidthPx", value = screenWidthPx)
                put(key = "screenHeightPx", value = screenHeightPx)
                put(key = "theme", value = "Dark")
                put(key = "language", value = "ar-EG")
                fontScale?.let { scale -> put(key = "fontScale", value = scale) }
                curve?.let { points -> put(key = "fontScaleCurve", element = points) }
                direction?.let { name -> put(key = "layoutDirection", value = name) }
            },
        )
    }.toString()

    private fun failuresOf(texts: List<String>): List<KClass<out Throwable>?> = texts.map { text ->
        runCatching { codec.decodeConsumerMessage(frame = text.encodeToByteArray()) }
            .exceptionOrNull()?.let { failure -> failure::class }
    }

    private fun decodeDevice(text: String): DeviceContext =
        (codec.decodeConsumerMessage(frame = text.encodeToByteArray()) as ConsumerMessage.DeviceChanged).device

    @Test
    fun `given a right-to-left device at the largest font scale, when DeviceChanged is decoded, then it holds both`() {
        // Arrange
        val frame = deviceChanged(fontScale = MAX_FONT_SCALE).encodeToByteArray()

        // Act
        val actual = (codec.decodeConsumerMessage(frame = frame) as ConsumerMessage.DeviceChanged).device

        // Assert
        assertEquals(expected = MAX_FONT_SCALE, actual = actual.fontScale)
        assertEquals(expected = LayoutDirection.Rtl, actual = actual.layoutDirection)
    }

    @Test
    fun `given a font scale not above 0 or above 4, when DeviceChanged is decoded, then it is refused`() {
        // Arrange
        val texts = listOf(0f, -1f, MAX_FONT_SCALE + 0.5f).map { scale -> deviceChanged(fontScale = scale) }

        // Act
        val actual = failuresOf(texts = texts)

        // Assert
        assertEquals(expected = texts.map { MessageDecodingException::class }, actual = actual)
    }

    @Test
    fun `given density outside its bounds, when DeviceChanged is decoded, then it is retained`() {
        // Arrange
        val texts = listOf(0f, MAX_DENSITY + 0.5f).map { density -> deviceChanged(density = density) }

        // Act
        val actual = texts.map { text ->
            decodeDevice(text = text).density
        }

        // Assert
        assertEquals(expected = listOf(0f, MAX_DENSITY + 0.5f), actual = actual)
    }

    @Test
    fun `given screen size outside its bounds, when DeviceChanged is decoded, then it is retained`() {
        // Arrange
        val texts = listOf(
            deviceChanged(screenWidthPx = 0),
            deviceChanged(screenWidthPx = MAX_SCREEN_SIZE_PX + 1),
            deviceChanged(screenHeightPx = 0),
            deviceChanged(screenHeightPx = MAX_SCREEN_SIZE_PX + 1),
        )

        // Act
        val actual = texts.map { text ->
            decodeDevice(text = text)
        }

        // Assert
        assertEquals(
            expected = listOf(0 to 2400, MAX_SCREEN_SIZE_PX + 1 to 2400, 1080 to 0, 1080 to MAX_SCREEN_SIZE_PX + 1),
            actual = actual.map { device -> device.screenWidthPx to device.screenHeightPx },
        )
    }

    @Test
    fun `given device values at range edges, when checked, then they are within bounds`() {
        // Arrange
        val device = TestDevices.portrait.copy(
            density = MAX_DENSITY,
            screenWidthPx = 1,
            screenHeightPx = MAX_SCREEN_SIZE_PX,
            language = "l".repeat(35),
        )

        // Act
        val actual = device.isWithinBounds()

        // Assert
        assertEquals(expected = true, actual = actual)
    }

    @Test
    fun `given device values outside their bounds, when checked, then they are outside bounds`() {
        // Arrange
        val devices = listOf(
            TestDevices.portrait.copy(density = 0f),
            TestDevices.portrait.copy(density = MAX_DENSITY + 0.5f),
            TestDevices.portrait.copy(screenWidthPx = 0),
            TestDevices.portrait.copy(screenWidthPx = MAX_SCREEN_SIZE_PX + 1),
            TestDevices.portrait.copy(screenHeightPx = 0),
            TestDevices.portrait.copy(screenHeightPx = MAX_SCREEN_SIZE_PX + 1),
            TestDevices.portrait.copy(language = "l".repeat(36)),
        )

        // Act
        val actual = devices.map { device -> device.isWithinBounds() }

        // Assert
        assertEquals(expected = List(size = devices.size) { false }, actual = actual)
    }

    @Test
    fun `given a font scale that is not a number, when a DeviceContext is built, then it is rejected`() {
        // Arrange
        val scale = Float.NaN

        // Act
        val actual = runCatching { TestDevices.portrait.copy(fontScale = scale) }.exceptionOrNull()?.let { it::class }

        // Assert
        assertEquals(expected = IllegalArgumentException::class, actual = actual)
    }

    @Test
    fun `given a density that is not finite, when the context is made, then it is refused`() {
        // Arrange
        val densities = listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)

        // Act
        val actual = densities.map { density ->
            runCatching { TestDevices.portrait.copy(density = density) }.exceptionOrNull()?.let { it::class }
        }

        // Assert
        assertEquals(expected = densities.map { IllegalArgumentException::class }, actual = actual)
    }

    @Test
    fun `given a layout direction other than Ltr or Rtl, when DeviceChanged is decoded, then it is refused`() {
        // Arrange
        val texts = listOf("RTL", "Up").map { direction -> deviceChanged(direction = direction) }

        // Act
        val actual = failuresOf(texts = texts)

        // Assert
        assertEquals(expected = texts.map { MessageDecodingException::class }, actual = actual)
    }

    @Test
    fun `given a device without a font scale, its curve or a layout direction, when decoded, then it is refused`() {
        // Arrange
        val texts = listOf(
            deviceChanged(fontScale = null),
            deviceChanged(direction = null),
            deviceChanged(curve = null),
        )

        // Act
        val actual = failuresOf(texts = texts)

        // Assert
        assertEquals(expected = texts.map { MessageDecodingException::class }, actual = actual)
    }

    private companion object {
        const val MAX_FONT_SCALE = 4f
        const val MAX_DENSITY = 10f
        const val MAX_SCREEN_SIZE_PX = 100_000
        val ONE_POINT_CURVE = buildJsonArray {
            add(
                element = buildJsonObject {
                    put(key = "sp", value = 12f)
                    put(key = "dp", value = 12f)
                },
            )
        }
    }
}
