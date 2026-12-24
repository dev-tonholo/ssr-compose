package dev.tonholo.ssrcompose.core.document

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

private const val BEYOND_ANY_POSITION = 100_001f
private const val LAST_POSITION = 100_000f
private const val COLLIDING_PARENTS = 50_000
private const val DOUBLINGS_OF_SLOT_NAMES = 15
private val AMPLE_TIME = 5.seconds

/** The variant that gives the list of [parent] the same hash as each other list, in a key of parent, slot, variant. */
private fun variantOfOneHash(parent: Int) = -961 * parent

/** "Aa" and "BB" have one hash, so every name made of the two has the hash of each other one. */
private fun slotNamesOfOneHash() = (1..DOUBLINGS_OF_SLOT_NAMES).fold(initial = listOf("")) { names, _ ->
    names.flatMap { name -> listOf("${name}Aa", "${name}BB") }
}

class PatchLimitsTest {
    private fun assertRefused(vararg builds: () -> Any) {
        builds.forEach { build -> assertFailsWith<IllegalArgumentException> { build() } }
    }

    private fun removal(at: Int, remove: Int = 1) = Splice(at = at, remove = remove)

    @Test
    fun `given a list entry with no splice and no run, when built, then it is refused`() {
        // Arrange
        val parent = 2

        // Act
        val build = { ChildListPatch(parent = parent) }

        // Assert
        assertRefused(build)
    }

    @Test
    fun `given runs of places that overlap or are out of order, when built, then it is refused`() {
        // Arrange
        val overlapping = listOf(Places(from = 0, y = listOf(1f, 2f)), Places(from = 1, y = listOf(3f)))
        val outOfOrder = listOf(Places(from = 2, y = listOf(1f)), Places(from = 0, y = listOf(2f)))

        // Act
        val builds = arrayOf(
            { ChildListPatch(parent = 2, places = overlapping) },
            { ChildListPatch(parent = 2, places = outOfOrder) },
        )

        // Assert
        assertRefused(*builds)
    }

    @Test
    fun `given two runs of places next to each other, when built, then both are kept`() {
        // Arrange
        val adjacent = listOf(Places(from = 0, y = listOf(1f, 2f)), Places(from = 2, x = listOf(3f)))

        // Act
        val entry = ChildListPatch(parent = 2, places = adjacent)

        // Assert
        assertEquals(expected = adjacent, actual = entry.places)
    }

    @Test
    fun `given a list entry with a slot and a variant, when built, then it is refused`() {
        // Arrange
        val splices = listOf(removal(at = 0))

        // Act
        val build = { ChildListPatch(parent = 2, slot = "content", variant = 0, splices = splices) }

        // Assert
        assertRefused(build)
    }

    @Test
    fun `given entries for different lists of one node, when the patch is built, then it is accepted`() {
        // Arrange
        val splices = listOf(removal(at = 0))
        val lists = listOf(
            ChildListPatch(parent = 2, slot = "header", splices = splices),
            ChildListPatch(parent = 2, slot = "content", splices = splices),
            ChildListPatch(parent = 2, variant = 0, splices = splices),
            ChildListPatch(parent = 2, variant = 1, splices = splices),
            ChildListPatch(parent = 3, splices = splices),
            ChildListPatch(parent = 4, splices = splices),
        )

        // Act
        val patch = DocumentPatch(lists = lists)

        // Assert
        assertEquals(expected = lists, actual = patch.lists)
    }

    @Test
    fun `given two nodes with one id, when the patch is built, then it is refused`() {
        // Arrange
        val nodes = listOf(box(id = 2), box(id = 2, y = 1f))

        // Act
        val build = { DocumentPatch(nodes = nodes) }

        // Assert
        assertRefused(build)
    }

    @Test
    fun `given a node with a child in any list, when the patch is built, then it is refused`() {
        // Arrange
        val child = box(id = 3)
        val parents = listOf(
            box(id = 2, children = listOf(child)),
            switcher(id = 2, variants = listOf(emptyList(), listOf(child))),
            component(id = 2, slots = mapOf("header" to slot(), "content" to slot(nodes = listOf(child)))),
        )

        // Act
        val builds = parents.map { parent -> { DocumentPatch(nodes = listOf(parent)) } }

        // Assert
        assertRefused(*builds.toTypedArray())
    }

    @Test
    fun `given nodes with empty child lists and no list entry, when the patch is built, then it is accepted`() {
        // Arrange
        val nodes = listOf(
            box(id = 2),
            switcher(id = 3, variants = listOf(emptyList(), emptyList())),
            component(id = 4, slots = mapOf("content" to slot())),
        )

        // Act
        val patch = DocumentPatch(nodes = nodes)

        // Assert
        assertEquals(expected = nodes, actual = patch.nodes)
    }

    @Test
    fun `given a splice that starts before the end of the one before, when built, then it is refused`() {
        // Arrange
        val overlapping = listOf(removal(at = 0, remove = 2), removal(at = 1))
        val falling = listOf(removal(at = 4), removal(at = 0))
        val pastTheLargestInt = listOf(removal(at = 3, remove = Int.MAX_VALUE), removal(at = 5))

        // Act
        val builds = listOf(overlapping, falling, pastTheLargestInt).map { splices ->
            { ChildListPatch(parent = 2, splices = splices) }
        }

        // Assert
        assertRefused(*builds.toTypedArray())
    }

    @Test
    fun `given a splice that starts where the one before ends, when built, then it is accepted`() {
        // Arrange
        val splices = listOf(removal(at = 0, remove = 2), removal(at = 2))

        // Act
        val entry = ChildListPatch(parent = 2, splices = splices)

        // Assert
        assertEquals(expected = splices, actual = entry.splices)
    }

    @Test
    fun `given a splice at a negative position, when built, then it is refused`() {
        // Arrange
        val at = -1

        // Act
        val build = { Splice(at = at, remove = 1) }

        // Assert
        assertRefused(build)
    }

    @Test
    fun `given a splice that removes a negative count, when built, then it is refused`() {
        // Arrange
        val insert = listOf(box(id = 3))

        // Act
        val build = { Splice(at = 0, remove = -1, insert = insert) }

        // Assert
        assertRefused(build)
    }

    @Test
    fun `given a splice that removes and inserts nothing, when built, then it is refused`() {
        // Arrange
        val at = 0

        // Act
        val build = { Splice(at = at) }

        // Assert
        assertRefused(build)
    }

    @Test
    fun `given a run from a negative position, when built, then it is refused`() {
        // Arrange
        val y = listOf(0f)

        // Act
        val build = { Places(from = -1, y = y) }

        // Assert
        assertRefused(build)
    }

    @Test
    fun `given a run with no axis, when built, then it is refused`() {
        // Arrange
        val from = 0

        // Act
        val build = { Places(from = from) }

        // Assert
        assertRefused(build)
    }

    @Test
    fun `given a run with an empty axis, when built, then it is refused`() {
        // Arrange
        val none = emptyList<Float>()

        // Act
        val builds = arrayOf({ Places(from = 0, x = none) }, { Places(from = 0, y = none) })

        // Assert
        assertRefused(*builds)
    }

    @Test
    fun `given a run whose axes differ in length, when built, then it is refused`() {
        // Arrange
        val x = listOf(0f, 1f)

        // Act
        val build = { Places(from = 0, x = x, y = listOf(0f)) }

        // Assert
        assertRefused(build)
    }

    @Test
    fun `given a run with a number no node can have, when built, then it is refused`() {
        // Arrange
        val wrong = listOf(Float.NaN, Float.POSITIVE_INFINITY, BEYOND_ANY_POSITION, -BEYOND_ANY_POSITION)

        // Act
        val builds = wrong.flatMap { number ->
            listOf({ Places(from = 0, x = listOf(0f, number)) }, { Places(from = 0, y = listOf(number)) })
        }

        // Assert
        assertRefused(*builds.toTypedArray())
    }

    @Test
    fun `given a run with the farthest positions a node can have, when built, then it is accepted`() {
        // Arrange
        val farthest = listOf(-LAST_POSITION, LAST_POSITION)

        // Act
        val run = Places(from = 0, x = farthest, y = farthest)

        // Assert
        assertEquals(expected = farthest, actual = run.y)
    }

    private val card = component(id = 3, slots = mapOf("content" to slot(nodes = listOf(text(id = 4)))))

    private val pages = switcher(id = 5, variants = listOf(emptyList(), emptyList(), listOf(text(id = 6))))

    private val document = documentOf(box(id = 2, children = listOf(text(id = 7))), card, pages)

    private fun assertDoNotFit(vararg patches: DocumentPatch) {
        patches.forEach { patch ->
            assertFailsWith<PatchDoesNotFitException>(message = "$patch") { document.patched(patch = patch) }
        }
    }

    private fun listing(parent: Int, slot: String? = null, variant: Int? = null) = DocumentPatch(
        lists = listOf(
            ChildListPatch(
                parent = parent,
                slot = slot,
                variant = variant,
                splices = listOf(Splice(at = 0, insert = listOf(text(id = 8)))),
            ),
        ),
    )

    @Test
    fun `given a node the base lacks, when it is in nodes, then the patch does not fit`() {
        // Arrange
        val unknown = text(id = 99)

        // Act
        val patch = DocumentPatch(nodes = listOf(unknown))

        // Assert
        assertDoNotFit(patch)
    }

    @Test
    fun `given a parent the base lacks, when lists names it, then the patch does not fit`() {
        // Arrange
        val parent = 99

        // Act
        val patch = listing(parent = parent)

        // Assert
        assertDoNotFit(patch)
    }

    @Test
    fun `given a list the node does not have, when lists names it, then the patch does not fit`() {
        // Arrange
        val textNode = 7

        // Act
        val patches = arrayOf(
            listing(parent = textNode),
            listing(parent = 2, slot = "content"),
            listing(parent = 2, variant = 0),
            listing(parent = 3),
            listing(parent = 3, slot = "footer"),
            listing(parent = 3, variant = 0),
            listing(parent = 5),
            listing(parent = 5, variant = 3),
            listing(parent = 5, variant = -1),
        )

        // Assert
        assertDoNotFit(*patches)
    }

    @Test
    fun `given a run past the end of its list, when applied, then the patch does not fit`() {
        // Arrange
        val runs = listOf(
            Places(from = 3, y = listOf(0f)),
            Places(from = 2, y = listOf(0f, 1f)),
            Places(from = Int.MAX_VALUE, y = listOf(0f)),
        )

        // Act
        val patches = runs.map { run ->
            DocumentPatch(lists = listOf(ChildListPatch(parent = ROOT_NODE_ID, places = listOf(run))))
        }

        // Assert
        assertDoNotFit(*patches.toTypedArray())
    }

    @Test
    fun `given a removed node, when nodes or lists still changes it, then the patch does not fit`() {
        // Arrange
        val cut = removing(parent = ROOT_NODE_ID, at = 1)

        // Act
        val patches = arrayOf(
            cut.copy(nodes = listOf(card.copy(slots = mapOf("content" to slot())))),
            cut.copy(nodes = listOf(text(id = 4, label = "new"))),
            DocumentPatch(lists = cut.lists + listing(parent = 3, slot = "content").lists),
        )

        // Assert
        assertDoNotFit(*patches)
    }

    @Test
    fun `given one id inserted twice, when applied, then the patch does not fit`() {
        // Arrange
        val twice = text(id = 8)

        // Act
        val patches = arrayOf(
            inserting(parent = 2, twice, twice),
            inserting(parent = 2, box(id = 8, children = listOf(twice))),
            DocumentPatch(lists = inserting(parent = 2, twice).lists + listing(parent = 5, variant = 0).lists),
        )

        // Assert
        assertDoNotFit(*patches)
    }

    @Test
    fun `given a click without its variant, when a patch brings it, then the patch does not fit`() {
        // Arrange
        val missingSwitcher = text(id = 8, click = Click.Local(switcher = 99, variant = 0))
        val missingVariant = text(id = 8, click = Click.Local(switcher = 5, variant = 3))
        val notASwitcher = text(id = 8, click = Click.Local(switcher = 3, variant = 0))

        // Act
        val patches = arrayOf(
            inserting(parent = 2, missingSwitcher),
            inserting(parent = 2, missingVariant),
            inserting(parent = 2, notASwitcher),
            DocumentPatch(nodes = listOf(text(id = 7, click = Click.Local(switcher = 99, variant = 0)))),
        )

        // Assert
        assertDoNotFit(*patches)
    }

    @Test
    fun `given a removed variant a click names, when applied, then the patch does not fit`() {
        // Arrange
        val tab = text(id = 7, click = Click.Local(switcher = 5, variant = 2))
        val clicked = document.patched(patch = DocumentPatch(nodes = listOf(tab)))

        // Act
        val shrunk = DocumentPatch(nodes = listOf(pages.copy(variants = listOf(emptyList(), emptyList()))))

        // Assert
        assertFailsWith<PatchDoesNotFitException> { clicked.patched(patch = shrunk) }
    }

    @Test
    fun `given list entries of one hash for many parents, when built, then it takes ample time at most`() {
        // Arrange
        val cut = listOf(removal(at = 0))
        val lists = (1..COLLIDING_PARENTS).map { parent ->
            ChildListPatch(parent = parent, variant = variantOfOneHash(parent = parent), splices = cut)
        }

        // Act
        val elapsed = measureTime { DocumentPatch(lists = lists) }

        // Assert
        assertTrue(actual = elapsed < AMPLE_TIME, message = "Took $elapsed")
    }

    @Test
    fun `given many slot names of one hash, when patched, then it takes ample time at most`() {
        // Arrange
        val names = slotNamesOfOneHash()
        val card = component(id = 2, slots = names.associateWith { slot() })
        val indexed = IndexedDocument.of(document = documentOf(card))

        // Act
        val elapsed = measureTime {
            val lists = names.mapIndexed { index, name ->
                val insert = listOf(text(id = index + 3))
                ChildListPatch(parent = 2, slot = name, splices = listOf(Splice(at = 0, insert = insert)))
            }
            indexed.patched(patch = DocumentPatch(lists = lists))
        }

        // Assert
        assertTrue(actual = elapsed < AMPLE_TIME, message = "Took $elapsed")
    }
}
