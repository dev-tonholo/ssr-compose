package dev.tonholo.ssrcompose.core.handshake

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AppIdentityTest {
    @Test
    fun `given app fields at 64 characters, when checked, then identity is within bounds`() {
        // Arrange
        val identity = AppIdentity(
            version = "v".repeat(64),
            variant = "v".repeat(64),
            flavor = "v".repeat(64),
        )

        // Act
        val actual = identity.isWithinBounds()

        // Assert
        assertTrue(actual = actual)
    }

    @Test
    fun `given each app field over 64 characters, when checked, then identity is out of bounds`() {
        // Arrange
        val identities = listOf(
            AppIdentity(version = "v".repeat(65), variant = "release"),
            AppIdentity(version = "1", variant = "v".repeat(65)),
            AppIdentity(version = "1", variant = "release", flavor = "v".repeat(65)),
        )

        // Act
        val actual = identities.map { identity -> identity.isWithinBounds() }

        // Assert
        assertTrue(actual = actual.all { withinBounds -> !withinBounds })
    }

    @Test
    fun `given an app field with a control character, when checked, then identity is out of bounds`() {
        // Arrange
        val identities = listOf(
            AppIdentity(version = "1\n", variant = "release"),
            AppIdentity(version = "1", variant = "rel\u0000ease"),
            AppIdentity(version = "1", variant = "release", flavor = "\u007F"),
        )

        // Act
        val actual = identities.map { identity -> identity.isWithinBounds() }

        // Assert
        assertEquals(expected = listOf(false, false, false), actual = actual)
    }
}
