@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package io.merman.scene

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonClassDiscriminator

const val MERMAN_SCENE_VERSION: Int = 1
const val MERMAN_SCENE_MEDIA_TYPE: String = "application/vnd.merman.scene+json"

@Serializable
data class MermanScene(
    val version: Int,
    val viewport: SceneViewport,
    val background: SceneColor? = null,
    val resources: SceneResources = SceneResources(),
    val commands: List<SceneCommand> = emptyList(),
) {
    fun validate(): MermanScene {
        if (version != MERMAN_SCENE_VERSION) {
            throw MermanSceneException(
                "Unsupported Merman Scene version $version; expected $MERMAN_SCENE_VERSION",
            )
        }
        viewport.validate()
        var groupDepth = 0
        commands.forEachIndexed { index, command ->
            command.validate(index)
            when (command) {
                is SceneCommand.PushGroup -> groupDepth += 1
                SceneCommand.PopGroup -> {
                    if (groupDepth == 0) {
                        throw MermanSceneException("Scene group stack underflow at command $index")
                    }
                    groupDepth -= 1
                }
                else -> Unit
            }
        }
        if (groupDepth != 0) {
            throw MermanSceneException("Scene group stack is unbalanced by $groupDepth group(s)")
        }
        return this
    }

    companion object {
        private val decoder = Json {
            ignoreUnknownKeys = false
            explicitNulls = false
        }

        fun decode(json: String): MermanScene = try {
            decoder.decodeFromString(serializer(), json).validate()
        } catch (error: MermanSceneException) {
            throw error
        } catch (error: Throwable) {
            throw MermanSceneException("Invalid Merman Scene JSON: ${error.message}", error)
        }
    }
}

class MermanSceneException(
    message: String,
    cause: Throwable? = null,
) : IllegalArgumentException(message, cause)

@Serializable
data class SceneViewport(
    val minX: Double,
    val minY: Double,
    val width: Double,
    val height: Double,
) {
    internal fun validate() {
        if (!minX.isFinite() || !minY.isFinite() || !width.isFinite() || !height.isFinite() ||
            width <= 0.0 || height <= 0.0
        ) {
            throw MermanSceneException("Scene viewport must contain finite positive dimensions")
        }
    }
}

@Serializable
data class ScenePoint(val x: Double, val y: Double)

@Serializable
data class SceneRect(val x: Double, val y: Double, val width: Double, val height: Double)

@Serializable
data class SceneTransform(
    val scaleX: Double = 1.0,
    val skewY: Double = 0.0,
    val skewX: Double = 0.0,
    val scaleY: Double = 1.0,
    val translateX: Double = 0.0,
    val translateY: Double = 0.0,
)

@Serializable
data class SceneColor(
    val red: Int,
    val green: Int,
    val blue: Int,
    val alpha: Int,
) {
    init {
        require(red in 0..255 && green in 0..255 && blue in 0..255 && alpha in 0..255) {
            "Scene color components must be bytes"
        }
    }
}

@Serializable
data class SceneGradientStop(val offset: Double, val color: SceneColor)

@Serializable
enum class SceneGradientSpread {
    @SerialName("pad") Pad,
    @SerialName("reflect") Reflect,
    @SerialName("repeat") Repeat,
}

@Serializable
@JsonClassDiscriminator("kind")
sealed interface ScenePaint {
    @Serializable
    @SerialName("solid")
    data class Solid(val color: SceneColor) : ScenePaint

    @Serializable
    @SerialName("linearGradient")
    data class LinearGradient(
        val start: ScenePoint,
        val end: ScenePoint,
        val stops: List<SceneGradientStop>,
        val transform: SceneTransform = SceneTransform(),
        val spread: SceneGradientSpread,
    ) : ScenePaint

    @Serializable
    @SerialName("radialGradient")
    data class RadialGradient(
        val center: ScenePoint,
        val radius: Double,
        val focal: ScenePoint,
        val stops: List<SceneGradientStop>,
        val transform: SceneTransform = SceneTransform(),
        val spread: SceneGradientSpread,
    ) : ScenePaint
}

@Serializable
enum class SceneStrokeCap {
    @SerialName("butt") Butt,
    @SerialName("round") Round,
    @SerialName("square") Square,
}

@Serializable
enum class SceneStrokeJoin {
    @SerialName("miter") Miter,
    @SerialName("round") Round,
    @SerialName("bevel") Bevel,
}

@Serializable
data class SceneStroke(
    val paint: ScenePaint,
    val width: Double,
    val cap: SceneStrokeCap,
    val join: SceneStrokeJoin,
    val miterLimit: Double,
    val dash: List<Double> = emptyList(),
    val dashOffset: Double = 0.0,
    val opacity: Double = 1.0,
)

@Serializable
@JsonClassDiscriminator("op")
sealed interface ScenePathCommand {
    @Serializable
    @SerialName("moveTo")
    data class MoveTo(val point: ScenePoint) : ScenePathCommand

    @Serializable
    @SerialName("lineTo")
    data class LineTo(val point: ScenePoint) : ScenePathCommand

    @Serializable
    @SerialName("quadTo")
    data class QuadTo(val control: ScenePoint, val end: ScenePoint) : ScenePathCommand

    @Serializable
    @SerialName("cubicTo")
    data class CubicTo(
        val control1: ScenePoint,
        val control2: ScenePoint,
        val end: ScenePoint,
    ) : ScenePathCommand

    @Serializable
    @SerialName("close")
    data object Close : ScenePathCommand
}

@Serializable
enum class SceneFillRule {
    @SerialName("nonZero") NonZero,
    @SerialName("evenOdd") EvenOdd,
}

@Serializable
enum class ScenePaintOrder {
    @SerialName("fillThenStroke") FillThenStroke,
    @SerialName("strokeThenFill") StrokeThenFill,
}

@Serializable
data class SceneTextRun(
    val text: String,
    val fontFamilies: List<String> = emptyList(),
    val fontSize: Double,
    val fontWeight: Int,
    val italic: Boolean,
    val letterSpacing: Double = 0.0,
    val wordSpacing: Double = 0.0,
    val fill: ScenePaint? = null,
    val stroke: SceneStroke? = null,
    val opacity: Double = 1.0,
    val underline: Boolean = false,
    val strikeThrough: Boolean = false,
)

@Serializable
enum class SceneTextAnchor {
    @SerialName("start") Start,
    @SerialName("middle") Middle,
    @SerialName("end") End,
}

@Serializable
data class SceneTextLine(
    val origin: ScenePoint,
    val anchor: SceneTextAnchor,
    val advance: Double,
    val ascent: Double,
    val descent: Double,
    val runs: List<SceneTextRun> = emptyList(),
)

@Serializable
data class SceneElementMetadata(
    val id: String,
    val role: String? = null,
    val label: String? = null,
    val tooltip: String? = null,
    val link: String? = null,
)

@Serializable
enum class SceneBlendMode {
    @SerialName("sourceOver") SourceOver,
    @SerialName("multiply") Multiply,
}

@Serializable
data class SceneDropShadow(
    val offsetX: Double,
    val offsetY: Double,
    val color: SceneColor,
)

@Serializable
@JsonClassDiscriminator("type")
sealed interface SceneCommand {
    @Serializable
    @SerialName("pushGroup")
    data class PushGroup(
        val transform: SceneTransform = SceneTransform(),
        val opacity: Double = 1.0,
        val blendMode: SceneBlendMode,
        val clipPath: List<ScenePathCommand>? = null,
        val shadow: SceneDropShadow? = null,
        val element: SceneElementMetadata? = null,
    ) : SceneCommand

    @Serializable
    @SerialName("popGroup")
    data object PopGroup : SceneCommand

    @Serializable
    @SerialName("drawPath")
    data class DrawPath(
        val path: List<ScenePathCommand>,
        val fill: ScenePaint? = null,
        val fillRule: SceneFillRule,
        val stroke: SceneStroke? = null,
        val paintOrder: ScenePaintOrder,
        val opacity: Double = 1.0,
        val element: SceneElementMetadata? = null,
    ) : SceneCommand

    @Serializable
    @SerialName("drawText")
    data class DrawText(
        val lines: List<SceneTextLine>,
        val transform: SceneTransform = SceneTransform(),
        val paintOrder: ScenePaintOrder,
        val element: SceneElementMetadata? = null,
    ) : SceneCommand

    @Serializable
    @SerialName("drawGlyph")
    data class DrawGlyph(
        val fontKey: String,
        val character: Int,
        val origin: ScenePoint,
        val scale: Double,
        val color: SceneColor,
    ) : SceneCommand

    @Serializable
    @SerialName("drawImage")
    data class DrawImage(
        val resourceId: String,
        val destination: SceneRect,
        val opacity: Double,
        val element: SceneElementMetadata? = null,
    ) : SceneCommand
}

@Serializable
data class SceneImageResource(
    val id: String,
    val mediaType: String,
    val dataBase64: String,
)

@Serializable
data class SceneResources(val images: List<SceneImageResource> = emptyList())

private fun SceneCommand.validate(index: Int) {
    fun requireOpacity(value: Double, field: String) {
        if (!value.isFinite() || value !in 0.0..1.0) {
            throw MermanSceneException("Scene command $index has invalid $field")
        }
    }
    when (this) {
        is SceneCommand.PushGroup -> requireOpacity(opacity, "group opacity")
        is SceneCommand.DrawPath -> {
            if (path.isEmpty()) throw MermanSceneException("Scene command $index has an empty path")
            requireOpacity(opacity, "path opacity")
            stroke?.let {
                if (!it.width.isFinite() || it.width < 0.0) {
                    throw MermanSceneException("Scene command $index has invalid stroke width")
                }
                requireOpacity(it.opacity, "stroke opacity")
            }
        }
        is SceneCommand.DrawText -> {
            if (lines.isEmpty()) throw MermanSceneException("Scene command $index has no text lines")
        }
        is SceneCommand.DrawGlyph -> {
            if (character !in 0..0x10FFFF || !scale.isFinite() || scale <= 0.0) {
                throw MermanSceneException("Scene command $index has an invalid glyph")
            }
        }
        is SceneCommand.DrawImage -> requireOpacity(opacity, "image opacity")
        SceneCommand.PopGroup -> Unit
    }
}
