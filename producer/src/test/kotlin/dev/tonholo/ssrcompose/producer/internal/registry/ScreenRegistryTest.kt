package dev.tonholo.ssrcompose.producer.internal.registry

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScreenRegistryTest {
    private val versionOne = CatalogVersion(value = "1")
    private val versionTwo = CatalogVersion(value = "2")

    @Test
    fun `given a catalog version with screens, when checking serves and looking up a screen, then it returns the screen`() {
        // Arrange
        var rendered = false
        val homeScreen: @Composable () -> Unit = { rendered = true }
        val registry = ScreenRegistry(
            screens = mapOf(versionOne to mapOf("home" to homeScreen)),
        )

        // Act
        val servesOne = registry.serves(catalogVersion = versionOne)
        val servesTwo = registry.serves(catalogVersion = versionTwo)
        val found = registry.screen(catalogVersion = versionOne, name = "home")
        val missing = registry.screen(catalogVersion = versionOne, name = "unknown")

        // Assert
        assertTrue(actual = servesOne)
        assertFalse(actual = servesTwo)
        assertNotNull(actual = found)
        assertEquals(expected = homeScreen, actual = found)
        assertFalse(actual = rendered)
        assertNull(actual = missing)
    }

    @Test
    fun `given a catalog version with an empty screen map, when checking serves, then it returns false`() {
        // Arrange
        val registry = ScreenRegistry(
            screens = mapOf(versionOne to emptyMap()),
        )

        // Act
        val servesOne = registry.serves(catalogVersion = versionOne)
        val found = registry.screen(catalogVersion = versionOne, name = "home")

        // Assert
        assertFalse(actual = servesOne)
        assertNull(actual = found)
    }

    @Test
    fun `given a mutable map passed to ScreenRegistry, when mutated after construction, then the registry is unchanged`() {
        // Arrange
        val innerMap = mutableMapOf<String, @Composable () -> Unit>("home" to {})
        val outerMap = mutableMapOf(versionOne to innerMap)
        val registry = ScreenRegistry(screens = outerMap)

        // Act
        innerMap.clear()
        outerMap.clear()

        // Assert
        assertTrue(actual = registry.serves(catalogVersion = versionOne))
        assertNotNull(actual = registry.screen(catalogVersion = versionOne, name = "home"))
    }

    @Test
    fun `given mutable sets passed to Registration, when mutated after construction, then Registration keeps its sets`() {
        // Arrange
        val contracts = mutableSetOf(ContractVersion(value = 1))
        val fonts = mutableSetOf(FontBundleVersion(value = "v1"))
        val registration = Registration(
            screens = ScreenRegistry(screens = emptyMap()),
            contractVersions = contracts,
            fontVersions = fonts,
        )

        // Act
        contracts.clear()
        fonts.clear()

        // Assert
        assertEquals(expected = setOf(ContractVersion(value = 1)), actual = registration.contractVersions)
        assertEquals(expected = setOf(FontBundleVersion(value = "v1")), actual = registration.fontVersions)
    }

    @Test
    fun `given an empty contract version set, when creating Registration, then it throws IllegalArgumentException`() {
        // Arrange
        val screens = ScreenRegistry(screens = emptyMap())

        // Act
        val error = assertFailsWith<IllegalArgumentException> {
            Registration(screens = screens, contractVersions = emptySet())
        }

        // Assert
        assertEquals(
            expected = "Registration requires at least one supported contract version.",
            actual = error.message,
        )
    }
}
