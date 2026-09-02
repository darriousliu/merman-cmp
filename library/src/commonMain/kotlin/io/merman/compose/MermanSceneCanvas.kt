package io.merman.compose

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import io.merman.scene.MermanScene
import io.merman.scene.MermanSceneException
import io.merman.scene.SceneBlendMode
import io.merman.scene.SceneColor
import io.merman.scene.SceneCommand
import io.merman.scene.SceneFillRule
import io.merman.scene.SceneGradientSpread
import io.merman.scene.ScenePaint
import io.merman.scene.ScenePaintOrder
import io.merman.scene.ScenePathCommand
import io.merman.scene.ScenePoint
import io.merman.scene.SceneStroke
import io.merman.scene.SceneStrokeCap
import io.merman.scene.SceneStrokeJoin
import io.merman.scene.SceneTextAnchor
import io.merman.scene.SceneTextBaseline
import io.merman.scene.SceneTextLine
import io.merman.scene.SceneTextRun
import io.merman.scene.SceneTransform
import kotlin.math.min

/** Draws a decoded [MermanScene] with Compose primitives on every supported target. */
@Composable
fun MermanSceneCanvas(
    scene: MermanScene,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer(cacheSize = 128)
    val images = remember(scene) { decodeSceneImages(scene) }
    Canvas(modifier = modifier) {
        scene.background?.let { drawRect(it.composeColor) }
        val viewport = scene.viewport
        val fitScale = min(
            size.width / viewport.width.toFloat(),
            size.height / viewport.height.toFloat(),
        )
        if (!fitScale.isFinite() || fitScale <= 0f) return@Canvas
        val translatedX = (size.width - viewport.width.toFloat() * fitScale) / 2f -
            viewport.minX.toFloat() * fitScale
        val translatedY = (size.height - viewport.height.toFloat() * fitScale) / 2f -
            viewport.minY.toFloat() * fitScale
        withTransform({
            translate(translatedX, translatedY)
            scale(fitScale, fitScale, pivot = Offset.Zero)
        }) {
            SceneCommandPainter(this, scene.commands, textMeasurer, images).drawAll()
        }
    }
}

private class SceneCommandPainter(
    private val scope: DrawScope,
    private val commands: List<SceneCommand>,
    private val textMeasurer: TextMeasurer,
    private val images: Map<String, ImageBitmap>,
) {
    fun drawAll() {
        val consumed = drawRange(start = 0, inheritedOpacity = 1f, blendMode = BlendMode.SrcOver)
        check(consumed == commands.size) { "Merman Scene command traversal ended early" }
    }

    private fun drawRange(
        start: Int,
        inheritedOpacity: Float,
        blendMode: BlendMode,
    ): Int {
        var index = start
        while (index < commands.size) {
            when (val command = commands[index]) {
                is SceneCommand.PushGroup -> {
                    if (command.shadow != null) {
                        throw MermanSceneException(
                            "Unsupported Merman Scene feature: group drop shadows",
                        )
                    }
                    var next = index + 1
                    scope.withTransform({
                        transform(command.transform.composeMatrix())
                        command.clipPath?.let { clipPath(it.composePath()) }
                    }) {
                        next = SceneCommandPainter(this, commands, textMeasurer, images).drawRange(
                            start = index + 1,
                            inheritedOpacity = inheritedOpacity * command.opacity.safeAlpha(),
                            blendMode = command.blendMode.composeBlendMode,
                        )
                    }
                    index = next
                }

                SceneCommand.PopGroup -> return index + 1
                is SceneCommand.DrawPath -> {
                    scope.drawScenePath(command, inheritedOpacity, blendMode)
                    index += 1
                }
                is SceneCommand.DrawText -> {
                    scope.withTransform({ transform(command.transform.composeMatrix()) }) {
                        command.lines.forEach { line ->
                            drawSceneTextLine(
                                line = line,
                                textMeasurer = textMeasurer,
                                opacity = inheritedOpacity,
                                blendMode = blendMode,
                            )
                        }
                    }
                    index += 1
                }
                is SceneCommand.DrawGlyph -> {
                    scope.drawSceneGlyph(command, textMeasurer, inheritedOpacity, blendMode)
                    index += 1
                }
                is SceneCommand.DrawImage -> {
                    scope.drawSceneImage(command, images, inheritedOpacity, blendMode)
                    index += 1
                }
            }
        }
        return index
    }
}

private fun DrawScope.drawScenePath(
    command: SceneCommand.DrawPath,
    inheritedOpacity: Float,
    blendMode: BlendMode,
) {
    val path = command.path.composePath().apply {
        fillType = when (command.fillRule) {
            SceneFillRule.NonZero -> PathFillType.NonZero
            SceneFillRule.EvenOdd -> PathFillType.EvenOdd
        }
    }
    val alpha = inheritedOpacity * command.opacity.safeAlpha()
    fun fill() {
        val paint = command.fill ?: return
        drawPath(
            path = path,
            brush = paint.composeBrush(),
            alpha = alpha,
            style = Fill,
            blendMode = blendMode,
        )
    }
    fun stroke() {
        val stroke = command.stroke ?: return
        drawPath(
            path = path,
            brush = stroke.paint.composeBrush(),
            alpha = alpha * stroke.opacity.safeAlpha(),
            style = stroke.composeStyle(),
            blendMode = blendMode,
        )
    }
    when (command.paintOrder) {
        ScenePaintOrder.FillThenStroke -> {
            fill()
            stroke()
        }
        ScenePaintOrder.StrokeThenFill -> {
            stroke()
            fill()
        }
    }
}

private fun DrawScope.drawSceneTextLine(
    line: SceneTextLine,
    textMeasurer: TextMeasurer,
    opacity: Float,
    blendMode: BlendMode,
) {
    if (line.runs.isEmpty()) return
    val text = line.annotatedString(this, opacity)
    val layout = textMeasurer.measure(
        text = text,
        softWrap = false,
        maxLines = 1,
    )
    val anchorOffset = when (line.anchor) {
        SceneTextAnchor.Start -> 0f
        SceneTextAnchor.Middle -> layout.size.width / 2f
        SceneTextAnchor.End -> layout.size.width.toFloat()
    }
    // Resolve the origin against the scene's own line metrics rather than Compose's line box.
    // A line box carries platform leading and asymmetric ascent, so deriving `central` from it
    // drops the text below where the engine placed it, and by a different amount on every text
    // stack. The scene reports the ascent and descent the engine laid the diagram out with.
    val baselineFromOrigin = line.baselineFromOrigin()
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(
            x = line.origin.x.toFloat() - anchorOffset,
            y = line.origin.y.toFloat() + baselineFromOrigin - layout.firstBaseline,
        ),
        blendMode = blendMode,
    )
}

/**
 * How far below [SceneTextLine.origin] the alphabetic baseline sits, in scene units.
 *
 * Scenes whose line metrics are missing or degenerate fall back to Merman's own `svg-like` model,
 * which is what its layout uses when it has nothing better.
 */
internal fun SceneTextLine.baselineFromOrigin(): Float {
    val usableMetrics = ascent.isFinite() && descent.isFinite() && ascent + descent > 0.0
    val ascentPx = if (usableMetrics) ascent else runs.first().fontSize * DEFAULT_ASCENT_EM
    val descentPx = if (usableMetrics) descent else runs.first().fontSize * DEFAULT_DESCENT_EM
    return when (baseline) {
        SceneTextBaseline.Alphabetic -> 0.0
        SceneTextBaseline.Central -> (ascentPx - descentPx) / 2.0
        SceneTextBaseline.Hanging -> ascentPx
        SceneTextBaseline.Ideographic -> -descentPx
    }.toFloat()
}

/** Merman's font-agnostic vertical model, mirrored for scenes that report no line metrics. */
private const val DEFAULT_ASCENT_EM = 0.8
private const val DEFAULT_DESCENT_EM = 0.2

private fun DrawScope.drawSceneImage(
    command: SceneCommand.DrawImage,
    images: Map<String, ImageBitmap>,
    inheritedOpacity: Float,
    blendMode: BlendMode,
) {
    // Resources the platform codec rejected were dropped while decoding; draw nothing for them.
    val image = images[command.resourceId] ?: return
    val destination = command.destination
    if (destination.width <= 0.0 || destination.height <= 0.0 || image.width == 0 || image.height == 0) {
        return
    }
    withTransform({
        translate(destination.x.toFloat(), destination.y.toFloat())
        scale(
            destination.width.toFloat() / image.width,
            destination.height.toFloat() / image.height,
            pivot = Offset.Zero,
        )
    }) {
        drawImage(
            image = image,
            alpha = inheritedOpacity * command.opacity.safeAlpha(),
            blendMode = blendMode,
        )
    }
}

private fun DrawScope.drawSceneGlyph(
    command: SceneCommand.DrawGlyph,
    textMeasurer: TextMeasurer,
    opacity: Float,
    blendMode: BlendMode,
) {
    val text = command.character.codePointString() ?: return
    val fontSize = command.scale.toFloat().toSp()
    val layout = textMeasurer.measure(
        text = text,
        style = androidx.compose.ui.text.TextStyle(
            color = command.color.composeColor.copy(
                alpha = command.color.composeColor.alpha * opacity,
            ),
            fontSize = fontSize,
            fontFamily = command.fontKey.sceneFontFamily(),
            fontWeight = if ("Bold" in command.fontKey) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if ("Italic" in command.fontKey) FontStyle.Italic else FontStyle.Normal,
        ),
        softWrap = false,
        maxLines = 1,
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(
            command.origin.x.toFloat(),
            command.origin.y.toFloat() - layout.firstBaseline,
        ),
        blendMode = blendMode,
    )
}

private fun SceneTextLine.annotatedString(scope: DrawScope, opacity: Float): AnnotatedString =
    buildAnnotatedString {
        runs.forEach { run ->
            val start = length
            append(run.text)
            addStyle(run.spanStyle(scope, opacity), start, length)
        }
    }

private fun SceneTextRun.spanStyle(scope: DrawScope, inheritedOpacity: Float): SpanStyle {
    val color = fill.composeTextColor().copy(
        alpha = fill.composeTextColor().alpha * opacity.safeAlpha() * inheritedOpacity,
    )
    val decorations = buildList {
        if (underline) add(TextDecoration.Underline)
        if (strikeThrough) add(TextDecoration.LineThrough)
    }
    return SpanStyle(
        color = color,
        fontSize = with(scope) { fontSize.toFloat().toSp() },
        fontWeight = FontWeight(fontWeight.coerceIn(1, 1000)),
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontFamily = fontFamilies.sceneFontFamily(),
        letterSpacing = with(scope) { letterSpacing.toFloat().toSp() },
        textDecoration = if (decorations.isEmpty()) null else TextDecoration.combine(decorations),
    )
}

private fun List<ScenePathCommand>.composePath(): Path = Path().apply {
    this@composePath.forEach { command ->
        when (command) {
            is ScenePathCommand.MoveTo -> moveTo(command.point.x.toFloat(), command.point.y.toFloat())
            is ScenePathCommand.LineTo -> lineTo(command.point.x.toFloat(), command.point.y.toFloat())
            is ScenePathCommand.QuadTo -> quadraticTo(
                command.control.x.toFloat(),
                command.control.y.toFloat(),
                command.end.x.toFloat(),
                command.end.y.toFloat(),
            )
            is ScenePathCommand.CubicTo -> cubicTo(
                command.control1.x.toFloat(),
                command.control1.y.toFloat(),
                command.control2.x.toFloat(),
                command.control2.y.toFloat(),
                command.end.x.toFloat(),
                command.end.y.toFloat(),
            )
            ScenePathCommand.Close -> close()
        }
    }
}

private fun SceneStroke.composeStyle(): Stroke = Stroke(
    width = width.toFloat(),
    miter = miterLimit.toFloat(),
    cap = when (cap) {
        SceneStrokeCap.Butt -> StrokeCap.Butt
        SceneStrokeCap.Round -> StrokeCap.Round
        SceneStrokeCap.Square -> StrokeCap.Square
    },
    join = when (join) {
        SceneStrokeJoin.Miter -> StrokeJoin.Miter
        SceneStrokeJoin.Round -> StrokeJoin.Round
        SceneStrokeJoin.Bevel -> StrokeJoin.Bevel
    },
    pathEffect = dash
        .takeIf { it.isNotEmpty() }
        ?.map(Double::toFloat)
        ?.toFloatArray()
        ?.let { PathEffect.dashPathEffect(it, dashOffset.toFloat()) },
)

private fun ScenePaint.composeBrush(): Brush = when (this) {
    is ScenePaint.Solid -> SolidColor(color.composeColor)
    is ScenePaint.LinearGradient -> {
        val mappedStart = transform.map(start)
        val mappedEnd = transform.map(end)
        Brush.linearGradient(
            colorStops = stops.map { it.offset.toFloat() to it.color.composeColor }.toTypedArray(),
            start = Offset(mappedStart.x.toFloat(), mappedStart.y.toFloat()),
            end = Offset(mappedEnd.x.toFloat(), mappedEnd.y.toFloat()),
            tileMode = spread.composeTileMode,
        )
    }
    is ScenePaint.RadialGradient -> {
        val mappedCenter = transform.map(center)
        val mappedRadius = radius.toFloat() *
            ((transform.scaleX + transform.scaleY) / 2.0).toFloat()
        Brush.radialGradient(
            colorStops = stops.map { it.offset.toFloat() to it.color.composeColor }.toTypedArray(),
            center = Offset(mappedCenter.x.toFloat(), mappedCenter.y.toFloat()),
            radius = mappedRadius,
            tileMode = spread.composeTileMode,
        )
    }
}

private fun ScenePaint?.composeTextColor(): Color = when (this) {
    is ScenePaint.Solid -> color.composeColor
    is ScenePaint.LinearGradient -> stops.firstOrNull()?.color?.composeColor ?: Color.Black
    is ScenePaint.RadialGradient -> stops.firstOrNull()?.color?.composeColor ?: Color.Black
    null -> Color.Black
}

private val SceneColor.composeColor: Color
    get() = Color(red, green, blue, alpha)

private val SceneGradientSpread.composeTileMode: TileMode
    get() = when (this) {
        SceneGradientSpread.Pad -> TileMode.Clamp
        SceneGradientSpread.Reflect -> TileMode.Mirror
        SceneGradientSpread.Repeat -> TileMode.Repeated
    }

private val SceneBlendMode.composeBlendMode: BlendMode
    get() = when (this) {
        SceneBlendMode.SourceOver -> BlendMode.SrcOver
        SceneBlendMode.Multiply -> BlendMode.Multiply
    }

private fun SceneTransform.composeMatrix(): Matrix = Matrix().also { matrix ->
    matrix[0, 0] = scaleX.toFloat()
    matrix[0, 1] = skewY.toFloat()
    matrix[1, 0] = skewX.toFloat()
    matrix[1, 1] = scaleY.toFloat()
    matrix[3, 0] = translateX.toFloat()
    matrix[3, 1] = translateY.toFloat()
}

private fun SceneTransform.map(point: ScenePoint): ScenePoint = ScenePoint(
    x = scaleX * point.x + skewX * point.y + translateX,
    y = skewY * point.x + scaleY * point.y + translateY,
)

private fun Int.codePointString(): String? = when {
    this !in 0..0x10FFFF || this in 0xD800..0xDFFF -> null
    this <= 0xFFFF -> this.toChar().toString()
    else -> {
        val scalar = this - 0x10000
        val high = ((scalar ushr 10) + 0xD800).toChar()
        val low = ((scalar and 0x3FF) + 0xDC00).toChar()
        "$high$low"
    }
}

private fun Double.safeAlpha(): Float = toFloat().coerceIn(0f, 1f)
