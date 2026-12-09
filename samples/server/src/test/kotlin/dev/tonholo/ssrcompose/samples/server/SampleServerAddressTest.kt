package dev.tonholo.ssrcompose.samples.server

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val HOST_VARIABLE = "SSRCOMPOSE_SAMPLE_HOST"
private const val PORT_VARIABLE = "SSRCOMPOSE_SAMPLE_PORT"
private const val LAN_HOST = "192.0.2.1"
private const val MAX_PORT = 65535
private const val BLANK_HOST = " "
private val INVALID_PORTS = listOf("0", "65536", "abc", "")

class SampleServerAddressTest {
    @Test
    fun `given no variables, when reading the address, then it defaults to loopback`() {
        // Arrange
        val environment = emptyMap<String, String>()

        // Act
        val address = sampleServerAddress(environment::get)

        // Assert
        assertEquals(expected = "127.0.0.1", actual = address.host)
        assertEquals(expected = 8788, actual = address.port)
    }

    @Test
    fun `given both variables, when reading the address, then it trims the host and uses the port`() {
        // Arrange
        val environment = mapOf(HOST_VARIABLE to " $LAN_HOST ", PORT_VARIABLE to MAX_PORT.toString())

        // Act
        val address = sampleServerAddress(environment::get)

        // Assert
        assertEquals(expected = LAN_HOST, actual = address.host)
        assertEquals(expected = MAX_PORT, actual = address.port)
    }

    @Test
    fun `given invalid ports, when reading the address, then the error names the port variable`() {
        // Arrange
        val invalidPorts = INVALID_PORTS

        for (port in invalidPorts) {
            val environment = mapOf(PORT_VARIABLE to port)

            // Act
            val error = assertFailsWith<IllegalArgumentException>(message = "Port '$port' should be rejected") {
                sampleServerAddress(environment::get)
            }

            // Assert
            assertContains(error.message.orEmpty(), PORT_VARIABLE)
        }
    }

    @Test
    fun `given a blank host, when reading the address, then the error names the host variable`() {
        // Arrange
        val environment = mapOf(HOST_VARIABLE to BLANK_HOST)

        // Act
        val error = assertFailsWith<IllegalArgumentException> { sampleServerAddress(environment::get) }

        // Assert
        assertContains(error.message.orEmpty(), HOST_VARIABLE)
    }
}
