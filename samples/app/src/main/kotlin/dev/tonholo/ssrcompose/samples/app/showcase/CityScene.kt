package dev.tonholo.ssrcompose.samples.app.showcase

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val Land = Color(0xFFEAE5D8)
private val BlockLight = Color(0xFFF5F2EA)
private val BlockShade = Color(0xFFF0ECE1)
private val RoadCasing = Color(0xFFE2DDCF)
private val Road = Color(0xFFFFFFFF)
private val Park = Color(0xFFD6E7D0)
private val Tree = Color(0xFFBCD8B5)
private val River = Color(0xFFC2DBE6)
private val RiverBank = Color(0xFFD5E7EE)
private val RouteAhead = Color(0xFFA9CBBD)

private data class RoadLine(val start: Offset, val end: Offset, val width: Dp)

private val RoadFractionsX = listOf(0.08f, 0.30f, 0.52f, 0.76f, 0.97f)
private val RoadFractionsY = listOf(0.10f, 0.34f, 0.60f, 0.86f)
private const val EDGE_OVERSHOOT = 0.2f
private const val RIVER_START_Y = 0.62f
private const val RIVER_END_Y = 0.38f
private const val RIVER_FIRST_BEND = 0.25f
private const val RIVER_SECOND_BEND = 0.80f
private const val RIVER_FIRST_CONTROL_X = 0.3f
private const val RIVER_SECOND_CONTROL_X = 0.7f
private const val MAJOR_ROAD_X = 2
private const val MAJOR_ROAD_Y = 2
private val BRIDGE_ROADS = listOf(1, 3)
private const val TREE_COLUMNS = 4
private const val TREE_ROWS = 3
private const val HALF = 0.5f

private val RoadWidth = 10.dp
private val MajorRoadWidth = 16.dp
private val CasingExtra = 4.dp
private val BlockInset = 11.dp
private val BlockRadius = 10.dp
private val ParkRadius = 14.dp
private val RiverWidth = 26.dp
private val RiverBankWidth = 34.dp
private val RouteWidth = 7.dp
private val RouteCorner = 14.dp
private val TreeRadius = 5.dp
private val StartRadius = 7.dp
private val StartRingRadius = 11.dp

/** A stylised city under the courier map, laid out for one [size]. */
internal class CityScene(private val size: Size, density: Density) : Density by density {
    private val roadsX = RoadFractionsX.map { it * size.width }
    private val roadsY = RoadFractionsY.map { it * size.height }
    private val routePoints = listOf(
        Offset(x = roadsX[0], y = roadsY[3]),
        Offset(x = roadsX[1], y = roadsY[3]),
        Offset(x = roadsX[1], y = roadsY[1]),
        Offset(x = roadsX[2], y = roadsY[1]),
    )
    private val route = roundedPath(points = routePoints, radius = RouteCorner.toPx())
    private val measure = PathMeasure().apply { setPath(path = route, forceClosed = false) }
    private val routeLength = measure.length
    private val river = riverPath(size = size)
    private val allRoads = roadLines(size = size, roadsX = roadsX, roadsY = roadsY)
    private val bridges = BRIDGE_ROADS.map { allRoads[it] }

    val destination: Offset = routePoints.last()

    fun positionAt(fraction: Float): Offset = measure.getPosition(distance = routeLength * fraction)

    fun DrawScope.drawBase() {
        drawRect(color = Land)
        drawBlocks()
        drawPark()
        drawRoads()
        drawPath(path = river, color = RiverBank, style = roundStroke(width = RiverBankWidth.toPx()))
        drawPath(path = river, color = River, style = roundStroke(width = RiverWidth.toPx()))
        drawRoads(roads = bridges)
        drawPath(path = route, color = RouteAhead, style = roundStroke(width = RouteWidth.toPx()))
        drawStart()
    }

    fun DrawScope.drawTravelled(fraction: Float) {
        val travelled = Path()
        measure.getSegment(
            startDistance = 0f,
            stopDistance = routeLength * fraction,
            destination = travelled,
            startWithMoveTo = true,
        )
        drawPath(path = travelled, color = ShowcaseAccent, style = roundStroke(width = RouteWidth.toPx()))
    }

    private fun DrawScope.drawBlocks() {
        val edgesX = listOf(-EDGE_OVERSHOOT * size.width) + roadsX + (1 + EDGE_OVERSHOOT) * size.width
        val edgesY = listOf(-EDGE_OVERSHOOT * size.height) + roadsY + (1 + EDGE_OVERSHOOT) * size.height
        val inset = BlockInset.toPx()
        for (column in 0 until edgesX.lastIndex) {
            for (row in 0 until edgesY.lastIndex) {
                if (isPark(column = column, row = row)) continue
                drawRoundRect(
                    color = if ((column + row) % 2 == 0) BlockLight else BlockShade,
                    topLeft = Offset(x = edgesX[column] + inset, y = edgesY[row] + inset),
                    size = Size(
                        width = edgesX[column + 1] - edgesX[column] - 2 * inset,
                        height = edgesY[row + 1] - edgesY[row] - 2 * inset,
                    ),
                    cornerRadius = CornerRadius(BlockRadius.toPx()),
                )
            }
        }
    }

    private fun DrawScope.drawPark() {
        val inset = BlockInset.toPx()
        val topLeft = Offset(x = roadsX[3] + inset, y = roadsY[2] + inset)
        val parkSize = Size(width = roadsX[4] - roadsX[3] - 2 * inset, height = roadsY[3] - roadsY[2] - 2 * inset)
        drawRoundRect(color = Park, topLeft = topLeft, size = parkSize, cornerRadius = CornerRadius(ParkRadius.toPx()))
        for (column in 0 until TREE_COLUMNS) {
            for (row in 0 until TREE_ROWS) {
                val x = topLeft.x + parkSize.width * (column + HALF) / TREE_COLUMNS
                val y = topLeft.y + parkSize.height * (row + HALF) / TREE_ROWS
                drawCircle(color = Tree, radius = TreeRadius.toPx(), center = Offset(x = x, y = y))
            }
        }
    }

    private fun DrawScope.drawRoads(roads: List<RoadLine> = allRoads) {
        roads.forEach { road ->
            val casingWidth = road.width.toPx() + CasingExtra.toPx()
            drawLine(color = RoadCasing, start = road.start, end = road.end, strokeWidth = casingWidth)
        }
        roads.forEach { road ->
            drawLine(color = Road, start = road.start, end = road.end, strokeWidth = road.width.toPx())
        }
    }

    private fun DrawScope.drawStart() {
        val start = routePoints.first()
        drawCircle(color = Road, radius = StartRingRadius.toPx(), center = start)
        drawCircle(color = ShowcaseInk, radius = StartRadius.toPx(), center = start)
    }

    private fun isPark(column: Int, row: Int): Boolean =
        column == RoadFractionsX.size - 1 && row == RoadFractionsY.size - 1

    private fun roundStroke(width: Float) = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)
}

private fun roundedPath(points: List<Offset>, radius: Float): Path = Path().apply {
    moveTo(x = points.first().x, y = points.first().y)
    for (index in 1 until points.lastIndex) {
        val corner = points[index]
        val before = corner.towards(other = points[index - 1], distance = radius)
        val after = corner.towards(other = points[index + 1], distance = radius)
        lineTo(x = before.x, y = before.y)
        quadraticTo(x1 = corner.x, y1 = corner.y, x2 = after.x, y2 = after.y)
    }
    lineTo(x = points.last().x, y = points.last().y)
}

private fun Offset.towards(other: Offset, distance: Float): Offset {
    val gap = other - this
    val length = gap.getDistance()
    return this + gap * (minOf(distance, length * HALF) / length)
}

private fun roadLines(size: Size, roadsX: List<Float>, roadsY: List<Float>): List<RoadLine> {
    val reachX = EDGE_OVERSHOOT * size.width
    val reachY = EDGE_OVERSHOOT * size.height
    val vertical = roadsX.mapIndexed { index, x ->
        RoadLine(
            start = Offset(x = x, y = -reachY),
            end = Offset(x = x, y = size.height + reachY),
            width = widthOf(index = index, majorIndex = MAJOR_ROAD_X),
        )
    }
    val horizontal = roadsY.mapIndexed { index, y ->
        RoadLine(
            start = Offset(x = -reachX, y = y),
            end = Offset(x = size.width + reachX, y = y),
            width = widthOf(index = index, majorIndex = MAJOR_ROAD_Y),
        )
    }
    return vertical + horizontal
}

private fun widthOf(index: Int, majorIndex: Int): Dp = if (index == majorIndex) MajorRoadWidth else RoadWidth

private fun riverPath(size: Size): Path = Path().apply {
    moveTo(x = -EDGE_OVERSHOOT * size.width, y = RIVER_START_Y * size.height)
    cubicTo(
        x1 = RIVER_FIRST_CONTROL_X * size.width,
        y1 = RIVER_FIRST_BEND * size.height,
        x2 = RIVER_SECOND_CONTROL_X * size.width,
        y2 = RIVER_SECOND_BEND * size.height,
        x3 = (1 + EDGE_OVERSHOOT) * size.width,
        y3 = RIVER_END_Y * size.height,
    )
}
