package dev.tonholo.ssrcompose.core.testing

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.Decoration
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import kotlin.random.Random

private const val MAX_SIZE_DP = 300

/** Edits of the fields of one node. */
internal class FieldEdits(private val random: Random) : RandomEditGroup {
    override val all: List<RandomEdit> =
        listOf(::changeContent, ::changeSize, ::flipMeasured, ::changeSlotSize, ::changeSlotSpace)

    private fun changeContent(root: EditableNode): Boolean {
        val node = root.subtree().random(random = random)
        node.change(fields = withOtherContent(node = node.own))
        return true
    }

    private fun changeSize(root: EditableNode): Boolean {
        val node = root.subtree().random(random = random)
        val width = size()
        val height = size()
        node.change(
            fields = when (val own = node.own) {
                is DocumentNode.Box -> own.copy(width = width, height = height)
                is DocumentNode.Text -> own.copy(width = width, height = height)
                is DocumentNode.Scroll -> own.copy(width = width, height = height)
                is DocumentNode.Switcher -> own.copy(width = width, height = height)
                is DocumentNode.Component -> own.copy(width = width, height = height)
            },
        )
        return true
    }

    private fun flipMeasured(root: EditableNode): Boolean {
        val node = root.subtree().filter { it.own is DocumentNode.Component }.randomOrNull(random = random)
        val component = node?.own as? DocumentNode.Component ?: return false
        node.change(fields = component.copy(measured = !component.measured))
        return true
    }

    private fun changeSlotSize(root: EditableNode): Boolean =
        changeSlot(root = root) { slot -> slot.copy(width = size(), height = size()) }

    private fun changeSlotSpace(root: EditableNode): Boolean =
        changeSlot(root = root) { slot -> slot.copy(space = SlotSpace(maxWidth = size(), maxHeight = null)) }

    private fun changeSlot(root: EditableNode, changed: (SlotContent) -> SlotContent): Boolean {
        val node = root.subtree()
            .filter { (it.own as? DocumentNode.Component)?.slots?.isNotEmpty() == true }
            .randomOrNull(random = random)
        val component = node?.own as? DocumentNode.Component ?: return false
        val name = component.slots.keys.random(random = random)
        val slot = changed(component.slots.getValue(key = name))
        node.change(fields = component.copy(slots = component.slots + (name to slot)))
        return true
    }

    private fun size(): Float = random.nextInt(from = 1, until = MAX_SIZE_DP).toFloat()

    private fun withOtherContent(node: DocumentNode): DocumentNode = when (node) {
        is DocumentNode.Box ->
            node.copy(decoration = if (node.decoration == null) Decoration(background = BLACK) else null)
        is DocumentNode.Text -> node.copy(text = "${node.text}!")
        is DocumentNode.Scroll -> node.copy(contentHeight = node.contentHeight + 1f)
        is DocumentNode.Switcher -> node.copy(selected = (node.selected + 1) % node.variants.size)
        is DocumentNode.Component ->
            node.copy(values = node.values + ("edited" to DataValue.WholeNumber(value = random.nextLong())))
    }
}
