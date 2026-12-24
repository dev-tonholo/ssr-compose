package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.model.PartName
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PartNamesTest {
    private fun failureMessage(modulePath: String): String =
        assertFailsWith<StepException> { PartNames.fromModulePath(modulePath = modulePath) }.message.orEmpty()

    @Test
    fun `given each path of the table, when the name is made, then it is the name of the table`() {
        // Arrange
        val table = mapOf(
            ":feature:home" to "feature-home",
            ":feature_home" to "feature-home",
            ":featureHome" to "featurehome",
            ":app" to "app",
            ":" to "root",
            "feature/home" to "feature-home",
            "" to "root",
            ":_Feature :: Home_" to "feature-home",
        )

        // Act
        val names = table.keys.associateWith { path -> PartNames.fromModulePath(modulePath = path).value }

        // Assert
        assertEquals(expected = table, actual = names)
    }

    @Test
    fun `given a Turkish default locale, when the name is made, then it is the same name`() {
        // Arrange
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("tr-TR"))

        // Act
        val name = try {
            PartNames.fromModulePath(modulePath = ":PROFILE")
        } finally {
            Locale.setDefault(previous)
        }

        // Assert
        assertEquals(expected = PartName(value = "profile"), actual = name)
    }

    @Test
    fun `given a path over 64 characters, when the name is made, then it fails and says to set partName`() {
        // Arrange
        val path = ":" + "a".repeat(n = 65)

        // Act
        val message = failureMessage(modulePath = path)

        // Assert
        assertContains(charSequence = message, other = "partName")
    }

    @Test
    fun `given a path that leaves no character, when the name is made, then it fails and says to set partName`() {
        // Arrange
        val path = ":___"

        // Act
        val message = failureMessage(modulePath = path)

        // Assert
        assertContains(charSequence = message, other = "partName")
    }

    @Test
    fun `given a path that is a Windows device name, when the name is made, then it fails naming the path`() {
        // Arrange
        val path = ":aux"

        // Act
        val message = failureMessage(modulePath = path)

        // Assert
        assertContains(charSequence = message, other = path)
    }

    @Test
    fun `given a set part name that is not valid, when named, then it fails naming the module and partName`() {
        // Arrange
        val modulePath = ":feature:pay"

        // Act
        val message = assertFailsWith<StepException> {
            PartNames.of(modulePath = modulePath, partName = "Pay_ment")
        }.message.orEmpty()

        // Assert
        assertContains(charSequence = message, other = "\"Pay_ment\" of the module $modulePath")
        assertContains(charSequence = message, other = "partName")
    }

    @Test
    fun `given a set part name, when named, then it wins over the module path`() {
        // Arrange
        val modulePath = ":feature:pay"

        // Act
        val name = PartNames.of(modulePath = modulePath, partName = "payment")

        // Assert
        assertEquals(expected = PartName(value = "payment"), actual = name)
    }
}
