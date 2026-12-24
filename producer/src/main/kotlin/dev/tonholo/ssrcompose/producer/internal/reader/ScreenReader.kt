package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.producer.ConsumerFonts
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHoleKey
import dev.tonholo.ssrcompose.producer.internal.hole.HoleCall
import dev.tonholo.ssrcompose.producer.internal.hole.HoleInfo
import dev.tonholo.ssrcompose.producer.internal.hole.SlotKey
import dev.tonholo.ssrcompose.producer.internal.hole.holeCalls
import dev.tonholo.ssrcompose.producer.internal.hole.toHoleMeasurementOrNull
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherKey
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherToken

private const val ROOT_SLOT_LEVEL = 1

/**
 * Reads what a scene composed, measured and placed into a positioned document, from the unmerged semantics trees
 * under [roots], one per window. A screen that opens a popup or a dialog has several, and is not sendable. A node with
 * nothing to draw, no click and no semantics is left out, and its children are placed in the node it would have been
 * sent in. A switcher is sent with every variant. A click on a box or a text that is not disabled is sent as a remote
 * click, or as a local one for a `switchTo`; a scroll or an app component sends none. A hole at any depth from a bridge
 * of a version other than [catalogVersion] gives [ScreenRead.OtherCatalog].
 *
 * A text must have been laid out by `ScaledBasicText` on [fontScaleCurve] at [density].
 */
internal fun readScreen(
    roots: List<SemanticsNode>,
    density: Density,
    fontScaleCurve: FontScaleCurve,
    catalogVersion: CatalogVersion,
    measuringContext: Long,
    fonts: ConsumerFonts,
    isMeasured: (id: Int, input: ComponentInput) -> Boolean,
): ScreenReading {
    val holes = holeCalls(roots = roots).withNestedCalls().toList()
    val outcome = try {
        holes.findOtherCatalog(session = catalogVersion) ?: NodeReader(
            density = density,
            fontScaleCurve = fontScaleCurve,
            measuringContext = measuringContext,
            fonts = fonts,
            isMeasured = isMeasured,
        ).readDocument(roots = roots, holes = holes)
    } catch (refusal: NotSendableException) {
        ScreenRead.NotSendable(reason = refusal.reason, detail = refusal.detail)
    }
    return ScreenReading(outcome = outcome, markedHoles = holes.mapNotNull { call -> call.markedHole })
}

private fun NodeReader.readDocument(roots: List<SemanticsNode>, holes: List<HoleCall>): ScreenRead.Document {
    holes.refuseTooManyComponents()
    val root = roots.singleOrNull() ?: refuse(reason = NotSendableReason.SeveralWindows)
    val rootBox = readRoot(root = root)
    if (holes.any { call -> call.markedHole != null }) {
        refuse(reason = NotSendableReason.ComponentIntrinsicSize)
    }
    return ScreenRead.Document(document = ScreenDocument(root = rootBox), components = components)
}

private class NodeReader(
    private val density: Density,
    private val fontScaleCurve: FontScaleCurve,
    private val measuringContext: Long,
    private val fonts: ConsumerFonts,
    private val isMeasured: (id: Int, input: ComponentInput) -> Boolean,
) {
    val components: MutableList<ReadComponent> = mutableListOf()
    private var switcherIds: Lazy<Map<SwitcherToken, Int>> = lazyOf(value = emptyMap())

    fun readRoot(root: SemanticsNode): DocumentNode.Box {
        val box = root.ownBox()
        switcherIds = lazy(mode = LazyThreadSafetyMode.NONE) { root.switcherIds(density = density) }
        return box.toBox(
            id = root.id,
            parent = box,
            children = readChildren(node = root, parent = box, level = ROOT_SLOT_LEVEL, inUnspacedSlot = false),
        )
    }

    private fun readChildren(
        node: SemanticsNode,
        parent: NodeBox,
        level: Int,
        inUnspacedSlot: Boolean,
    ): List<DocumentNode> =
        node.children.flatMap { child ->
            read(node = child, parent = parent, level = level, inUnspacedSlot = inUnspacedSlot)
        }

    private fun read(
        node: SemanticsNode,
        parent: NodeBox,
        level: Int,
        inUnspacedSlot: Boolean,
    ): List<DocumentNode> {
        if (!node.layoutInfo.isPlaced) return emptyList()
        val modifiers = node.inspectedModifiers()
        node.refuseUnsupported(modifiers = modifiers)
        modifiers.refuseGraphicsLayers()
        modifiers.refuseSeveralClicks()
        node.refuseTransformedLayout()
        val decorated = modifiers.readDecoration(density = density)
        val scrolls = modifiers.named(SCROLL_MODIFIER)
        node.refuseUnsupportedScrolls(scrolls = scrolls)
        val scroll = scrolls.singleOrNull()
        val switcher = node.config.getOrNull(SwitcherKey)
        return when {
            switcher != null -> {
                node.refuseSwitcherModifier(isDecorated = decorated != null, isScrolled = scroll != null)
                listOf(
                    node.readSwitcher(switcher = switcher, parent = parent, density = density.density) { variant, box ->
                        readChildren(node = variant, parent = box, level = level, inUnspacedSlot = inUnspacedSlot)
                    },
                )
            }
            ComponentHoleKey in node.config -> listOf(
                node.readComponentIn(parent = parent, level = level, inUnspacedSlot = inUnspacedSlot),
            )
            SemanticsProperties.Text in node.config -> listOf(node.readTextIn(parent = parent, decorated = decorated))
            scroll != null -> listOf(
                node.readScrollIn(
                    parent = parent,
                    scroll = scroll,
                    decorated = decorated,
                    level = level,
                    inUnspacedSlot = inUnspacedSlot,
                ),
            )
            decorated != null || node.isSent() -> listOf(
                node.readBoxIn(
                    parent = parent,
                    decorated = decorated,
                    level = level,
                    inUnspacedSlot = inUnspacedSlot,
                ),
            )
            else -> readChildren(node = node, parent = parent, level = level, inUnspacedSlot = inUnspacedSlot)
        }
    }

    private fun SemanticsNode.readComponentIn(
        parent: NodeBox,
        level: Int,
        inUnspacedSlot: Boolean,
    ): DocumentNode.Component {
        val info = config[ComponentHoleKey]
        val constraints = info.hole.constraints ?: Constraints()
        val reportedSlots = info.reportedSlots(density = density)
        val slotContents = readSlots(reportedSlots = reportedSlots, level = level, inUnspacedSlot = inUnspacedSlot)
        val input = buildComponentInput(info = info, constraints = constraints, slotContents = slotContents)
        val measured = isMeasured(id, input)
        components.add(
            ReadComponent(
                id = id,
                input = input,
                hole = info.hole,
                level = level,
                inUnspacedSlot = inUnspacedSlot,
            ),
        )
        val placement = ownBox().placedIn(parent = parent, density = density.density)
        return documentValue {
            DocumentNode.Component(
                id = id,
                x = placement.x,
                y = placement.y,
                width = placement.width,
                height = placement.height,
                maxWidth = input.maxWidth,
                maxHeight = input.maxHeight,
                name = info.name,
                values = info.values,
                callbacks = emptyMap(),
                slots = slotContents,
                minWidth = input.minWidth,
                minHeight = input.minHeight,
                measured = measured,
            )
        }
    }

    private fun SemanticsNode.readSlots(
        reportedSlots: Map<String, Constraints>,
        level: Int,
        inUnspacedSlot: Boolean,
    ): Map<String, SlotContent> = buildMap {
        children.forEach { child ->
            val slotName = child.config.getOrNull(key = SlotKey) ?: return@forEach
            val space = reportedSlots[slotName]
            val slotBox = child.ownBox()
            val slotNodes = readChildren(
                node = child,
                parent = slotBox,
                level = level + 1,
                inUnspacedSlot = inUnspacedSlot || space == null,
            )
            val slotContent = if (space == null) {
                SlotContent(width = 0f, height = 0f, space = null, nodes = emptyList())
            } else {
                documentValue {
                    SlotContent(
                        width = slotBox.size.width / density.density,
                        height = slotBox.size.height / density.density,
                        space = space.toSlotSpace(density = density.density),
                        nodes = slotNodes,
                    )
                }
            }
            put(key = slotName, value = slotContent)
        }
    }

    private fun buildComponentInput(
        info: HoleInfo,
        constraints: Constraints,
        slotContents: Map<String, SlotContent>,
    ): ComponentInput = ComponentInput(
        name = info.name,
        values = info.values,
        callbacks = emptyMap(),
        minWidth = constraints.minWidth / density.density,
        maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth / density.density else null,
        minHeight = constraints.minHeight / density.density,
        maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight / density.density else null,
        slots = slotContents.mapValues { [_, slot] -> SlotSize(width = slot.width, height = slot.height) },
        measuringContext = measuringContext,
    )

    private fun Constraints.toSlotSpace(density: Float): SlotSpace = documentValue {
        SlotSpace(
            minWidth = minWidth / density,
            maxWidth = if (hasBoundedWidth) maxWidth / density else null,
            minHeight = minHeight / density,
            maxHeight = if (hasBoundedHeight) maxHeight / density else null,
        )
    }

    private fun SemanticsNode.readTextIn(parent: NodeBox, decorated: DecoratedBox?): DocumentNode.Text {
        if (decorated != null) refuse(reason = NotSendableReason.TextWithDecoration)
        return readText(
            placement = ownBox().placedIn(parent = parent, density = density.density),
            fontScaleCurve = fontScaleCurve,
            density = density,
            fonts = fonts,
        ).copy(click = readClick(switcherIds = switcherIds))
    }

    private fun SemanticsNode.readScrollIn(
        parent: NodeBox,
        scroll: InspectedModifier,
        decorated: DecoratedBox?,
        level: Int,
        inUnspacedSlot: Boolean,
    ): DocumentNode.Scroll {
        if (decorated != null) refuse(reason = NotSendableReason.ScrollWithDecoration)
        val box = scroll.coordinates.toNodeBox()
        val content = scroll.contentBox(node = this)
        return scroll.readScroll(
            id = id,
            placement = box.placedIn(parent = parent, density = density.density),
            content = content,
            density = density.density,
            children = readChildren(
                node = this,
                parent = content,
                level = level,
                inUnspacedSlot = inUnspacedSlot,
            ),
        )
    }

    private fun SemanticsNode.readBoxIn(
        parent: NodeBox,
        decorated: DecoratedBox?,
        level: Int,
        inUnspacedSlot: Boolean,
    ): DocumentNode.Box {
        val box = decorated?.box ?: ownBox()
        val sent = box.toBox(
            id = id,
            parent = parent,
            children = readChildren(node = this, parent = box, level = level, inUnspacedSlot = inUnspacedSlot),
        )
        val semantics = readSemantics()
        val click = readClick(switcherIds = switcherIds)
        return documentValue { sent.copy(decoration = decorated?.decoration, click = click, semantics = semantics) }
    }

    private fun NodeBox.toBox(id: Int, parent: NodeBox, children: List<DocumentNode>): DocumentNode.Box {
        val placement = placedIn(parent = parent, density = density.density)
        return documentValue {
            DocumentNode.Box(
                id = id,
                x = placement.x,
                y = placement.y,
                width = placement.width,
                height = placement.height,
                children = children,
            )
        }
    }
}

internal fun HoleInfo.reportedSlots(density: Density): Map<String, Constraints> =
    hole.measurement?.toHoleMeasurementOrNull(density = density)?.slots.orEmpty()

private fun SemanticsNode.isSent(): Boolean = SemanticsActions.OnClick in config || readSemantics() != null

private fun SemanticsNode.refuseUnsupportedScrolls(scrolls: List<InspectedModifier>) {
    if (scrolls.size > 1) refuse(reason = NotSendableReason.SeveralScrolls)
    if (scrolls.isNotEmpty() && SemanticsProperties.Text in config) refuse(reason = NotSendableReason.TextWithScroll)
}

private fun SemanticsNode.refuseUnsupported(modifiers: List<InspectedModifier>) {
    if (SemanticsProperties.EditableText in config || SemanticsActions.SetText in config) {
        refuse(reason = NotSendableReason.TextField)
    }
    if (SemanticsProperties.IndexForKey in config) refuse(reason = NotSendableReason.LazyList)
    val image = modifiers.named(PAINT_MODIFIER).isNotEmpty() || config.getOrNull(SemanticsProperties.Role) == Role.Image
    if (image) refuse(reason = NotSendableReason.Image)
}
