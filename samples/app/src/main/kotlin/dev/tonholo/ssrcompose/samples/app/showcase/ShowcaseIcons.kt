package dev.tonholo.ssrcompose.samples.app.showcase

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private const val ICON_VIEWPORT = 24f
private const val STROKE_WIDTH = 1.8f
private val IconSize = 24.dp

/** The icons the showcase components draw. */
internal object ShowcaseIcons {
    val Bag: ImageVector = icon(
        name = "Bag",
        path = "M5.5 8.5 H18.5 L19.5 20 H4.5 Z M9 8.5 V7 A3 3 0 0 1 15 7 V8.5",
    )
    val ChevronDown: ImageVector = icon(name = "ChevronDown", path = "M6 9.5 L12 15.5 L18 9.5")
    val ArrowBack: ImageVector = icon(name = "ArrowBack", path = "M19 12 H5 M11 6 L5 12 L11 18")
    val Scooter: ImageVector = icon(
        name = "Scooter",
        path = "M4 17.5 A2.5 2.5 0 1 0 9 17.5 A2.5 2.5 0 1 0 4 17.5 " +
            "M15.5 17.5 A2.5 2.5 0 1 0 20.5 17.5 A2.5 2.5 0 1 0 15.5 17.5 " +
            "M9 17.5 H14 L12 6 H9.5 M12 6 H15 M5 9 H8.5 L9 14",
    )

    private fun icon(name: String, path: String): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = IconSize,
        defaultHeight = IconSize,
        viewportWidth = ICON_VIEWPORT,
        viewportHeight = ICON_VIEWPORT,
    ).addPath(
        pathData = PathParser().parsePathString(pathData = path).toNodes(),
        stroke = SolidColor(value = Color.Black),
        strokeLineWidth = STROKE_WIDTH,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}
