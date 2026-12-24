package dev.tonholo.ssrcompose.producer.testing

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.producer.ConsumerFonts
import dev.tonholo.ssrcompose.producer.internal.font.bundledRobotoFamily
import dev.tonholo.ssrcompose.producer.internal.reader.ComponentInput
import dev.tonholo.ssrcompose.producer.internal.reader.ScreenRead
import dev.tonholo.ssrcompose.producer.internal.reader.readScreen
import dev.tonholo.ssrcompose.producer.internal.scene.ScreenScene
import kotlin.test.assertIs

internal const val READ_DENSITY = 2f
internal val SESSION_CATALOG = CatalogVersion(value = "1.0.0")
internal val OTHER_CATALOG = CatalogVersion(value = "2.0.0")
internal const val FIRST_MEASURING_CONTEXT = 0L

/** What a live screen with no report answers about every component. */
internal val noReports: (id: Int, input: ComponentInput) -> Boolean = { _, _ -> false }

internal fun readSceneOf(
    spec: SceneSpec = SceneSpec(density = Density(density = READ_DENSITY)),
    fonts: ConsumerFonts = ConsumerFonts(),
    content: @Composable () -> Unit,
): ScreenRead = withRenderedScene(spec = spec, content = content) { scene ->
    scene.readWithNoReports(fonts = fonts)
}

/** Reads the rendered screen as a live screen reads one it has no report for. */
internal fun ScreenScene.readWithNoReports(
    measuringContext: Long = FIRST_MEASURING_CONTEXT,
    fonts: ConsumerFonts = ConsumerFonts(),
): ScreenRead =
    read { roots ->
        readScreen(
            roots = roots,
            density = density,
            fontScaleCurve = fontScaleCurve,
            catalogVersion = SESSION_CATALOG,
            measuringContext = measuringContext,
            fonts = fonts,
            isMeasured = noReports,
        ).outcome
    }

internal fun documentOf(
    spec: SceneSpec = SceneSpec(density = Density(density = READ_DENSITY)),
    content: @Composable () -> Unit,
): ScreenDocument = assertIs<ScreenRead.Document>(value = readSceneOf(spec = spec, content = content)).document

internal fun robotoStyle(sizeSp: Int, weight: FontWeight = FontWeight.Normal): TextStyle =
    TextStyle(fontFamily = bundledRobotoFamily(), fontSize = sizeSp.sp, fontWeight = weight)

/** Semantics ids are unique in the whole process, so tests compare documents with every id set to 0 or empty. */
internal fun DocumentNode.withoutIds(): DocumentNode = when (this) {
    is DocumentNode.Box -> copy(id = 0, click = click?.withoutId(), children = children.map { it.withoutIds() })
    is DocumentNode.Text -> copy(id = 0, click = click?.withoutId())
    is DocumentNode.Scroll -> copy(id = 0, children = children.map { it.withoutIds() })
    is DocumentNode.Switcher -> copy(id = 0, variants = variants.map { variant -> variant.map { it.withoutIds() } })
    is DocumentNode.Component -> copy(
        id = 0,
        slots = slots.mapValues { [_, slot] ->
            slot.copy(nodes = slot.nodes.map { it.withoutIds() })
        },
    )
}

private fun Click.withoutId(): Click = when (this) {
    is Click.Remote -> copy(action = ActionId(""))
    is Click.Local -> this
}
