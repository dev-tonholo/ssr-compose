package dev.tonholo.ssrcompose.compiler.producer

import kotlin.test.Test
import kotlin.test.assertEquals

class UnplaceableMessageTest {
    @Test
    fun `given several required slots with arguments, when described, then the error names each of them`() {
        // Arrange
        val component = BridgeComponent(
            name = "Sheet",
            parameters = listOf(
                slot(name = "header", isRequired = true),
                slot(name = "body", isRequired = true),
                slot(name = "extra", isRequired = false),
                slot(name = "footer", isRequired = true),
            ),
        )

        // Act
        val message = UnplaceableComponent.messageOf(component = component)

        // Assert
        assertEquals(
            expected = "The composable 'Sheet' cannot be placed from the server: its required slots 'header', " +
                "'body' and 'footer' receive arguments, and slots with arguments are not supported yet.",
            actual = message,
        )
    }

    @Test
    fun `given two required slots with arguments, when described, then the error joins them with and`() {
        // Arrange
        val component = BridgeComponent(
            name = "Sheet",
            parameters = listOf(slot(name = "header", isRequired = true), slot(name = "body", isRequired = true)),
        )

        // Act
        val message = UnplaceableComponent.messageOf(component = component)

        // Assert
        assertEquals(
            expected = "The composable 'Sheet' cannot be placed from the server: its required slots 'header' " +
                "and 'body' receive arguments, and slots with arguments are not supported yet.",
            actual = message,
        )
    }

    private fun slot(name: String, isRequired: Boolean): BridgeParameter =
        BridgeParameter(
            name = name,
            kind = BridgeParameterKind.SlotWithArguments(
                arguments = listOf(BridgeParameterKind.Value(type = BridgeValueType.Text)),
            ),
            isRequired = isRequired,
        )
}
