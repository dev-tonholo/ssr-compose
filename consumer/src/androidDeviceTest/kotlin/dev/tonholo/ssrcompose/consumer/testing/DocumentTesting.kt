package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.internal.document.DrawnDocument
import dev.tonholo.ssrcompose.consumer.internal.document.rememberBundledFonts
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberDocumentCollector
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberMeasuredTree
import dev.tonholo.ssrcompose.consumer.internal.screen.PlacedProblems
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.math.roundToInt
import kotlin.test.assertNotNull

private const val DRAWN_REVISION = 0L

/** Draws [document] with the bundled fonts, and draws its app components with [bindings] as `SsrScreen` does. */
@Composable
fun DrawnTestDocument(document: ScreenDocument, bindings: ComponentBindings = ComponentBindings {}) {
    val fonts = rememberBundledFonts()
    val sizes = remember { MeasuredSizes() }
    rememberDocumentCollector(
        revision = DRAWN_REVISION,
        document = document,
        sizes = sizes,
        enabled = false,
        onReport = { _, _ -> },
    )
    val problems = remember { PlacedProblems() }
    val components = remember(bindings, fonts) { AppComponents(bindings = bindings, fonts = fonts) }
    val tree = rememberMeasuredTree(components = components, problems = problems, sizes = sizes)
    DrawnDocument(document = document, fonts = fonts) { node ->
        tree.Component(node = node)
    }
}

fun ComposeContentTestRule.rootPixels(): PixelMap = onRoot().captureToImage().toPixelMap()

/** The color of the pixel at [xDp], [yDp] of the root. */
fun ComposeContentTestRule.rootColorAt(pixels: PixelMap, xDp: Float, yDp: Float): Color =
    pixels[(xDp * density.density).roundToInt(), (yDp * density.density).roundToInt()]

fun ComposeContentTestRule.textLayoutOf(text: String): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    val getLayout = onNodeWithText(text = text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
    getLayout.action?.invoke(results)
    return assertNotNull(actual = results.firstOrNull())
}
