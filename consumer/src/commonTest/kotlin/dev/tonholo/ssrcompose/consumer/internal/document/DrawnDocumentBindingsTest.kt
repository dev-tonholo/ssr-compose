package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.PlacedComponentScope
import dev.tonholo.ssrcompose.consumer.internal.read.ComponentCall
import dev.tonholo.ssrcompose.consumer.internal.screen.PlacedProblems
import dev.tonholo.ssrcompose.consumer.testing.FakeSlotHost
import dev.tonholo.ssrcompose.consumer.testing.InHeadlessUi
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.composeAndRecompose
import dev.tonholo.ssrcompose.consumer.testing.composeOnce
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.textOrNull
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val FIRST = "First"
private const val SECOND = "Second"
private const val THIRD = "Third"
private const val UNKNOWN = "Unknown"
private const val PARAMETER = "title"
private const val CHANGED_TITLE = "Changed"
private const val LOW_ID = 2
private const val MIDDLE_ID = 3
private const val HIGH_ID = 4
private const val HOLDER_ID = 5
private const val OTHER_HOLDER_ID = 6
private const val FIRST_ITEM_ID = 2
private const val LARGE_SCREEN_COMPONENTS = 10_000
private const val CHANGED_INDEX = 4_321
private const val CHANGED_BOX_OFFSET_DP = 16f
private const val SLOT_NAME = "content"

private val largeScreenReads = mutableListOf<String>()

private fun titled(id: Int, name: String, title: String) = componentNode(
    id = id,
    name = name,
    values = mapOf(PARAMETER to DataValue.Text(value = title)),
)

private fun boxHolding(id: Int, vararg children: DocumentNode) = DocumentNode.Box(
    id = id,
    x = 0f,
    y = 0f,
    width = ROOT_SIDE_DP,
    height = ROOT_SIDE_DP,
    children = children.toList(),
)

private val NESTED_BEFORE_A_LOWER_ID = documentOf(
    boxHolding(id = HOLDER_ID, componentNode(id = HIGH_ID, name = FIRST)),
    componentNode(id = LOW_ID, name = THIRD),
)

private fun ScreenDocument.reconciled(): AppliedDocument =
    DocumentReconciler.reconcile(held = null, received = this, density = 1f).applied

@Composable
private fun BoundDocument(document: ScreenDocument, bindings: ComponentBindings, problems: PlacedProblems) {
    InHeadlessUi {
        DrawnDocument(document = document, fonts = DocumentFonts { null }) { node ->
            val reporter = remember(problems, node.id) { problems.reporterFor(id = node.id) }
            BoundComponent(node = node, bindings = bindings, reporter = reporter, host = FakeSlotHost())
        }
    }
}

class DrawnDocumentBindingsTest {
    @Test
    fun `given placed components, when they compose, then each binding runs in document order`() {
        // Arrange
        val composed = mutableListOf<String>()
        val bindings = ComponentBindings {
            listOf(FIRST, SECOND, THIRD).forEach { name -> bind(name) { composed += name } }
        }
        val document = documentOf(
            boxHolding(id = HOLDER_ID, componentNode(id = HIGH_ID, name = THIRD)),
            componentNode(id = LOW_ID, name = FIRST),
            componentNode(id = MIDDLE_ID, name = SECOND),
        )

        // Act
        composeOnce { BoundDocument(document = document, bindings = bindings, problems = PlacedProblems()) }

        // Assert
        assertEquals(expected = listOf(THIRD, FIRST, SECOND), actual = composed)
    }

    @Test
    fun `given two components that fail, when they compose, then the first problem is first in document order`() {
        // Arrange
        val problems = PlacedProblems()
        val bindings = ComponentBindings {
            bind(FIRST) { }
            bind(SECOND) { placed -> placed.text(name = PARAMETER) }
            bind(THIRD) { placed -> placed.text(name = PARAMETER) }
        }
        val document = documentOf(
            componentNode(id = LOW_ID, name = FIRST),
            componentNode(id = HIGH_ID, name = SECOND),
            componentNode(id = MIDDLE_ID, name = THIRD),
        )

        // Act
        composeOnce { BoundDocument(document = document, bindings = bindings, problems = problems) }

        // Assert
        assertEquals(expected = SECOND, actual = problems.firstComponent(applied = document.reconciled()))
    }

    @Test
    fun `given a problem later in the document, when an earlier component reports later, then it is first`() {
        // Arrange
        val problems = PlacedProblems()

        // Act
        problems.reporterFor(id = LOW_ID).report(call = ComponentCall(name = THIRD))
        problems.reporterFor(id = HIGH_ID).report(call = ComponentCall(name = FIRST))

        // Assert
        assertEquals(
            expected = FIRST,
            actual = problems.firstComponent(applied = NESTED_BEFORE_A_LOWER_ID.reconciled()),
        )
    }

    @Test
    fun `given a problem earlier in the document, when a later component reports later, then it stays first`() {
        // Arrange
        val problems = PlacedProblems()

        // Act
        problems.reporterFor(id = HIGH_ID).report(call = ComponentCall(name = FIRST))
        problems.reporterFor(id = LOW_ID).report(call = ComponentCall(name = THIRD))

        // Assert
        assertEquals(
            expected = FIRST,
            actual = problems.firstComponent(applied = NESTED_BEFORE_A_LOWER_ID.reconciled()),
        )
    }

    @Test
    fun `given failed components in a scroll and a shown variant, when they compose, then each is a problem`() {
        // Arrange
        val inScroll = DocumentNode.Scroll(
            id = HOLDER_ID,
            x = 0f,
            y = 0f,
            width = ROOT_SIDE_DP,
            height = ROOT_SIDE_DP,
            orientation = DocumentNode.Scroll.Orientation.Vertical,
            contentWidth = ROOT_SIDE_DP,
            contentHeight = ROOT_SIDE_DP,
            children = listOf(componentNode(id = LOW_ID, name = FIRST)),
        )
        val inShownVariant = DocumentNode.Switcher(
            id = OTHER_HOLDER_ID,
            x = 0f,
            y = 0f,
            width = ROOT_SIDE_DP,
            height = ROOT_SIDE_DP,
            selected = 1,
            largestWidth = ROOT_SIDE_DP,
            largestHeight = ROOT_SIDE_DP,
            variants = listOf(emptyList(), listOf(componentNode(id = MIDDLE_ID, name = SECOND))),
        )
        val documents = listOf(documentOf(inScroll), documentOf(inShownVariant))

        // Act
        val actual = documents.map { document ->
            val problems = PlacedProblems()
            composeOnce {
                BoundDocument(document = document, bindings = ComponentBindings {}, problems = problems)
            }
            problems.firstComponent(applied = document.reconciled())
        }

        // Assert
        assertEquals(expected = listOf<String?>(FIRST, SECOND), actual = actual)
    }

    @Test
    fun `given a failed component in a slot, when it reports, then it is the problem`() {
        // Arrange
        val problems = PlacedProblems()
        val holder = componentNode(id = HOLDER_ID, name = FIRST).copy(
            slots = mapOf(
                SLOT_NAME to SlotContent(
                    width = ROOT_SIDE_DP,
                    height = ROOT_SIDE_DP,
                    nodes = listOf(componentNode(id = LOW_ID, name = SECOND)),
                ),
            ),
        )

        // Act
        problems.reporterFor(id = LOW_ID).report(call = ComponentCall(name = SECOND))

        // Assert
        assertEquals(expected = SECOND, actual = problems.firstComponent(applied = documentOf(holder).reconciled()))
    }

    @Test
    fun `given a component in a variant that is not selected, when it reports, then there is no problem`() {
        // Arrange
        val problems = PlacedProblems()
        val switcher = DocumentNode.Switcher(
            id = HOLDER_ID,
            x = 0f,
            y = 0f,
            width = ROOT_SIDE_DP,
            height = ROOT_SIDE_DP,
            selected = 0,
            largestWidth = ROOT_SIDE_DP,
            largestHeight = ROOT_SIDE_DP,
            variants = listOf(emptyList(), listOf(componentNode(id = LOW_ID, name = FIRST))),
        )

        // Act
        problems.reporterFor(id = LOW_ID).report(call = ComponentCall(name = FIRST))

        // Assert
        assertNull(actual = problems.firstComponent(applied = documentOf(switcher).reconciled()))
    }

    @Test
    fun `given a failed component, when a screen without it arrives, then there is no problem`() {
        // Arrange
        val problems = PlacedProblems()
        val bindings = ComponentBindings { bind(FIRST) { placed -> placed.text(name = PARAMETER) } }
        val healthy = documentOf(titled(id = LOW_ID, name = FIRST, title = "Fixed"))
        var document by mutableStateOf(documentOf(componentNode(id = LOW_ID, name = FIRST)))

        // Act
        composeAndRecompose(
            content = { BoundDocument(document = document, bindings = bindings, problems = problems) },
            interact = { recompose ->
                document = healthy
                recompose()
            },
        )

        // Assert
        assertNull(actual = problems.firstComponent(applied = healthy.reconciled()))
    }

    @Test
    fun `given a failed component, when a screen with an equal one arrives, then the problem stays`() {
        // Arrange
        val problems = PlacedProblems()
        val bindings = ComponentBindings { bind(FIRST) { placed -> placed.text(name = PARAMETER) } }
        val equalDocument = documentOf(componentNode(id = LOW_ID, name = FIRST))
        var document by mutableStateOf(documentOf(componentNode(id = LOW_ID, name = FIRST)))

        // Act
        composeAndRecompose(
            content = { BoundDocument(document = document, bindings = bindings, problems = problems) },
            interact = { recompose ->
                document = equalDocument
                recompose()
            },
        )

        // Assert
        assertEquals(expected = FIRST, actual = problems.firstComponent(applied = equalDocument.reconciled()))
    }

    @Test
    fun `given no failed read, when the components compose, then there is no problem`() {
        // Arrange
        val problems = PlacedProblems()
        val bindings = ComponentBindings { bind(FIRST) { } }
        val document = documentOf(componentNode(id = LOW_ID, name = FIRST))

        // Act
        composeOnce { BoundDocument(document = document, bindings = bindings, problems = problems) }

        // Assert
        assertNull(actual = problems.firstComponent(applied = document.reconciled()))
    }

    @Test
    fun `given a component with no binding, when it composes, then it is the problem`() {
        // Arrange
        val problems = PlacedProblems()
        val bindings = ComponentBindings { bind(FIRST) { } }
        val document = documentOf(
            componentNode(id = LOW_ID, name = FIRST),
            componentNode(id = MIDDLE_ID, name = UNKNOWN),
        )

        // Act
        composeOnce { BoundDocument(document = document, bindings = bindings, problems = problems) }

        // Assert
        assertEquals(expected = UNKNOWN, actual = problems.firstComponent(applied = document.reconciled()))
    }

    @Test
    fun `given another node id at the same place, when a new screen arrives, then remembered state is not shared`() {
        // Arrange
        var nextIdentity = 0
        val identities = mutableListOf<Int>()
        val bindings = ComponentBindings {
            bind(FIRST) {
                val identity = remember { nextIdentity++ }
                identities += identity
            }
        }
        var document by mutableStateOf(documentOf(componentNode(id = LOW_ID, name = FIRST)))

        // Act
        composeAndRecompose(
            content = { BoundDocument(document = document, bindings = bindings, problems = PlacedProblems()) },
            interact = { recompose ->
                document = documentOf(titled(id = MIDDLE_ID, name = FIRST, title = CHANGED_TITLE))
                recompose()
            },
        )

        // Assert
        assertEquals(expected = listOf(0, 1), actual = identities)
    }

    @Test
    fun `given the same node id with new values, when a new screen arrives, then remembered state stays`() {
        // Arrange
        var created = 0
        val read = mutableListOf<String>()
        val bindings = ComponentBindings {
            bind(FIRST) { placed: PlacedComponentScope ->
                remember { created++ }
                read += placed.text(name = PARAMETER)
            }
        }
        var document by mutableStateOf(documentOf(titled(id = LOW_ID, name = FIRST, title = "Old")))

        // Act
        composeAndRecompose(
            content = { BoundDocument(document = document, bindings = bindings, problems = PlacedProblems()) },
            interact = { recompose ->
                document = documentOf(titled(id = LOW_ID, name = FIRST, title = "New"))
                recompose()
            },
        )

        // Assert
        assertEquals(expected = listOf("Old", "New"), actual = read)
        assertEquals(expected = 1, actual = created)
    }

    @Test
    fun `given thousands of components, when one changes, then only its binding composes again`() {
        // Arrange
        largeScreenReads.clear()
        val bindings = ComponentBindings {
            bind(FIRST) { placed -> largeScreenReads += placed.text(name = PARAMETER) }
        }
        val components = List(size = LARGE_SCREEN_COMPONENTS) { index ->
            titled(id = FIRST_ITEM_ID + index, name = FIRST, title = "Item$index")
        }
        var document by mutableStateOf(documentOf(*components.toTypedArray()))
        var firstReads = emptyList<String>()
        val problems = PlacedProblems()

        // Act
        composeAndRecompose(
            content = { BoundDocument(document = document, bindings = bindings, problems = problems) },
            interact = { recompose ->
                firstReads = largeScreenReads.toList()
                largeScreenReads.clear()
                val updated = components.mapIndexed { index, component ->
                    if (index == CHANGED_INDEX) {
                        titled(id = component.id, name = FIRST, title = CHANGED_TITLE)
                    } else {
                        component.copy()
                    }
                }
                document = documentOf(*updated.toTypedArray())
                recompose()
            },
        )

        // Assert
        assertEquals(expected = List(size = LARGE_SCREEN_COMPONENTS) { index -> "Item$index" }, actual = firstReads)
        assertEquals(expected = listOf(CHANGED_TITLE), actual = largeScreenReads)
    }

    private var boxSkippedCompositions = 0

@Composable
    private fun BoxSkippedRenderer(scope: PlacedComponentScope) {
        boxSkippedCompositions++
        scope.textOrNull(name = PARAMETER)
    }

    @Test
    fun `given a component whose box changed, when the document recomposes, then the binding is skipped`() {
        // Arrange
        boxSkippedCompositions = 0
        val bindings = ComponentBindings { bind(FIRST) { scope -> BoxSkippedRenderer(scope = scope) } }
        val initial = componentNode(id = LOW_ID, name = FIRST)
        var document by mutableStateOf(documentOf(initial))

        // Act
        composeAndRecompose(
            content = { BoundDocument(document = document, bindings = bindings, problems = PlacedProblems()) },
            interact = { recompose ->
                document = documentOf(
                    initial.copy(
                        x = initial.x + CHANGED_BOX_OFFSET_DP,
                        y = initial.y + CHANGED_BOX_OFFSET_DP,
                        width = initial.width - CHANGED_BOX_OFFSET_DP,
                        height = initial.height + CHANGED_BOX_OFFSET_DP,
                    ),
                )
                recompose()
            },
        )

        // Assert
        assertEquals(expected = 1, actual = boxSkippedCompositions)
    }
}
