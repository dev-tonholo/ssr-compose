package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.IntRect
import dev.tonholo.ssrcompose.consumer.internal.document.DrawnDocument
import dev.tonholo.ssrcompose.consumer.internal.document.rememberBundledFonts
import dev.tonholo.ssrcompose.core.document.ScreenDocument

/** Draws [document] in a desktop scene at density 1, with the bundled fonts and no app components. */
internal fun <T> withDrawnDocument(document: ScreenDocument, block: (ImageComposeScene) -> T): T =
    withDesktopScene { scene ->
        scene.setContent { DrawnDocument(document = document, fonts = rememberBundledFonts()) {} }
        scene.render().close()
        block(scene)
    }

internal fun ImageComposeScene.pixels(): PixelMap =
    render().use { image -> image.toComposeImageBitmap().toPixelMap() }

/** The smallest rectangle holding every pixel that is not transparent, with its right and bottom exclusive. */
internal fun PixelMap.inkBounds(): IntRect {
    val columns = (0 until width).filter { x -> (0 until height).any { y -> hasInkAt(x = x, y = y) } }
    val rows = (0 until height).filter { y -> (0 until width).any { x -> hasInkAt(x = x, y = y) } }
    check(columns.isNotEmpty()) { "Nothing was drawn" }
    return IntRect(left = columns.first(), top = rows.first(), right = columns.last() + 1, bottom = rows.last() + 1)
}

internal fun PixelMap.hasInkAt(x: Int, y: Int): Boolean = this[x, y].alpha > 0f
