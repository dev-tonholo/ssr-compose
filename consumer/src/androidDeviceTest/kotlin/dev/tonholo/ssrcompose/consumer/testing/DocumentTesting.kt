package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.runtime.Composable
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
import dev.tonholo.ssrcompose.consumer.internal.document.BoundComponent
import dev.tonholo.ssrcompose.consumer.internal.document.DrawnDocument
import dev.tonholo.ssrcompose.consumer.internal.document.rememberBundledFonts
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import kotlin.math.roundToInt
import kotlin.test.assertNotNull

const val ROOT_ID = 1
const val ROOT_SIDE_DP = 400f
const val REGULAR_WEIGHT = 400
const val TEXT_SIZE_SP = 14f
val OPAQUE_BLACK = DocumentColor(argb = 0xFF000000u)

/** A document whose root box holds [children], as the producer wraps every screen. */
fun documentOf(vararg children: DocumentNode) = ScreenDocument(
    root = DocumentNode.Box(
        id = ROOT_ID,
        x = 0f,
        y = 0f,
        width = ROOT_SIDE_DP,
        height = ROOT_SIDE_DP,
        children = children.toList(),
    ),
)

fun plainStyle(family: String? = null, weight: Int = REGULAR_WEIGHT) =
    TextStyleSpec(family = family, size = TEXT_SIZE_SP, weight = weight, color = OPAQUE_BLACK)

/** Draws [document] with the bundled fonts, and draws its app components with [bindings]. */
@Composable
fun DrawnTestDocument(document: ScreenDocument, bindings: ComponentBindings = ComponentBindings {}) {
    DrawnDocument(document = document, fonts = rememberBundledFonts()) { node ->
        BoundComponent(node = node, bindings = bindings, reporter = {})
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
