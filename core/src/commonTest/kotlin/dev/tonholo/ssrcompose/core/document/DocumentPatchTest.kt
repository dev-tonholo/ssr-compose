package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.testing.RandomDocuments
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val RANDOM_RUNS = 600
private const val BOXES_AROUND_THE_LIMIT = 4
private const val FEWEST_BOXES = 57
private const val BOXES_TO_AN_INSERT_ONE_LEVEL_UNDER = 60
private const val BOXES_TO_A_VALUE_ON_THE_LIMIT = 59

class DocumentPatchTest {
    @Test
    fun `given two entries for one child list, when built, then it is refused`() {
        // Arrange
        val removal = listOf(Splice(at = 0, remove = 1))
        val run = listOf(Places(from = 0, y = listOf(0f)))
        val lists = listOf(null to null, "content" to null, null to 1)

        // Act
        val builds = lists.map { [slot, variant] ->
            val cut = ChildListPatch(parent = 2, slot = slot, variant = variant, splices = removal)
            val move = ChildListPatch(parent = 2, slot = slot, variant = variant, places = run)
            return@map { DocumentPatch(lists = listOf(cut, move)) }
        }

        // Assert
        builds.forEach { build -> assertFailsWith<IllegalArgumentException> { build() } }
    }

    private fun assertDoesNotFit(document: ScreenDocument, patch: DocumentPatch) {
        assertFailsWith<PatchDoesNotFitException> { document.patched(patch = patch) }
    }

    @Test
    fun `given a random document and a patch, when applied, then it equals the whole document`() {
        // Arrange
        val cases = (1..RANDOM_RUNS).map { seed ->
            val maker = RandomDocuments(seed = seed)
            val base = maker.document()
            base to maker.changed(base = base)
        }

        // Act
        val applied = cases.map { [base, change] -> base.patched(patch = change.patch) }

        // Assert
        cases.zip(other = applied).forEachIndexed { index, [case, document] ->
            val whole = case.second.result
            assertEquals(expected = whole, actual = document, message = "seed ${index + 1}")
            assertEquals(expected = whole.slotNames(), actual = document.slotNames(), message = "seed ${index + 1}")
        }
    }

    @Test
    fun `given a patch of one text, when applied, then every other node is the same object`() {
        // Arrange
        val card = component(id = 4, slots = mapOf("content" to slot(nodes = listOf(text(id = 5)))))
        val row = box(id = 3, children = listOf(card))
        val base = IndexedDocument.of(document = documentOf(scroll(id = 2, children = listOf(row, text(id = 6)))))

        // Act
        val patched = base.patched(patch = DocumentPatch(nodes = listOf(text(id = 6, label = "new")))).indexed

        // Assert
        listOf(3, 4, 5).forEach { id ->
            assertSame(expected = base.nodesById[id], actual = patched.nodesById[id])
        }
        val children = (patched.nodesById[2] as DocumentNode.Scroll).children
        assertSame(expected = row, actual = children.first())
    }

    @Test
    fun `given an inserted id the base has, when applied, then the patch does not fit`() {
        // Arrange
        val base = documentOf(box(id = 2), text(id = 3))

        // Act
        val patch = inserting(parent = 2, text(id = 3))

        // Assert
        assertDoesNotFit(document = base, patch = patch)
    }

    @Test
    fun `given a removed switcher a click names, when applied, then the patch does not fit`() {
        // Arrange
        val tab = text(id = 2, click = Click.Local(switcher = 3, variant = 1))
        val base = documentOf(tab, switcher(id = 3, variants = listOf(emptyList(), emptyList())))

        // Act
        val patch = removing(parent = ROOT_NODE_ID, at = 1)

        // Assert
        assertDoesNotFit(document = base, patch = patch)
    }

    @Test
    fun `given an insert one level under the limit, when it adds two, then the patch does not fit`() {
        // Arrange
        val base = holderDocument(boxes = BOXES_TO_AN_INSERT_ONE_LEVEL_UNDER, underSwitcher = false)
        val oneUnder = base.patched(patch = inserting(parent = HOLDER_ID, box(id = 3)))
        val twoLevelsDeeper = box(id = 3, children = listOf(box(id = 4)))

        // Act
        val patch = inserting(parent = HOLDER_ID, twoLevelsDeeper)

        // Assert
        assertTrue(actual = wholeScreenReads(document = oneUnder))
        assertDoesNotFit(document = base, patch = patch)
    }

    @Test
    fun `given a document at the nesting limit, when built by a patch, then the codec can read it whole`() {
        // Arrange
        val card = component(id = 3, slots = mapOf("content" to slot(nodes = listOf(box(id = 4)))))
        val bases = (FEWEST_BOXES - BOXES_AROUND_THE_LIMIT..FEWEST_BOXES + BOXES_AROUND_THE_LIMIT)
            .flatMap { boxes -> listOf(false, true).map { holderDocument(boxes = boxes, underSwitcher = it) } }

        // Act
        val built = bases.mapNotNull { base ->
            try {
                base.patched(patch = inserting(parent = HOLDER_ID, card))
            } catch (_: PatchDoesNotFitException) {
                null
            }
        }

        // Assert
        assertTrue(actual = built.isNotEmpty() && built.size < bases.size)
        assertEquals(expected = emptyList(), actual = built.filterNot { wholeScreenReads(document = it) })
    }

    @Test
    fun `given a child outside its switcher's largest size, when applied, then the patch does not fit`() {
        // Arrange
        val inVariant = box(id = 3, children = listOf(text(id = 4)))
        val base = documentOf(switcher(id = 2, variants = listOf(listOf(inVariant), emptyList())))
        val lower = ChildListPatch(parent = 2, variant = 0, places = listOf(Places(from = 0, y = listOf(1f))))

        // Act
        val patch = DocumentPatch(lists = listOf(lower))

        // Assert
        assertDoesNotFit(document = base, patch = patch)
    }

    @Test
    fun `given a node of another kind, when it is in nodes, then the patch does not fit`() {
        // Arrange
        val base = documentOf(text(id = 2))

        // Act
        val patch = DocumentPatch(nodes = listOf(box(id = 2)))

        // Assert
        assertDoesNotFit(document = base, patch = patch)
    }

    @Test
    fun `given a splice past the end, when applied, then the patch does not fit`() {
        // Arrange
        val base = documentOf(text(id = 2), text(id = 3), text(id = 4))
        val patches = listOf(
            inserting(parent = ROOT_NODE_ID, text(id = 5), at = 4),
            removing(parent = ROOT_NODE_ID, at = 2, remove = 2),
            removing(parent = ROOT_NODE_ID, at = 3, remove = Int.MAX_VALUE),
        )

        // Act
        val failures = patches.map { patch -> { assertDoesNotFit(document = base, patch = patch) } }

        // Assert
        failures.forEach { check -> check() }
    }

    @Test
    fun `given a slot and a variant the base has not, when lists fills them, then their nodes are there`() {
        // Arrange
        val card = component(id = 2)
        val pages = switcher(id = 3, variants = listOf(emptyList(), emptyList()))
        val base = documentOf(card, pages)
        val patch = DocumentPatch(
            nodes = listOf(
                card.copy(slots = mapOf("content" to slot())),
                pages.copy(variants = listOf(emptyList(), emptyList(), emptyList())),
            ),
            lists = listOf(
                ChildListPatch(parent = 2, slot = "content", splices = listOf(Splice(0, insert = listOf(text(4))))),
                ChildListPatch(parent = 3, variant = 2, splices = listOf(Splice(0, insert = listOf(text(5))))),
            ),
        )

        // Act
        val document = base.patched(patch = patch)

        // Assert
        val expected = documentOf(
            card.copy(slots = mapOf("content" to slot(nodes = listOf(text(id = 4))))),
            pages.copy(variants = listOf(emptyList(), emptyList(), listOf(text(id = 5)))),
        )
        assertEquals(expected = expected, actual = document)
    }

    @Test
    fun `given a slot and a variant that nodes takes away, when lists names them, then the patch does not fit`() {
        // Arrange
        val card = component(id = 2, slots = mapOf("content" to slot(nodes = listOf(text(id = 4)))))
        val pages = switcher(id = 3, variants = listOf(emptyList(), emptyList(), listOf(text(id = 5))))
        val base = documentOf(card, pages)
        val cut = listOf(Splice(at = 0, remove = 1))
        val patches = listOf(
            DocumentPatch(
                nodes = listOf(card.copy(slots = emptyMap())),
                lists = listOf(ChildListPatch(parent = 2, slot = "content", splices = cut)),
            ),
            DocumentPatch(
                nodes = listOf(pages.copy(variants = listOf(emptyList(), emptyList()))),
                lists = listOf(ChildListPatch(parent = 3, variant = 2, splices = cut)),
            ),
        )

        // Act
        val failures = patches.map { patch -> { assertDoesNotFit(document = base, patch = patch) } }

        // Assert
        failures.forEach { check -> check() }
    }

    @Test
    fun `given a moved subtree with two slots swapped in it, when applied, then the slots are in the new order`() {
        // Arrange
        val header = "header" to slot()
        val content = "content" to slot()
        val row = box(id = 3, children = listOf(component(id = 4, slots = mapOf(header, content))))
        val swapped = box(id = 3, children = listOf(component(id = 4, slots = mapOf(content, header))))
        val base = documentOf(box(id = 2, children = listOf(row)), box(id = 5))
        val patch = DocumentPatch(
            lists = removing(parent = 2).lists + inserting(parent = 5, swapped).lists,
        )

        // Act
        val document = base.patched(patch = patch)

        // Assert
        assertEquals(expected = listOf(4 to listOf("content", "header")), actual = document.slotNames())
    }

    @Test
    fun `given a deep component, when nodes alone gives it a value one level too deep, then it does not fit`() {
        // Arrange
        val card = component(id = HOLDER_ID)
        val base = holderDocument(boxes = BOXES_TO_A_VALUE_ON_THE_LIMIT, underSwitcher = true, holder = card)
        val onTheLimit = base.patched(patch = valued(card = card, value = DataValue.None))

        // Act
        val tooDeep = valued(card = card, value = DataValue.ListValue(items = emptyList()))

        // Assert
        assertTrue(actual = wholeScreenReads(document = onTheLimit))
        assertDoesNotFit(document = base, patch = tooDeep)
    }

    @Test
    fun `given a variant that goes away, when its node moves to another variant, then the patch fits`() {
        // Arrange
        val moving = box(id = 7, children = listOf(text(id = 8)))
        val pages = switcher(id = 2, variants = listOf(listOf(text(id = 5)), listOf(text(id = 6)), listOf(moving)))
        val base = documentOf(pages)
        val replaced = Splice(at = 0, remove = 1, insert = listOf(moving))
        val patch = DocumentPatch(
            nodes = listOf(pages.copy(variants = listOf(emptyList(), emptyList()))),
            lists = listOf(ChildListPatch(parent = 2, variant = 1, splices = listOf(replaced))),
        )

        // Act
        val document = base.patched(patch = patch)

        // Assert
        val expected = documentOf(pages.copy(variants = listOf(listOf(text(id = 5)), listOf(moving))))
        assertEquals(expected = expected, actual = document)
    }

    @Test
    fun `given a slot that goes away, when its node moves to another slot, then the patch fits`() {
        // Arrange
        val moving = box(id = 4, children = listOf(text(id = 5)))
        val card = component(id = 2, slots = mapOf("header" to slot(listOf(moving)), "content" to slot()))
        val base = documentOf(card)
        val patch = DocumentPatch(
            nodes = listOf(card.copy(slots = mapOf("content" to slot()))),
            lists = listOf(
                ChildListPatch(parent = 2, slot = "content", splices = listOf(Splice(0, insert = listOf(moving)))),
            ),
        )

        // Act
        val document = base.patched(patch = patch)

        // Assert
        val expected = documentOf(card.copy(slots = mapOf("content" to slot(nodes = listOf(moving)))))
        assertEquals(expected = expected, actual = document)
    }

    private fun valued(card: DocumentNode.Component, value: DataValue) =
        DocumentPatch(nodes = listOf(card.copy(values = mapOf("items" to value))))
}
