package io.merman.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import io.merman.drawlist.DrawBox
import io.merman.drawlist.DrawClipWindow
import io.merman.drawlist.DrawColor
import io.merman.drawlist.DrawEdgeLayer
import io.merman.drawlist.DrawGroup
import io.merman.drawlist.DrawGroupEffects
import io.merman.drawlist.DrawGroupTransform
import io.merman.drawlist.DrawInteraction
import io.merman.drawlist.DrawItem
import io.merman.drawlist.DrawLineCap
import io.merman.drawlist.DrawLineJoin
import io.merman.drawlist.DrawLocalClip
import io.merman.drawlist.DrawMarker
import io.merman.drawlist.DrawMarkerOrient
import io.merman.drawlist.DrawMarkerUnits
import io.merman.drawlist.DrawPaint
import io.merman.drawlist.DrawPath
import io.merman.drawlist.DrawPathCommand
import io.merman.drawlist.DrawPoint
import io.merman.drawlist.DrawRole
import io.merman.drawlist.DrawStroke
import io.merman.drawlist.DrawSurfaceClip
import io.merman.drawlist.DrawTextAnchor
import io.merman.drawlist.DrawTextBaseline
import io.merman.drawlist.DrawTextStyle
import io.merman.drawlist.MermanDrawList
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

/** Event emitted when the user taps a [DrawGroup] carrying [DrawInteraction] metadata. */
data class DrawGroupInteractionEvent(
    val groupId: String?,
    val role: DrawRole,
    val interaction: DrawInteraction,
)

/**
 * Draws a decoded [MermanDrawList] (`schemaVersion: 1`) directly onto a Compose [Canvas] across
 * Android, iOS, Desktop JVM, Kotlin/JS, and Kotlin/WasmJS.
 */
@Composable
fun MermanDrawListCanvas(
    drawList: MermanDrawList,
    modifier: Modifier = Modifier,
    onInteractionClick: ((DrawGroupInteractionEvent) -> Unit)? = null,
) {
    val fontFamilyResolver = LocalFontFamilyResolver.current
    // Measure text in Merman's own diagram coordinate space (density = 1, fontScale = 1) so
    // fontSize = 14 maps to 14 diagram units prior to the viewport fit transform.
    val diagramTextMeasurer = remember(fontFamilyResolver) {
        TextMeasurer(
            defaultFontFamilyResolver = fontFamilyResolver,
            defaultDensity = Density(density = 1f, fontScale = 1f),
            defaultLayoutDirection = LayoutDirection.Ltr,
            cacheSize = 256,
        )
    }
    val hitRegions = remember(drawList, onInteractionClick != null) {
        if (onInteractionClick != null) computeInteractiveGroupRegions(drawList) else emptyList()
    }

    val interactiveModifier = if (onInteractionClick != null && hitRegions.isNotEmpty()) {
        modifier.pointerInput(drawList, hitRegions, onInteractionClick) {
            detectTapGestures { tapOffset ->
                val diagramPoint = screenToDiagramPoint(tapOffset, size, drawList) ?: return@detectTapGestures
                val hit = hitRegions.asReversed().firstOrNull { region ->
                    region.bounds.contains(diagramPoint)
                }
                if (hit != null) {
                    onInteractionClick(hit.event)
                }
            }
        }
    } else {
        modifier
    }

    Canvas(modifier = interactiveModifier) {
        val viewport = drawList.viewport
        val viewBox = viewport.viewBox
        if (viewBox.width <= 0.0 || viewBox.height <= 0.0 || viewport.width <= 0.0 || viewport.height <= 0.0) {
            return@Canvas
        }

        val fitScale = min(
            size.width / viewport.width.toFloat(),
            size.height / viewport.height.toFloat(),
        )
        if (!fitScale.isFinite() || fitScale <= 0f) return@Canvas

        val scaleX = (viewport.width / viewBox.width).toFloat() * fitScale
        val scaleY = (viewport.height / viewBox.height).toFloat() * fitScale
        val offsetX = (size.width - viewport.width.toFloat() * fitScale) / 2f -
            viewBox.x.toFloat() * scaleX
        val offsetY = (size.height - viewport.height.toFloat() * fitScale) / 2f -
            viewBox.y.toFloat() * scaleY

        withTransform({
            translate(offsetX, offsetY)
            scale(scaleX, scaleY, pivot = Offset.Zero)
        }) {
            viewport.canvas?.let { bg ->
                drawRect(
                    color = bg.composeColor,
                    topLeft = Offset(viewBox.x.toFloat(), viewBox.y.toFloat()),
                    size = Size(viewBox.width.toFloat(), viewBox.height.toFloat()),
                )
            }
            DrawListPainter(
                scope = this,
                drawList = drawList,
                textMeasurer = diagramTextMeasurer,
            ).paintAll()
        }
    }
}

private class DrawListPainter(
    private val scope: DrawScope,
    private val drawList: MermanDrawList,
    private val textMeasurer: TextMeasurer,
) {
    private val layerBounds: Rect = run {
        val vb = drawList.viewport.viewBox
        val pad = max(vb.width, vb.height).toFloat() * 0.1f + 32f
        Rect(
            left = vb.x.toFloat() - pad,
            top = vb.y.toFloat() - pad,
            right = (vb.x + vb.width).toFloat() + pad,
            bottom = (vb.y + vb.height).toFloat() + pad,
        )
    }

    fun paintAll() {
        val edgeRows = drawList.edgeLayers.paths
        val edgeClips = drawList.edgeLayers.clips
        var edgeRowCursor = 0

        for (group in drawList.groups) {
            val opacity = group.effects?.opacity?.toFloat()?.coerceIn(0f, 1f) ?: 1f
            if (opacity <= 0f) {
                if (group.role == DrawRole.Edge && edgeRows.isNotEmpty()) {
                    edgeRowCursor += group.items.size
                }
                continue
            }

            if (opacity < 1f) {
                scope.drawIntoCanvas { canvas ->
                    canvas.saveLayer(layerBounds, Paint().apply { alpha = opacity })
                    try {
                        edgeRowCursor = paintGroupWithEffects(
                            group = group,
                            edgeRows = edgeRows,
                            edgeClips = edgeClips,
                            startCursor = edgeRowCursor,
                        )
                    } finally {
                        canvas.restore()
                    }
                }
            } else {
                edgeRowCursor = paintGroupWithEffects(
                    group = group,
                    edgeRows = edgeRows,
                    edgeClips = edgeClips,
                    startCursor = edgeRowCursor,
                )
            }
        }
    }

    private fun paintGroupWithEffects(
        group: DrawGroup,
        edgeRows: List<List<DrawEdgeLayer>>,
        edgeClips: List<DrawSurfaceClip?>,
        startCursor: Int,
    ): Int {
        var cursor = startCursor
        val effects = group.effects
        if (effects?.transform != null || effects?.clip != null) {
            scope.withTransform({
                applyGroupTransformAndClip(effects)
            }) {
                cursor = paintGroupItems(this, group, edgeRows, edgeClips, cursor)
            }
        } else {
            cursor = paintGroupItems(scope, group, edgeRows, edgeClips, cursor)
        }
        return cursor
    }

    private fun paintGroupItems(
        drawScope: DrawScope,
        group: DrawGroup,
        edgeRows: List<List<DrawEdgeLayer>>,
        edgeClips: List<DrawSurfaceClip?>,
        startCursor: Int,
    ): Int {
        var cursor = startCursor
        for (item in group.items) {
            drawScope.paintItem(item)
            if (group.role == DrawRole.Edge && edgeRows.isNotEmpty() && cursor < edgeRows.size) {
                val overlayRow = edgeRows[cursor++]
                if (overlayRow.isNotEmpty()) {
                    drawScope.paintEdgeOverlays(item, overlayRow, edgeClips)
                }
            }
        }
        return cursor
    }

    private fun DrawScope.paintEdgeOverlays(
        item: DrawItem,
        overlays: List<DrawEdgeLayer>,
        clips: List<DrawSurfaceClip?>,
    ) {
        val basePath: DrawPath
        val window: DrawClipWindow?
        when (item) {
            is DrawItem.Path -> {
                basePath = item.path
                window = null
            }
            is DrawItem.WindowedPath -> {
                basePath = item.path
                window = item.window
            }
            else -> return
        }
        val baseStroke = basePath.paint.stroke ?: return
        for (overlay in overlays) {
            val surfaceClip = clips.getOrNull(overlay.clip) ?: continue
            val clipPath = roundedRectPath(surfaceClip.bounds, surfaceClip.radius)
            val overlayPath = basePath.copy(
                paint = basePath.paint.copy(
                    stroke = baseStroke.copy(color = overlay.color),
                ),
                startMarker = overlay.startMarker ?: basePath.startMarker,
                endMarker = overlay.endMarker ?: basePath.endMarker,
            )
            withTransform({
                clipPath(clipPath)
            }) {
                if (window != null) {
                    paintWindowedPath(overlayPath, window)
                } else {
                    paintPath(overlayPath)
                }
            }
        }
    }

    private fun DrawScope.paintItem(item: DrawItem) {
        when (item) {
            is DrawItem.Rect -> paintRect(item)
            is DrawItem.Circle -> paintCircle(item)
            is DrawItem.Ellipse -> paintEllipse(item)
            is DrawItem.Polygon -> paintPolygon(item)
            is DrawItem.Path -> paintPath(item.path)
            is DrawItem.WindowedPath -> paintWindowedPath(item.path, item.window)
            is DrawItem.Text -> paintText(item)
            is DrawItem.TextRuns -> paintTextRuns(item)
        }
    }

    private fun DrawScope.paintRect(item: DrawItem.Rect) {
        val b = item.bounds
        val topLeft = Offset(b.x.toFloat(), b.y.toFloat())
        val rectSize = Size(b.width.toFloat(), b.height.toFloat())
        val clampedRadius = item.radius
            .coerceIn(0.0, min(abs(b.width), abs(b.height)) / 2.0)
            .toFloat()

        item.paint.fill?.let { fill ->
            if (clampedRadius <= 0f) {
                drawRect(color = fill.composeColor, topLeft = topLeft, size = rectSize, style = Fill)
            } else {
                drawRoundRect(
                    color = fill.composeColor,
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = CornerRadius(clampedRadius, clampedRadius),
                    style = Fill,
                )
            }
        }
        item.paint.stroke?.takeIf { it.width > 0.0 }?.let { stroke ->
            val style = stroke.composeStroke()
            if (clampedRadius <= 0f) {
                drawRect(color = stroke.color.composeColor, topLeft = topLeft, size = rectSize, style = style)
            } else {
                drawRoundRect(
                    color = stroke.color.composeColor,
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = CornerRadius(clampedRadius, clampedRadius),
                    style = style,
                )
            }
        }
    }

    private fun DrawScope.paintCircle(item: DrawItem.Circle) {
        val center = Offset(item.center.x.toFloat(), item.center.y.toFloat())
        val radius = item.radius.toFloat()
        item.paint.fill?.let { fill ->
            drawCircle(color = fill.composeColor, radius = radius, center = center, style = Fill)
        }
        item.paint.stroke?.takeIf { it.width > 0.0 }?.let { stroke ->
            drawCircle(
                color = stroke.color.composeColor,
                radius = radius,
                center = center,
                style = stroke.composeStroke(),
            )
        }
    }

    private fun DrawScope.paintEllipse(item: DrawItem.Ellipse) {
        val rx = item.radii.x.toFloat()
        val ry = item.radii.y.toFloat()
        val topLeft = Offset(item.center.x.toFloat() - rx, item.center.y.toFloat() - ry)
        val ovalSize = Size(rx * 2f, ry * 2f)
        item.paint.fill?.let { fill ->
            drawOval(color = fill.composeColor, topLeft = topLeft, size = ovalSize, style = Fill)
        }
        item.paint.stroke?.takeIf { it.width > 0.0 }?.let { stroke ->
            drawOval(
                color = stroke.color.composeColor,
                topLeft = topLeft,
                size = ovalSize,
                style = stroke.composeStroke(),
            )
        }
    }

    private fun DrawScope.paintPolygon(item: DrawItem.Polygon) {
        if (item.points.isEmpty()) return
        val path = Path().apply {
            val first = item.points.first()
            moveTo(first.x.toFloat(), first.y.toFloat())
            for (i in 1 until item.points.size) {
                val pt = item.points[i]
                lineTo(pt.x.toFloat(), pt.y.toFloat())
            }
            close()
        }
        drawPaintedPath(path, item.paint)
    }

    private fun DrawScope.paintWindowedPath(path: DrawPath, window: DrawClipWindow) {
        val clipWindowPath = window.toComposeClipPath()
        if (window.separateMarkers && drawList.markers.isNotEmpty()) {
            val shaftOnly = path.copy(startMarker = null, endMarker = null)
            withTransform({
                clipPath(clipWindowPath)
            }) {
                paintPath(shaftOnly)
            }
            paintUnexpandedEndpointMarkers(path)
        } else {
            withTransform({
                clipPath(clipWindowPath)
            }) {
                paintPath(path)
            }
        }
    }

    private fun DrawScope.paintPath(drawPath: DrawPath) {
        if (drawPath.commands.isEmpty()) return
        val composePath = drawPath.commands.toComposePath()
        if (drawPath.clips.isEmpty()) {
            drawPaintedPath(composePath, drawPath.paint)
            if (drawList.markers.isNotEmpty()) {
                paintUnexpandedEndpointMarkers(drawPath)
            }
        } else {
            val localClips = drawPath.clips.map { it.toComposeClipPath() }
            withTransform({
                for (clip in localClips) {
                    clipPath(clip)
                }
            }) {
                drawPaintedPath(composePath, drawPath.paint)
                if (drawList.markers.isNotEmpty()) {
                    paintUnexpandedEndpointMarkers(drawPath)
                }
            }
        }
    }

    private fun DrawScope.paintUnexpandedEndpointMarkers(drawPath: DrawPath) {
        val strokeWidth = drawPath.paint.stroke?.width ?: 1.0
        drawPath.startMarker?.let { index ->
            val marker = drawList.markers.getOrNull(index) ?: return@let
            val endpoint = startEndpointTangent(drawPath.commands) ?: return@let
            paintMarkerInstance(marker, endpoint.point, endpoint.angleDeg, isStart = true, strokeWidth = strokeWidth)
        }
        drawPath.endMarker?.let { index ->
            val marker = drawList.markers.getOrNull(index) ?: return@let
            val endpoint = endEndpointTangent(drawPath.commands) ?: return@let
            paintMarkerInstance(marker, endpoint.point, endpoint.angleDeg, isStart = false, strokeWidth = strokeWidth)
        }
    }

    private fun DrawScope.paintMarkerInstance(
        marker: DrawMarker,
        point: DrawPoint,
        tangentDeg: Double,
        isStart: Boolean,
        strokeWidth: Double,
    ) {
        if (marker.width <= 0.0 || marker.height <= 0.0) return
        val unitScale = when (marker.units) {
            DrawMarkerUnits.UserSpaceOnUse -> 1.0
            DrawMarkerUnits.StrokeWidth -> strokeWidth
        }
        val markerW = marker.width * unitScale
        val markerH = marker.height * unitScale
        val vb = marker.viewBox
        val sx = if (vb != null && vb.width > 0.0) markerW / vb.width else unitScale
        val sy = if (vb != null && vb.height > 0.0) markerH / vb.height else unitScale
        val vbMinX = vb?.x ?: 0.0
        val vbMinY = vb?.y ?: 0.0

        val angleDeg = when (val orient = marker.orient) {
            DrawMarkerOrient.Auto -> tangentDeg
            DrawMarkerOrient.AutoStartReverse -> if (isStart) tangentDeg + 180.0 else tangentDeg
            is DrawMarkerOrient.Angle -> orient.degrees
        }
        val refX = (marker.reference.x - vbMinX) * sx
        val refY = (marker.reference.y - vbMinY) * sy

        withTransform({
            translate(point.x.toFloat(), point.y.toFloat())
            rotate(angleDeg.toFloat(), pivot = Offset.Zero)
            translate(-refX.toFloat(), -refY.toFloat())
            if (marker.overflowVisible != true && !marker.roundStroke) {
                clipRect(0f, 0f, markerW.toFloat(), markerH.toFloat())
            }
            scale(sx.toFloat(), sy.toFloat(), pivot = Offset.Zero)
            translate(-vbMinX.toFloat(), -vbMinY.toFloat())
        }) {
            val effectivePaint = if (marker.roundStroke && marker.paint.stroke != null) {
                marker.paint.copy(
                    stroke = marker.paint.stroke.copy(
                        lineCap = DrawLineCap.Round,
                        lineJoin = DrawLineJoin.Round,
                    ),
                )
            } else {
                marker.paint
            }
            drawPaintedPath(marker.commands.toComposePath(), effectivePaint)
            for (part in marker.extraParts) {
                val partPaint = if (marker.roundStroke && part.paint.stroke != null) {
                    part.paint.copy(
                        stroke = part.paint.stroke.copy(
                            lineCap = DrawLineCap.Round,
                            lineJoin = DrawLineJoin.Round,
                        ),
                    )
                } else {
                    part.paint
                }
                drawPaintedPath(part.commands.toComposePath(), partPaint)
            }
        }
    }

    private fun DrawScope.drawPaintedPath(path: Path, paint: DrawPaint) {
        paint.fill?.let { fill ->
            drawPath(path = path, color = fill.composeColor, style = Fill)
        }
        paint.stroke?.takeIf { it.width > 0.0 }?.let { stroke ->
            drawPath(
                path = path,
                color = stroke.color.composeColor,
                style = stroke.composeStroke(),
            )
        }
    }

    private fun DrawScope.paintText(item: DrawItem.Text) {
        if (item.text.isEmpty()) return
        val style = item.style.toComposeTextStyle()
        val layout = textMeasurer.measure(
            text = item.text,
            style = style,
            softWrap = false,
            maxLines = 1,
        )
        val anchorOffset = anchorOffset(item.anchor, layout.multiParagraph.getLineWidth(0))
        val originX = item.position.x.toFloat()
        val originY = (item.position.y + item.dy).toFloat()
        drawText(
            textLayoutResult = layout,
            topLeft = Offset(
                x = originX - anchorOffset,
                y = drawTextTop(originY, item.baseline, layout),
            ),
        )
    }

    private fun DrawScope.paintTextRuns(item: DrawItem.TextRuns) {
        if (item.runs.isEmpty()) return
        val style = item.style.toComposeTextStyle()
        val layouts = item.runs.map { run ->
            textMeasurer.measure(
                text = run.text,
                style = style,
                softWrap = false,
                maxLines = 1,
            )
        }
        val targetLength = item.textLength?.takeIf { it.isFinite() && it > 0.0 }
        val sharedScaleX = if (targetLength != null) {
            val totalMeasured = layouts.sumOf { layout ->
                layout.multiParagraph.getLineWidth(0).toDouble().coerceAtLeast(0.0)
            }
            if (totalMeasured > 0.0) (targetLength / totalMeasured).toFloat() else null
        } else {
            null
        }

        item.runs.forEachIndexed { index, run ->
            if (run.text.isEmpty()) return@forEachIndexed
            val layout = layouts[index]
            val lineWidth = layout.multiParagraph.getLineWidth(0)
            val anchorOffset = anchorOffset(item.anchor, lineWidth)
            val originX = run.position.x.toFloat()
            val originY = (run.position.y + run.dy).toFloat()
            val topY = drawTextTop(originY, item.baseline, layout)
            if (sharedScaleX != null) {
                withTransform({
                    translate(originX, originY)
                    scale(sharedScaleX, 1f, pivot = Offset.Zero)
                }) {
                    drawText(
                        textLayoutResult = layout,
                        topLeft = Offset(x = -anchorOffset, y = topY - originY),
                    )
                }
            } else {
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(x = originX - anchorOffset, y = topY),
                )
            }
        }
    }
}

/**
 * Resolves the top-left Y of [layout] so that [originY] lands on the requested DrawList v1
 * [baseline]. Note that [textMeasurer] is configured at density = 1, matching diagram units.
 */
internal fun drawTextTop(
    originY: Float,
    baseline: DrawTextBaseline,
    layout: TextLayoutResult,
): Float = when (baseline) {
    DrawTextBaseline.Alphabetic -> originY - layout.firstBaseline
    DrawTextBaseline.Central,
    DrawTextBaseline.Middle,
    -> originY - (layout.getLineTop(0) + layout.getLineBottom(0)) / 2f
}

private fun anchorOffset(anchor: DrawTextAnchor, lineWidth: Float): Float = when (anchor) {
    DrawTextAnchor.Start -> 0f
    DrawTextAnchor.Middle -> lineWidth / 2f
    DrawTextAnchor.End -> lineWidth
}

private fun DrawTextStyle.toComposeTextStyle(): TextStyle {
    val fontWeight = FontWeight((weight ?: 400).coerceIn(1, 1000))
    val fontStyle = style.composeFontStyle()
    val fontSize = size.takeIf { it.isFinite() && it > 0.0 }?.toFloat() ?: 14f
    return TextStyle(
        color = fill.composeColor,
        fontSize = fontSize.sp,
        fontWeight = fontWeight,
        fontStyle = fontStyle,
        fontFamily = families.drawFontFamily(fontWeight, fontStyle),
    )
}

internal fun DrawGroupTransform.composeMatrix(): Matrix = Matrix().also { matrix ->
    matrix[0, 0] = colX.x.toFloat()
    matrix[0, 1] = colX.y.toFloat()
    matrix[1, 0] = colY.x.toFloat()
    matrix[1, 1] = colY.y.toFloat()
    matrix[3, 0] = translation.x.toFloat()
    matrix[3, 1] = translation.y.toFloat()
}

private fun androidx.compose.ui.graphics.drawscope.DrawTransform.applyGroupTransformAndClip(
    effects: DrawGroupEffects,
) {
    // DrawGroupEffects.clip is defined in the group's local coordinates before applying transform.
    effects.transform?.let { transform(it.composeMatrix()) }
    effects.clip?.let { box ->
        clipRect(
            left = box.x.toFloat(),
            top = box.y.toFloat(),
            right = (box.x + box.width).toFloat(),
            bottom = (box.y + box.height).toFloat(),
        )
    }
}

internal fun List<DrawPathCommand>.toComposePath(): Path = Path().apply {
    var curX = 0.0
    var curY = 0.0
    var startX = 0.0
    var startY = 0.0

    for (cmd in this@toComposePath) {
        when (cmd) {
            is DrawPathCommand.MoveTo -> {
                curX = cmd.end.x
                curY = cmd.end.y
                startX = curX
                startY = curY
                moveTo(curX.toFloat(), curY.toFloat())
            }
            is DrawPathCommand.LineTo -> {
                curX = cmd.end.x
                curY = cmd.end.y
                lineTo(curX.toFloat(), curY.toFloat())
            }
            is DrawPathCommand.QuadTo -> {
                quadraticTo(
                    cmd.control.x.toFloat(),
                    cmd.control.y.toFloat(),
                    cmd.end.x.toFloat(),
                    cmd.end.y.toFloat(),
                )
                curX = cmd.end.x
                curY = cmd.end.y
            }
            is DrawPathCommand.CubicTo -> {
                cubicTo(
                    cmd.control1.x.toFloat(),
                    cmd.control1.y.toFloat(),
                    cmd.control2.x.toFloat(),
                    cmd.control2.y.toFloat(),
                    cmd.end.x.toFloat(),
                    cmd.end.y.toFloat(),
                )
                curX = cmd.end.x
                curY = cmd.end.y
            }
            is DrawPathCommand.ArcTo -> {
                svgArcTo(
                    x1 = curX,
                    y1 = curY,
                    rawRx = cmd.radii.x,
                    rawRy = cmd.radii.y,
                    xAxisRotationDeg = cmd.xAxisRotationDeg,
                    largeArc = cmd.largeArc,
                    clockwise = cmd.clockwise,
                    x2 = cmd.end.x,
                    y2 = cmd.end.y,
                )
                curX = cmd.end.x
                curY = cmd.end.y
            }
            DrawPathCommand.Close -> {
                close()
                curX = startX
                curY = startY
            }
        }
    }
}

internal fun DrawClipWindow.toComposeClipPath(): Path {
    val frameRect = Rect(
        left = frame.min.x.toFloat(),
        top = frame.min.y.toFloat(),
        right = frame.max.x.toFloat(),
        bottom = frame.max.y.toFloat(),
    )
    val framePath = Path().apply { addRect(frameRect) }
    if (cutouts.isEmpty() && circleCutouts.isEmpty()) {
        return framePath
    }
    var holesUnion: Path? = null
    for (cutout in cutouts) {
        val rect = Rect(
            left = cutout.min.x.toFloat(),
            top = cutout.min.y.toFloat(),
            right = cutout.max.x.toFloat(),
            bottom = cutout.max.y.toFloat(),
        )
        if (rect.width <= 0f || rect.height <= 0f) continue
        val next = Path().apply { addRect(rect) }
        val currentHoles = holesUnion
        holesUnion = if (currentHoles == null) {
            next
        } else {
            Path().apply { op(currentHoles, next, PathOperation.Union) }
        }
    }
    for (circle in circleCutouts) {
        if (circle.radius <= 0.0) continue
        val r = circle.radius.toFloat()
        val cx = circle.center.x.toFloat()
        val cy = circle.center.y.toFloat()
        val next = Path().apply { addOval(Rect(cx - r, cy - r, cx + r, cy + r)) }
        val currentHoles = holesUnion
        holesUnion = if (currentHoles == null) {
            next
        } else {
            Path().apply { op(currentHoles, next, PathOperation.Union) }
        }
    }
    val holes = holesUnion ?: return framePath
    return Path().apply { op(framePath, holes, PathOperation.Difference) }
}

private fun DrawLocalClip.toComposeClipPath(): Path = when (this) {
    is DrawLocalClip.Rect -> roundedRectPath(bounds, radius)
    is DrawLocalClip.TransformedRect -> {
        val p0 = transform.map(DrawPoint(bounds.x, bounds.y))
        val p1 = transform.map(DrawPoint(bounds.x + bounds.width, bounds.y))
        val p2 = transform.map(DrawPoint(bounds.x + bounds.width, bounds.y + bounds.height))
        val p3 = transform.map(DrawPoint(bounds.x, bounds.y + bounds.height))
        Path().apply {
            moveTo(p0.x.toFloat(), p0.y.toFloat())
            lineTo(p1.x.toFloat(), p1.y.toFloat())
            lineTo(p2.x.toFloat(), p2.y.toFloat())
            lineTo(p3.x.toFloat(), p3.y.toFloat())
            close()
        }
    }
}

private fun roundedRectPath(bounds: DrawBox, rawRadius: Double): Path = Path().apply {
    val rect = Rect(
        left = bounds.x.toFloat(),
        top = bounds.y.toFloat(),
        right = (bounds.x + bounds.width).toFloat(),
        bottom = (bounds.y + bounds.height).toFloat(),
    )
    val clamped = rawRadius
        .coerceIn(0.0, min(abs(bounds.width), abs(bounds.height)) / 2.0)
        .toFloat()
    if (clamped <= 0f) {
        addRect(rect)
    } else {
        addRoundRect(RoundRect(rect, CornerRadius(clamped, clamped)))
    }
}

private fun DrawStroke.composeStroke(): Stroke = Stroke(
    width = width.toFloat(),
    cap = when (lineCap) {
        DrawLineCap.Butt -> StrokeCap.Butt
        DrawLineCap.Round -> StrokeCap.Round
        DrawLineCap.Square -> StrokeCap.Square
    },
    join = when (lineJoin) {
        DrawLineJoin.Miter -> StrokeJoin.Miter
        DrawLineJoin.Round -> StrokeJoin.Round
        DrawLineJoin.Bevel -> StrokeJoin.Bevel
    },
    pathEffect = dash
        ?.takeIf { it.first > 0.0 || it.second > 0.0 }
        ?.let { (on, off) ->
            PathEffect.dashPathEffect(floatArrayOf(on.toFloat(), off.toFloat()), 0f)
        },
)

internal val DrawColor.composeColor: Color
    get() = Color(
        red = (red / 255.0).toFloat().coerceIn(0f, 1f),
        green = (green / 255.0).toFloat().coerceIn(0f, 1f),
        blue = (blue / 255.0).toFloat().coerceIn(0f, 1f),
        alpha = alpha.toFloat().coerceIn(0f, 1f),
    )

// --- Endpoint Tangent & Hit-Testing Helpers ---

private data class EndpointTangent(val point: DrawPoint, val angleDeg: Double)

private fun startEndpointTangent(commands: List<DrawPathCommand>): EndpointTangent? {
    var start: DrawPoint? = null
    for (cmd in commands) {
        when (cmd) {
            is DrawPathCommand.MoveTo -> start = cmd.end
            is DrawPathCommand.LineTo -> if (start != null && cmd.end != start) {
                return EndpointTangent(start, angleDegrees(start, cmd.end))
            }
            is DrawPathCommand.QuadTo -> if (start != null) {
                val target = if (cmd.control != start) cmd.control else cmd.end
                if (target != start) return EndpointTangent(start, angleDegrees(start, target))
            }
            is DrawPathCommand.CubicTo -> if (start != null) {
                val target = when {
                    cmd.control1 != start -> cmd.control1
                    cmd.control2 != start -> cmd.control2
                    else -> cmd.end
                }
                if (target != start) return EndpointTangent(start, angleDegrees(start, target))
            }
            is DrawPathCommand.ArcTo -> if (start != null && cmd.end != start) {
                return EndpointTangent(start, angleDegrees(start, cmd.end))
            }
            DrawPathCommand.Close -> Unit
        }
    }
    return start?.let { EndpointTangent(it, 0.0) }
}

private fun endEndpointTangent(commands: List<DrawPathCommand>): EndpointTangent? {
    var cur: DrawPoint? = null
    var moveStart: DrawPoint? = null
    var lastTangent: EndpointTangent? = null
    for (cmd in commands) {
        when (cmd) {
            is DrawPathCommand.MoveTo -> {
                cur = cmd.end
                moveStart = cmd.end
            }
            is DrawPathCommand.LineTo -> {
                if (cur != null && cmd.end != cur) {
                    lastTangent = EndpointTangent(cmd.end, angleDegrees(cur, cmd.end))
                }
                cur = cmd.end
            }
            is DrawPathCommand.QuadTo -> {
                if (cur != null) {
                    val from = if (cmd.control != cmd.end) cmd.control else cur
                    if (from != cmd.end) {
                        lastTangent = EndpointTangent(cmd.end, angleDegrees(from, cmd.end))
                    }
                }
                cur = cmd.end
            }
            is DrawPathCommand.CubicTo -> {
                if (cur != null) {
                    val from = when {
                        cmd.control2 != cmd.end -> cmd.control2
                        cmd.control1 != cmd.end -> cmd.control1
                        else -> cur
                    }
                    if (from != cmd.end) {
                        lastTangent = EndpointTangent(cmd.end, angleDegrees(from, cmd.end))
                    }
                }
                cur = cmd.end
            }
            is DrawPathCommand.ArcTo -> {
                if (cur != null && cmd.end != cur) {
                    lastTangent = EndpointTangent(cmd.end, angleDegrees(cur, cmd.end))
                }
                cur = cmd.end
            }
            DrawPathCommand.Close -> {
                if (cur != null && moveStart != null && cur != moveStart) {
                    lastTangent = EndpointTangent(moveStart, angleDegrees(cur, moveStart))
                }
                cur = moveStart
            }
        }
    }
    return lastTangent ?: cur?.let { EndpointTangent(it, 0.0) }
}

private fun angleDegrees(from: DrawPoint, to: DrawPoint): Double =
    atan2(to.y - from.y, to.x - from.x) * 180.0 / PI

private data class InteractiveGroupRegion(
    val bounds: Rect,
    val event: DrawGroupInteractionEvent,
)

private fun computeInteractiveGroupRegions(drawList: MermanDrawList): List<InteractiveGroupRegion> =
    drawList.groups.mapNotNull { group ->
        val interaction = group.interaction ?: return@mapNotNull null
        val localBounds = computeGroupLocalBounds(group) ?: return@mapNotNull null
        val diagramBounds = group.effects?.transform?.let { tx ->
            val corners = listOf(
                tx.map(DrawPoint(localBounds.left.toDouble(), localBounds.top.toDouble())),
                tx.map(DrawPoint(localBounds.right.toDouble(), localBounds.top.toDouble())),
                tx.map(DrawPoint(localBounds.right.toDouble(), localBounds.bottom.toDouble())),
                tx.map(DrawPoint(localBounds.left.toDouble(), localBounds.bottom.toDouble())),
            )
            Rect(
                left = corners.minOf { it.x }.toFloat(),
                top = corners.minOf { it.y }.toFloat(),
                right = corners.maxOf { it.x }.toFloat(),
                bottom = corners.maxOf { it.y }.toFloat(),
            )
        } ?: localBounds
        InteractiveGroupRegion(
            bounds = diagramBounds,
            event = DrawGroupInteractionEvent(
                groupId = group.id,
                role = group.role,
                interaction = interaction,
            ),
        )
    }

private fun computeGroupLocalBounds(group: DrawGroup): Rect? {
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY

    fun include(rect: Rect) {
        if (rect.isEmpty) return
        minX = min(minX, rect.left)
        minY = min(minY, rect.top)
        maxX = max(maxX, rect.right)
        maxY = max(maxY, rect.bottom)
    }

    for (item in group.items) {
        when (item) {
            is DrawItem.Rect -> include(
                Rect(
                    item.bounds.x.toFloat(),
                    item.bounds.y.toFloat(),
                    (item.bounds.x + item.bounds.width).toFloat(),
                    (item.bounds.y + item.bounds.height).toFloat(),
                ),
            )
            is DrawItem.Circle -> {
                val cx = item.center.x.toFloat()
                val cy = item.center.y.toFloat()
                val r = item.radius.toFloat()
                include(Rect(cx - r, cy - r, cx + r, cy + r))
            }
            is DrawItem.Ellipse -> {
                val cx = item.center.x.toFloat()
                val cy = item.center.y.toFloat()
                val rx = item.radii.x.toFloat()
                val ry = item.radii.y.toFloat()
                include(Rect(cx - rx, cy - ry, cx + rx, cy + ry))
            }
            is DrawItem.Polygon -> if (item.points.isNotEmpty()) {
                include(
                    Rect(
                        item.points.minOf { it.x }.toFloat(),
                        item.points.minOf { it.y }.toFloat(),
                        item.points.maxOf { it.x }.toFloat(),
                        item.points.maxOf { it.y }.toFloat(),
                    ),
                )
            }
            is DrawItem.Path -> include(item.path.commands.toComposePath().getBounds())
            is DrawItem.WindowedPath -> include(item.path.commands.toComposePath().getBounds())
            is DrawItem.Text -> item.reservedBounds?.let { b ->
                include(Rect(b.x.toFloat(), b.y.toFloat(), (b.x + b.width).toFloat(), (b.y + b.height).toFloat()))
            }
            is DrawItem.TextRuns -> item.reservedBounds?.let { b ->
                include(Rect(b.x.toFloat(), b.y.toFloat(), (b.x + b.width).toFloat(), (b.y + b.height).toFloat()))
            }
        }
    }

    if (!minX.isFinite() || !minY.isFinite() || !maxX.isFinite() || !maxY.isFinite()) {
        return null
    }
    return Rect(minX, minY, maxX, maxY)
}

private fun screenToDiagramPoint(
    tapOffset: Offset,
    canvasSize: IntSize,
    drawList: MermanDrawList,
): Offset? {
    val viewport = drawList.viewport
    val viewBox = viewport.viewBox
    if (canvasSize.width <= 0 || canvasSize.height <= 0 || viewBox.width <= 0.0 || viewBox.height <= 0.0) {
        return null
    }
    val fitScale = min(
        canvasSize.width.toFloat() / viewport.width.toFloat(),
        canvasSize.height.toFloat() / viewport.height.toFloat(),
    )
    if (!fitScale.isFinite() || fitScale <= 0f) return null
    val scaleX = (viewport.width / viewBox.width).toFloat() * fitScale
    val scaleY = (viewport.height / viewBox.height).toFloat() * fitScale
    val offsetX = (canvasSize.width - viewport.width.toFloat() * fitScale) / 2f -
        viewBox.x.toFloat() * scaleX
    val offsetY = (canvasSize.height - viewport.height.toFloat() * fitScale) / 2f -
        viewBox.y.toFloat() * scaleY
    return Offset(
        x = (tapOffset.x - offsetX) / scaleX,
        y = (tapOffset.y - offsetY) / scaleY,
    )
}
