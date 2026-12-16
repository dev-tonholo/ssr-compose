package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentReconciler
import dev.tonholo.ssrcompose.consumer.internal.document.DrawnDocument
import dev.tonholo.ssrcompose.consumer.internal.document.ScrollIndexes
import dev.tonholo.ssrcompose.consumer.internal.document.rememberBundledFonts
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberMeasuredTree
import dev.tonholo.ssrcompose.consumer.internal.screen.PlacedProblems
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.math.roundToInt
import kotlin.test.assertNotNull

/** Draws [document] with the bundled fonts, and draws its app components with [bindings] as `SsrScreen` does. */
@Composable
fun DrawnTestDocument(document: ScreenDocument, bindings: ComponentBindings = ComponentBindings {}) {
    val fonts = rememberBundledFonts()
    val sizes = remember { MeasuredSizes() }
    val problems = remember { PlacedProblems() }
    val components = remember(bindings, fonts) { AppComponents(bindings = bindings, fonts = fonts) }
    val tree = rememberMeasuredTree(components = components, problems = problems, sizes = sizes)
    val density = LocalDensity.current
    val reconciled = remember(document, density) {
        DocumentReconciler.reconcile(held = null, received = document, density = density.density)
    }
    val scrollIndexes = remember { ScrollIndexes() }
    scrollIndexes.update(indexes = reconciled.applied.scrollIndexes)
    DrawnDocument(document = document, fonts = fonts, scrollIndexes = scrollIndexes) { node ->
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
