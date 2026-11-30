package dev.tonholo.ssrcompose.producer.testing

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import kotlin.test.assertIs

private const val REPORTED_SIZE_DP = 300f

internal fun ScreenFrame.sent(): ScreenFrame.Sent = assertIs<ScreenFrame.Sent>(value = this)

/** The one component called [name] that the frame's document holds, in any slot. */
internal fun ScreenFrame.component(name: String): DocumentNode.Component =
    sent().document.root.components().single { component -> component.name == name }

/** A report that the component called [name] measures [width] by [height] and shows [slots]. */
internal fun ScreenFrame.reportOf(
    name: String,
    width: Float,
    height: Float,
    slots: Map<String, SlotSpace> = emptyMap(),
): Measurement = Measurement(id = component(name = name).id, width = width, height = height, slots = slots)

internal fun ScreenFrame.unmeasuredNames(): List<String> =
    sent().document.root.components().filterNot { component -> component.measured }.map { component -> component.name }

/**
 * Reports, as an app that shows every slot would, each component the frame says is not measured: its [REPORTED_SIZE_DP]
 * square, and a space of the same square for each slot. It leaves out the components named in [except].
 */
internal fun LiveScreen.reportUnmeasured(frame: ScreenFrame, except: Set<String> = emptySet()) {
    val unmeasured = frame.sent().document.root.components()
        .filterNot { component -> component.measured || component.name in except }
    measured(
        revision = frame.sent().revision,
        components = unmeasured.map { component ->
            Measurement(
                id = component.id,
                width = REPORTED_SIZE_DP,
                height = REPORTED_SIZE_DP,
                slots = component.slots.mapValues { _ ->
                    SlotSpace(maxWidth = REPORTED_SIZE_DP, maxHeight = REPORTED_SIZE_DP)
                },
            )
        },
    )
}

internal fun DocumentNode.components(): List<DocumentNode.Component> = when (this) {
    is DocumentNode.Text -> emptyList()
    is DocumentNode.Box -> children.flatMap { it.components() }
    is DocumentNode.Scroll -> children.flatMap { it.components() }
    is DocumentNode.Switcher -> variants.flatten().flatMap { it.components() }
    is DocumentNode.Component -> listOf(this) + slots.values.flatMap { slot ->
        slot.nodes.flatMap { it.components() }
    }
}
