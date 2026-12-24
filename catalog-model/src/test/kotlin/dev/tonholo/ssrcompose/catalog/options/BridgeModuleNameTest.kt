package dev.tonholo.ssrcompose.catalog.options

import java.util.Locale
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import kotlin.test.Test
import kotlin.test.assertEquals

class BridgeModuleNameTest {
    @TestFactory
    fun `given each module path of the rule's examples, when the default is made, then it is the expected name`() =
        EXAMPLES.map { [path, expected] ->
            dynamicTest("'$path'") {
                // Arrange
                val modulePath = path

                // Act
                val name = defaultBridgeModuleName(text = modulePath)

                // Assert
                assertEquals(expected = expected, actual = name)
            }
        }

    @Test
    fun `given a Turkish default locale, when the default is made for BILLING, then it is billing`() {
        // Arrange
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("tr-TR"))

        // Act
        val name = try {
            defaultBridgeModuleName(text = ":BILLING")
        } finally {
            Locale.setDefault(previous)
        }

        // Assert
        assertEquals(expected = "billing", actual = name)
    }

    private companion object {
        val EXAMPLES = listOf(
            ":feature:checkout" to "feature_checkout",
            ":" to "root",
            ":my-app" to "my_app",
            ":my--app" to "my_app",
            ":_internal_" to "internal",
            ":--" to "root",
            ":api2" to "api2",
            "dev.sample:server" to "dev_sample_server",
        )
    }
}
