package io.github.quillraven.kfgeditor.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.quillraven.kfgeditor.config.Bounds
import io.github.quillraven.kfgeditor.config.Geometry
import io.github.quillraven.kfgeditor.config.Shape

/** The background behind the [sprite]. */
internal fun DrawScope.drawBackground(background: StageBackground, sprite: ImageBitmap, placement: SpritePlacement) {
    val bottomRight = placement.toStage(sprite.width.toFloat(), sprite.height.toFloat())
    // a square of the checkerboard is a pixel of the sprite, or several ones if they are too small to tell apart
    var square = placement.scale
    while (square < 6) square *= 2
    drawBackground(background, Rect(placement.toStage(0f, 0f), bottomRight), square.toFloat())
}

/** The background in an [area], in a checkerboard of squares of this size if it has two colors. */
internal fun DrawScope.drawBackground(background: StageBackground, area: Rect, square: Float) {
    val (color, secondColor) = background
    drawRect(color, area.topLeft, area.size)
    if (secondColor == color) return

    val visible = area.intersect(Rect(Offset.Zero, size))
    if (visible.isEmpty) return

    val columns = ((visible.left - area.left) / square).toInt()..((visible.right - area.left) / square).toInt()
    val rows = ((visible.top - area.top) / square).toInt()..((visible.bottom - area.top) / square).toInt()
    clipRect(visible.left, visible.top, visible.right, visible.bottom) {
        for (row in rows) {
            for (column in columns) {
                if ((row + column) % 2 == 0) continue

                drawRect(secondColor, area.topLeft + Offset(column * square, row * square), Size(square, square))
            }
        }
    }
}

internal fun DrawScope.drawPixelGrid(color: Color, sprite: ImageBitmap, placement: SpritePlacement) {
    val (scale) = placement
    if (scale < 5) return

    val topLeft = placement.toStage(0f, 0f)
    val bottomRight = placement.toStage(sprite.width.toFloat(), sprite.height.toFloat())
    for (x in 0..sprite.width) {
        val lineX = topLeft.x + x * scale
        drawLine(color, Offset(lineX, topLeft.y), Offset(lineX, bottomRight.y))
    }
    for (y in 0..sprite.height) {
        val lineY = topLeft.y + y * scale
        drawLine(color, Offset(topLeft.x, lineY), Offset(bottomRight.x, lineY))
    }
}

internal fun DrawScope.drawSprite(sprite: ImageBitmap, placement: SpritePlacement, alpha: Float) {
    val (origin, scale) = placement
    drawImage(
        image = sprite,
        dstOffset = origin,
        dstSize = IntSize(sprite.width * scale, sprite.height * scale),
        alpha = alpha,
        filterQuality = FilterQuality.None,
    )
}

/** The outline of a [shape] with [bounds] in sprite pixels; the selected one has a label with its size. */
internal fun DrawScope.drawShape(
    shape: Shape,
    bounds: Bounds,
    placement: SpritePlacement,
    isSelected: Boolean,
    isHighlighted: Boolean,
    isDimmed: Boolean,
    isObjectShape: Boolean,
    textMeasurer: TextMeasurer,
    colors: EditorColors,
) {
    val (geometry, role) = shape
    val (x, y, width, height) = bounds
    val topLeft = placement.toStage(x, y)
    val size = Size(width * placement.scale, height * placement.scale)
    val alpha = if (isDimmed) 0.4f else 1f
    val color = role.color.copy(alpha = alpha)
    val fill = role.color.copy(alpha = if (isHighlighted) 0.27f else 0.12f * alpha)
    // shapes of the whole object are dashed
    val dashes = if (isObjectShape) floatArrayOf(6.dp.toPx(), 4.dp.toPx()) else null
    val pathEffect = dashes?.let(PathEffect::dashPathEffect)
    val lineWidth = (if (isHighlighted) 2.5.dp else 1.5.dp).toPx()
    val outline = Path().apply {
        val area = Rect(topLeft, size)
        when (geometry) {
            Geometry.RECT -> addRect(area)
            Geometry.CIRCLE, Geometry.ELLIPSE -> addOval(area)
            Geometry.POINT -> {
                val arm = 12.dp.toPx()
                addOval(Rect(topLeft, radius = arm / 2))
                moveTo(topLeft.x - arm, topLeft.y)
                lineTo(topLeft.x + arm, topLeft.y)
                moveTo(topLeft.x, topLeft.y - arm)
                lineTo(topLeft.x, topLeft.y + arm)
            }
        }
    }
    if (geometry != Geometry.POINT) drawPath(outline, fill)
    // a dark edge keeps the line visible on a bright background
    val edge = Stroke(lineWidth + 2.dp.toPx(), pathEffect = pathEffect)
    drawPath(outline, Color.Black.copy(alpha = 0.5f * alpha), style = edge)
    drawPath(outline, color, style = Stroke(lineWidth, pathEffect = pathEffect))
    if (isSelected && geometry != Geometry.POINT) {
        val label = textMeasurer.measure(
            "${width.toPixelText()} × ${height.toPixelText()} px",
            TextStyle(color = colors.text, fontSize = TextSize.caption),
        )
        val padding = 4.dp.toPx()
        val labelSize = Size(label.size.width + padding * 2, label.size.height.toFloat())
        val labelTopLeft = topLeft - Offset(0f, labelSize.height + padding)
        drawRect(colors.raised, labelTopLeft, labelSize)
        drawText(label, topLeft = labelTopLeft + Offset(padding, 0f))
    }
}

/** A square on every handle that resizes the shape of this geometry. */
internal fun DrawScope.drawHandles(geometry: Geometry, bounds: Bounds, placement: SpritePlacement) {
    val side = 7.dp.toPx()
    geometry.resizeHandles.forEach { handle ->
        val [x, y] = handle.positionOn(bounds)
        val topLeft = placement.toStage(x, y) - Offset(side / 2f, side / 2f)
        drawRect(Color.White, topLeft, Size(side, side))
        drawRect(Color.Black, topLeft, Size(side, side), style = Stroke(1.dp.toPx()))
    }
}
