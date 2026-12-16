package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.PlacedComponentScope
import dev.tonholo.ssrcompose.consumer.testing.FakeSlotHost
import dev.tonholo.ssrcompose.consumer.testing.InHeadlessUi
import dev.tonholo.ssrcompose.consumer.testing.composeAndRecompose
import dev.tonholo.ssrcompose.consumer.testing.composeOnce
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.textOrNull
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent
import kotlin.test.Test
import kotlin.test.assertEquals

private const val NODE_ID = 2
private const val FIRST_CHILD_ID = 3
private const val SECOND_CHILD_ID = 4
private const val COMPONENT_NAME = "Section"
private const val SLOT_NAME = "content"
private const val OTHER_SLOT_NAME = "footer"
private const val SLOT_SIDE_DP = 100f
private const val TITLE = "title"
private const val CHANGED_TITLE = "Changed"

private fun childNode(id: Int) = DocumentNode.Box(
    id = id,
    x = 0f,
    y = 0f,
    width = SLOT_SIDE_DP,
    height = SLOT_SIDE_DP,
    children = emptyList(),
)

private fun sectionHolding(vararg children: DocumentNode) = componentNode(id = NODE_ID, name = COMPONENT_NAME).copy(
    slots = mapOf(
        SLOT_NAME to SlotContent(width = SLOT_SIDE_DP, height = SLOT_SIDE_DP, nodes = children.toList()),
    ),
)

class SlotBindingTest {
    private var bindingRuns = 0

    @Composable
    private fun SlotDrawingRenderer(scope: PlacedComponentScope) {
        bindingRuns++
        scope.slot(name = SLOT_NAME)()
    }

    private val slotDrawingBindings = ComponentBindings {
        bind(name = COMPONENT_NAME) { scope -> SlotDrawingRenderer(scope = scope) }
    }

    @Test
    fun `given a binding that draws its slot, when it composes, then the slot draws the nodes of its content`() {
        // Arrange
        val drawn = mutableListOf<Int>()
        val node = sectionHolding(childNode(id = FIRST_CHILD_ID), childNode(id = SECOND_CHILD_ID))
        val host = FakeSlotHost { child -> drawn += child.id }

        // Act
        composeOnce {
            InHeadlessUi { BoundComponent(node = node, bindings = slotDrawingBindings, reporter = {}, host = host) }
        }

        // Assert
        assertEquals(expected = listOf(FIRST_CHILD_ID, SECOND_CHILD_ID), actual = drawn)
    }

    @Test
    fun `given a drawn slot, when only its content changes, then the slot draws it and the binding is skipped`() {
        // Arrange
        val drawn = mutableListOf<Int>()
        val host = FakeSlotHost { child -> drawn += child.id }
        var node by mutableStateOf(value = sectionHolding(childNode(id = FIRST_CHILD_ID)))

        // Act
        composeAndRecompose(
            content = {
                InHeadlessUi {
                    BoundComponent(node = node, bindings = slotDrawingBindings, reporter = {}, host = host)
                }
            },
            interact = { recompose ->
                recompose()
                drawn.clear()
                node = sectionHolding(childNode(id = SECOND_CHILD_ID))
                recompose()
            },
        )

        // Assert
        assertEquals(expected = listOf(SECOND_CHILD_ID), actual = drawn)
        assertEquals(expected = 1, actual = bindingRuns)
    }

    @Test
    fun `given a drawn slot, when only the slot host changes, then the slot draws with the new one`() {
        // Arrange
        val drawnByFirst = mutableListOf<Int>()
        val drawnBySecond = mutableListOf<Int>()
        val first = FakeSlotHost { child -> drawnByFirst += child.id }
        val second = FakeSlotHost { child -> drawnBySecond += child.id }
        val node = sectionHolding(childNode(id = FIRST_CHILD_ID))
        var host by mutableStateOf(value = first)

        // Act
        composeAndRecompose(
            content = {
                InHeadlessUi {
                    BoundComponent(node = node, bindings = slotDrawingBindings, reporter = {}, host = host)
                }
            },
            interact = { recompose ->
                recompose()
                host = second
                recompose()
            },
        )

        // Assert
        assertEquals(expected = listOf(FIRST_CHILD_ID), actual = drawnBySecond)
        assertEquals(expected = 1, actual = bindingRuns)
    }

    private var holderRuns = 0

    @Composable
    private fun ContentHolder(content: @Composable () -> Unit) {
        holderRuns++
        content()
    }

    @Composable
    private fun TitledSlotRenderer(scope: PlacedComponentScope) {
        bindingRuns++
        scope.textOrNull(name = TITLE)
        ContentHolder(content = scope.slot(name = SLOT_NAME))
    }

    @Test
    fun `given a composable taking the slot as content, when the binding runs again, then it is skipped`() {
        // Arrange
        val bindings = ComponentBindings {
            bind(name = COMPONENT_NAME) { scope -> TitledSlotRenderer(scope = scope) }
        }
        val initial = sectionHolding(childNode(id = FIRST_CHILD_ID))
        var node by mutableStateOf(value = initial)
        var runsBeforeChange = 0 to 0

        // Act
        composeAndRecompose(
            content = {
                InHeadlessUi {
                    BoundComponent(node = node, bindings = bindings, reporter = {}, host = FakeSlotHost())
                }
            },
            interact = { recompose ->
                recompose()
                runsBeforeChange = bindingRuns to holderRuns
                node = initial.copy(values = mapOf(TITLE to DataValue.Text(value = CHANGED_TITLE)))
                recompose()
            },
        )

        // Assert
        [val bindingRunsBefore, val holderRunsBefore] = runsBeforeChange
        assertEquals(expected = bindingRunsBefore + 1, actual = bindingRuns)
        assertEquals(expected = holderRunsBefore, actual = holderRuns)
    }

    @Test
    fun `given a slot drawn by a state name, when the name changes, then the copy of the old slot leaves`() {
        // Arrange
        val gone = mutableListOf<String>()
        var slotName by mutableStateOf(value = SLOT_NAME)
        val bindings = ComponentBindings { bind(name = COMPONENT_NAME) { scope -> scope.slot(name = slotName)() } }
        val content = SlotContent(width = SLOT_SIDE_DP, height = SLOT_SIDE_DP, nodes = emptyList())
        val node = componentNode(id = NODE_ID, name = COMPONENT_NAME).copy(
            slots = mapOf(SLOT_NAME to content, OTHER_SLOT_NAME to content),
        )
        val host = FakeSlotHost(onGone = { copy -> gone += copy.slot })
        var goneAfterChange = emptyList<String>()

        // Act
        composeAndRecompose(
            content = {
                InHeadlessUi { BoundComponent(node = node, bindings = bindings, reporter = {}, host = host) }
            },
            interact = { recompose ->
                recompose()
                slotName = OTHER_SLOT_NAME
                recompose()
                goneAfterChange = gone.toList()
            },
        )

        // Assert
        assertEquals(expected = listOf(SLOT_NAME), actual = goneAfterChange)
    }

    @Test
    fun `given a binding that never calls its slot, when it composes, then none of the slot's nodes is drawn`() {
        // Arrange
        val drawn = mutableListOf<Int>()
        val bindings = ComponentBindings { bind(name = COMPONENT_NAME) { bindingRuns++ } }
        val node = sectionHolding(childNode(id = FIRST_CHILD_ID))

        // Act
        composeOnce {
            InHeadlessUi {
                BoundComponent(
                    node = node,
                    bindings = bindings,
                    reporter = {},
                    host = FakeSlotHost { child -> drawn += child.id },
                )
            }
        }

        // Assert
        assertEquals(expected = 1, actual = bindingRuns)
        assertEquals(expected = emptyList(), actual = drawn)
    }
}
