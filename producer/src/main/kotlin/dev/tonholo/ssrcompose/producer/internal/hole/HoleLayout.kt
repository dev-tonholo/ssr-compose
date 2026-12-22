package dev.tonholo.ssrcompose.producer.internal.hole

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.semantics
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.producer.RemoteAction1

/**
 * Lays out an app component as a hole measured on the device, composing each non-null slot inside a [SlotLayout].
 */
@Composable
internal fun HoleLayout(
    catalogVersion: CatalogVersion,
    name: String,
    modifier: Modifier = Modifier,
    values: Map<String, DataValue?> = emptyMap(),
    actions: Map<String, RemoteAction1<String>?> = emptyMap(),
    slots: Map<String, (@Composable () -> Unit)?> = emptyMap(),
    hole: ComponentHole = remember { ComponentHole() },
) {
    val givenValues = values.withoutOmitted()
    val givenActions = actions.withoutOmitted()
    val givenSlots = slots.withoutOmitted()
    val sceneSize = LocalWindowInfo.current.containerSize
    val sceneDensity = LocalSceneDensity.current ?: LocalDensity.current
    val info = remember(name, catalogVersion, givenValues, givenActions, hole) {
        HoleInfo(
            name = name,
            catalogVersion = catalogVersion,
            values = givenValues,
            actions = givenActions,
            hole = hole,
        )
    }
    val measurePolicy = remember(hole, sceneSize, sceneDensity) {
        HoleMeasurePolicy(hole = hole, sceneSize = sceneSize, sceneDensity = sceneDensity)
    }
    Layout(
        content = {
            givenSlots.forEach { [slotName, slotContent] ->
                key(slotName) {
                    SlotLayout(name = slotName, content = slotContent)
                }
            }
        },
        modifier = modifier.semantics { this[ComponentHoleKey] = info },
        measurePolicy = measurePolicy,
    )
}

internal fun <V : Any> Map<String, V?>.withoutOmitted(): Map<String, V> = buildMap {
    this@withoutOmitted.forEach { [key, value] -> if (value != null) put(key = key, value = value) }
}
