package dev.tonholo.ssrcompose.producer.text.layoutlib

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val HOME_PROPERTY = "ssrcompose.layoutlib.home"
private const val USER_HOME_PROPERTY = "user.home"
private const val CONFIGURED_HOME = "/srv/layoutlib"
private const val USER_HOME = "/home/someone"
private const val DEFAULT_CACHE_FOLDER = ".ssr-compose"
private const val DEFAULT_LAYOUTLIB_FOLDER = "layoutlib"

class DefaultLayoutlibHomeTest {
    @Test
    fun `given the home property, when default home is resolved, then the property is used`() {
        // Arrange
        val properties = mapOf(HOME_PROPERTY to CONFIGURED_HOME, USER_HOME_PROPERTY to USER_HOME)

        // Act
        val home = defaultLayoutlibHome(property = properties::get)

        // Assert
        assertEquals(expected = Path.of(CONFIGURED_HOME), actual = home)
    }

    @Test
    fun `given no home property, when default home is resolved, then it points to the layoutlib cache under user home`() {
        // Arrange
        val properties = mapOf(USER_HOME_PROPERTY to USER_HOME)

        // Act
        val home = defaultLayoutlibHome(property = properties::get)

        // Assert
        assertEquals(
            expected = Path.of(USER_HOME, DEFAULT_CACHE_FOLDER, DEFAULT_LAYOUTLIB_FOLDER),
            actual = home,
        )
    }

    @Test
    fun `given neither home property nor user home, when default home is resolved, then it fails with user home name`() {
        // Arrange
        val properties = emptyMap<String, String>()

        // Act
        val failure = assertFailsWith<IllegalStateException> {
            defaultLayoutlibHome(property = properties::get)
        }

        // Assert
        assertTrue(actual = USER_HOME_PROPERTY in requireNotNull(failure.message))
    }
}
