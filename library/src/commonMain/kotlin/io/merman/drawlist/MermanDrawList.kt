package io.merman.drawlist

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** Thrown when a DrawList JSON payload violates the DrawList v1 wire contract. */
class MermanDrawListException(
    message: String,
    cause: Throwable? = null,
) : IllegalArgumentException(message, cause)

/**
 * Owned, renderer-neutral DrawList v1 (`schemaVersion: 1`) representation emitted by Merman's
 * `draw-list-json` and `draw-list-bin` (`MDLB`) operations.
 */
data class MermanDrawList(
    val schemaVersion: Int,
    val family: String,
    val viewport: DrawViewport,
    val metadata: DrawMetadata,
    val markers: List<DrawMarker>,
    val groups: List<DrawGroup>,
    val edgeLayers: DrawEdgeLayers,
) {
    companion object {
        const val SCHEMA_VERSION: Int = 1

        private val json = Json {
            isLenient = false
            ignoreUnknownKeys = true
        }

        /** Decodes and validates a DrawList v1 JSON document. */
        fun decode(rawJson: String): MermanDrawList {
            val root = try {
                json.parseToJsonElement(rawJson)
            } catch (error: SerializationException) {
                throw MermanDrawListException("Invalid DrawList JSON: ${error.message}", error)
            }
            val obj = root as? JsonObject
                ?: throw MermanDrawListException("DrawList root must be a JSON object")
            return decodeDrawList(obj)
        }

        /** Decodes and validates a DrawListBin v1 (`MDLB`) binary payload. */
        fun decodeBinary(bytes: ByteArray): MermanDrawList = decodeDrawListBinary(bytes)
    }
}

data class DrawPoint(
    val x: Double,
    val y: Double,
)

data class DrawBox(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
)

/** RGBA color where [red], [green], [blue] are in `0.0..255.0` and [alpha] is in `0.0..1.0`. */
data class DrawColor(
    val red: Double,
    val green: Double,
    val blue: Double,
    val alpha: Double,
)

data class DrawViewport(
    val viewBox: DrawBox,
    val width: Double,
    val height: Double,
    val canvas: DrawColor?,
)

data class DrawMetadata(
    val title: String?,
    val description: String?,
)

enum class DrawMarkerUnits {
    UserSpaceOnUse,
    StrokeWidth,
}

sealed interface DrawMarkerOrient {
    data object Auto : DrawMarkerOrient
    data object AutoStartReverse : DrawMarkerOrient
    data class Angle(val degrees: Double) : DrawMarkerOrient
}

data class DrawMarkerPart(
    val commands: List<DrawPathCommand>,
    val paint: DrawPaint,
)

data class DrawMarker(
    val viewBox: DrawBox?,
    val reference: DrawPoint,
    val width: Double,
    val height: Double,
    val units: DrawMarkerUnits,
    val orient: DrawMarkerOrient,
    val roundStroke: Boolean,
    val commands: List<DrawPathCommand>,
    val paint: DrawPaint,
    val extraParts: List<DrawMarkerPart> = emptyList(),
    val overflowVisible: Boolean? = null,
)

enum class DrawRole(val wireName: String) {
    Depth("depth"),
    Node("node"),
    Edge("edge"),
    EdgeLabel("edge-label"),
    Cluster("cluster"),
    Note("note"),
    Activation("activation"),
    Annotation("annotation"),
}

data class DrawGroup(
    val id: String?,
    val role: DrawRole,
    val effects: DrawGroupEffects?,
    val interaction: DrawInteraction?,
    val items: List<DrawItem>,
)

data class DrawGroupEffects(
    val transform: DrawGroupTransform?,
    val opacity: Double?,
    val clip: DrawBox?,
)

/**
 * 2D affine transform represented by column basis vectors ([colX], [colY]) and [translation]:
 * `x' = colX.x * x + colY.x * y + translation.x`
 * `y' = colX.y * x + colY.y * y + translation.y`
 */
data class DrawGroupTransform(
    val colX: DrawPoint,
    val colY: DrawPoint,
    val translation: DrawPoint,
) {
    fun map(point: DrawPoint): DrawPoint = DrawPoint(
        x = colX.x * point.x + colY.x * point.y + translation.x,
        y = colX.y * point.x + colY.y * point.y + translation.y,
    )
}

data class DrawInteraction(
    val href: String?,
    val target: String?,
    val tooltip: String?,
)

enum class DrawLineCap {
    Butt,
    Round,
    Square,
}

enum class DrawLineJoin {
    Miter,
    Round,
    Bevel,
}

data class DrawStroke(
    val color: DrawColor,
    val width: Double,
    val dash: Pair<Double, Double>? = null,
    val lineCap: DrawLineCap = DrawLineCap.Butt,
    val lineJoin: DrawLineJoin = DrawLineJoin.Miter,
)

data class DrawPaint(
    val fill: DrawColor?,
    val stroke: DrawStroke?,
)

sealed interface DrawLocalClip {
    data class Rect(
        val bounds: DrawBox,
        val radius: Double,
    ) : DrawLocalClip

    data class TransformedRect(
        val bounds: DrawBox,
        val transform: DrawGroupTransform,
    ) : DrawLocalClip
}

sealed interface DrawPathCommand {
    data class MoveTo(val end: DrawPoint) : DrawPathCommand
    data class LineTo(val end: DrawPoint) : DrawPathCommand
    data class QuadTo(val control: DrawPoint, val end: DrawPoint) : DrawPathCommand
    data class CubicTo(
        val control1: DrawPoint,
        val control2: DrawPoint,
        val end: DrawPoint,
    ) : DrawPathCommand
    data class ArcTo(
        val radii: DrawPoint,
        val xAxisRotationDeg: Double,
        val largeArc: Boolean,
        val clockwise: Boolean,
        val end: DrawPoint,
    ) : DrawPathCommand
    data object Close : DrawPathCommand
}

data class DrawPath(
    val commands: List<DrawPathCommand>,
    val paint: DrawPaint,
    val startMarker: Int? = null,
    val endMarker: Int? = null,
    val clips: List<DrawLocalClip> = emptyList(),
)

data class DrawClipRect(
    val min: DrawPoint,
    val max: DrawPoint,
)

data class DrawClipCircle(
    val center: DrawPoint,
    val radius: Double,
)

data class DrawClipWindow(
    val frame: DrawClipRect,
    val cutouts: List<DrawClipRect>,
    val separateMarkers: Boolean,
    val circleCutouts: List<DrawClipCircle> = emptyList(),
)

enum class DrawTextAnchor {
    Start,
    Middle,
    End,
}

enum class DrawTextBaseline {
    Alphabetic,
    Central,
    Middle,
}

enum class DrawGenericFontFamily(val wireName: String) {
    Serif("serif"),
    SansSerif("sans-serif"),
    Monospace("monospace"),
    Cursive("cursive"),
    Fantasy("fantasy"),
    SystemUi("system-ui"),
}

sealed interface DrawFontFamily {
    data class Named(val name: String) : DrawFontFamily
    data class Generic(val family: DrawGenericFontFamily) : DrawFontFamily
}

enum class DrawFontStyle {
    Normal,
    Italic,
    Oblique,
}

data class DrawTextStyle(
    val families: List<DrawFontFamily>,
    val size: Double,
    val weight: Int?,
    val style: DrawFontStyle,
    val fill: DrawColor,
)

data class DrawTextRun(
    val text: String,
    val position: DrawPoint,
    val dy: Double,
)

sealed interface DrawItem {
    data class Rect(
        val bounds: DrawBox,
        val radius: Double,
        val paint: DrawPaint,
    ) : DrawItem

    data class Circle(
        val center: DrawPoint,
        val radius: Double,
        val paint: DrawPaint,
    ) : DrawItem

    data class Ellipse(
        val center: DrawPoint,
        val radii: DrawPoint,
        val paint: DrawPaint,
    ) : DrawItem

    data class Polygon(
        val points: List<DrawPoint>,
        val paint: DrawPaint,
    ) : DrawItem

    data class Path(
        val path: DrawPath,
    ) : DrawItem

    data class WindowedPath(
        val path: DrawPath,
        val window: DrawClipWindow,
    ) : DrawItem

    data class Text(
        val text: String,
        val position: DrawPoint,
        val dy: Double,
        val anchor: DrawTextAnchor,
        val baseline: DrawTextBaseline,
        val style: DrawTextStyle,
        val reservedBounds: DrawBox?,
    ) : DrawItem

    data class TextRuns(
        val runs: List<DrawTextRun>,
        val anchor: DrawTextAnchor,
        val baseline: DrawTextBaseline,
        val style: DrawTextStyle,
        val textLength: Double?,
        val reservedBounds: DrawBox?,
    ) : DrawItem
}

data class DrawSurfaceClip(
    val bounds: DrawBox,
    val radius: Double,
)

data class DrawEdgeLayer(
    val clip: Int,
    val color: DrawColor,
    val startMarker: Int? = null,
    val endMarker: Int? = null,
)

data class DrawEdgeLayers(
    val clips: List<DrawSurfaceClip?> = emptyList(),
    val paths: List<List<DrawEdgeLayer>> = emptyList(),
)

// --- Strict JSON Decoding ---

private fun decodeDrawList(obj: JsonObject): MermanDrawList {
    val schemaVersion = obj.reqInt("schemaVersion", "DrawList")
    if (schemaVersion != MermanDrawList.SCHEMA_VERSION) {
        throw MermanDrawListException(
            "Unsupported DrawList schemaVersion $schemaVersion; expected ${MermanDrawList.SCHEMA_VERSION}",
        )
    }
    val family = obj.reqString("family", "DrawList").also {
        if (it.isEmpty()) throw MermanDrawListException("DrawList.family must not be empty")
    }
    val viewport = decodeViewport(obj.reqObject("viewport", "DrawList"))
    val metadata = decodeMetadata(obj.reqObject("metadata", "DrawList"))
    val markers = obj.optArray("markers", "DrawList")?.mapIndexed { index, element ->
        decodeMarker(element.asObject("DrawList.markers[$index]"))
    } ?: emptyList()
    val groups = obj.reqArray("groups", "DrawList").mapIndexed { index, element ->
        decodeGroup(element.asObject("DrawList.groups[$index]"), markers.size)
    }
    val edgeLayers = obj.optObject("edgeLayers", "DrawList")
        ?.let { decodeEdgeLayers(it, markers.size) }
        ?: DrawEdgeLayers()

    if (edgeLayers.paths.isNotEmpty()) {
        val edgeItemCount = groups.asSequence()
            .filter { it.role == DrawRole.Edge }
            .sumOf { it.items.size }
        if (edgeLayers.paths.size != edgeItemCount) {
            throw MermanDrawListException(
                "DrawList.edgeLayers.paths has ${edgeLayers.paths.size} rows, expected $edgeItemCount",
            )
        }
    }

    return MermanDrawList(
        schemaVersion = schemaVersion,
        family = family,
        viewport = viewport,
        metadata = metadata,
        markers = markers,
        groups = groups,
        edgeLayers = edgeLayers,
    )
}

private fun decodeViewport(obj: JsonObject): DrawViewport {
    val viewBox = decodeBox(obj.reqObject("viewBox", "DrawViewport"), "DrawViewport.viewBox")
    val width = obj.reqPositiveDouble("width", "DrawViewport")
    val height = obj.reqPositiveDouble("height", "DrawViewport")
    if (viewBox.width <= 0.0 || viewBox.height <= 0.0) {
        throw MermanDrawListException("DrawViewport.viewBox width and height must be positive")
    }
    val canvas = obj.optObject("canvas", "DrawViewport")?.let { decodeColor(it, "DrawViewport.canvas") }
    return DrawViewport(
        viewBox = viewBox,
        width = width,
        height = height,
        canvas = canvas,
    )
}

private fun decodeMetadata(obj: JsonObject): DrawMetadata = DrawMetadata(
    title = obj.optString("title", "DrawMetadata"),
    description = obj.optString("description", "DrawMetadata"),
)

private fun decodeBox(obj: JsonObject, owner: String): DrawBox {
    val x = obj.reqFiniteDouble("x", owner)
    val y = obj.reqFiniteDouble("y", owner)
    val width = obj.reqNonNegativeDouble("width", owner)
    val height = obj.reqNonNegativeDouble("height", owner)
    return DrawBox(x = x, y = y, width = width, height = height)
}

private fun decodeColor(obj: JsonObject, owner: String): DrawColor {
    val red = obj.reqFiniteDouble("red", owner)
    val green = obj.reqFiniteDouble("green", owner)
    val blue = obj.reqFiniteDouble("blue", owner)
    val alpha = obj.reqFiniteDouble("alpha", owner)
    if (red !in 0.0..255.0 || green !in 0.0..255.0 || blue !in 0.0..255.0) {
        throw MermanDrawListException("$owner RGB channels must be in 0..255")
    }
    if (alpha !in 0.0..1.0) {
        throw MermanDrawListException("$owner alpha must be in 0..1")
    }
    return DrawColor(red = red, green = green, blue = blue, alpha = alpha)
}

private fun decodeMarker(obj: JsonObject): DrawMarker {
    val viewBox = obj.optObject("viewBox", "DrawMarker")?.let { decodeBox(it, "DrawMarker.viewBox") }
    val reference = decodePoint(obj.reqArray("reference", "DrawMarker"), "DrawMarker.reference")
    val width = obj.reqNonNegativeDouble("width", "DrawMarker")
    val height = obj.reqNonNegativeDouble("height", "DrawMarker")
    val units = when (val raw = obj.reqString("units", "DrawMarker")) {
        "userSpaceOnUse" -> DrawMarkerUnits.UserSpaceOnUse
        "strokeWidth" -> DrawMarkerUnits.StrokeWidth
        else -> throw MermanDrawListException("Unsupported DrawMarker.units `$raw`")
    }
    val orient = decodeMarkerOrient(obj["orient"] ?: throw MermanDrawListException("Missing DrawMarker.orient"))
    val roundStroke = obj.reqBoolean("roundStroke", "DrawMarker")
    val commands = decodePathCommands(obj.reqArray("commands", "DrawMarker"), "DrawMarker.commands")
    val paint = decodePaint(obj.reqObject("paint", "DrawMarker"), "DrawMarker.paint")
    val extraParts = obj.optArray("extraParts", "DrawMarker")?.mapIndexed { index, element ->
        val part = element.asObject("DrawMarker.extraParts[$index]")
        DrawMarkerPart(
            commands = decodePathCommands(part.reqArray("commands", "DrawMarkerPart"), "DrawMarkerPart.commands"),
            paint = decodePaint(part.reqObject("paint", "DrawMarkerPart"), "DrawMarkerPart.paint"),
        )
    } ?: emptyList()
    val overflowVisible = obj.optBoolean("overflowVisible", "DrawMarker")
    return DrawMarker(
        viewBox = viewBox,
        reference = reference,
        width = width,
        height = height,
        units = units,
        orient = orient,
        roundStroke = roundStroke,
        commands = commands,
        paint = paint,
        extraParts = extraParts,
        overflowVisible = overflowVisible,
    )
}

private fun decodeMarkerOrient(element: JsonElement): DrawMarkerOrient = when (element) {
    is JsonPrimitive -> {
        if (!element.isString) throw MermanDrawListException("DrawMarker.orient primitive must be a string")
        when (element.content) {
            "auto" -> DrawMarkerOrient.Auto
            "auto-start-reverse" -> DrawMarkerOrient.AutoStartReverse
            else -> throw MermanDrawListException("Unsupported DrawMarker.orient `${element.content}`")
        }
    }
    is JsonObject -> {
        val angle = element.reqFiniteDouble("angle", "DrawMarker.orient")
        DrawMarkerOrient.Angle(angle)
    }
    else -> throw MermanDrawListException("Invalid DrawMarker.orient JSON value")
}

private fun decodeGroup(obj: JsonObject, markerCount: Int): DrawGroup {
    val id = obj.optString("id", "DrawGroup")
    val roleRaw = obj.reqString("role", "DrawGroup")
    val role = DrawRole.entries.firstOrNull { it.wireName == roleRaw }
        ?: throw MermanDrawListException("Unsupported DrawGroup.role `$roleRaw`")
    val effects = obj.optObject("effects", "DrawGroup")?.let(::decodeGroupEffects)
    val interaction = obj.optObject("interaction", "DrawGroup")?.let(::decodeInteraction)
    val items = obj.reqArray("items", "DrawGroup").mapIndexed { index, element ->
        decodeItem(element.asObject("DrawGroup.items[$index]"), markerCount)
    }
    return DrawGroup(
        id = id,
        role = role,
        effects = effects,
        interaction = interaction,
        items = items,
    )
}

private fun decodeGroupEffects(obj: JsonObject): DrawGroupEffects {
    val transform = obj.optObject("transform", "DrawGroupEffects")?.let {
        decodeTransform(it, "DrawGroupEffects.transform")
    }
    val opacity = obj.optFiniteDouble("opacity", "DrawGroupEffects")?.also {
        if (it !in 0.0..1.0) throw MermanDrawListException("DrawGroupEffects.opacity must be in 0..1")
    }
    val clip = obj.optObject("clip", "DrawGroupEffects")?.let { decodeBox(it, "DrawGroupEffects.clip") }
    return DrawGroupEffects(
        transform = transform,
        opacity = opacity,
        clip = clip,
    )
}

private fun decodeTransform(obj: JsonObject, owner: String): DrawGroupTransform {
    val cols = obj.reqArray("columns", owner)
    if (cols.size != 2) {
        throw MermanDrawListException("$owner.columns must contain exactly 2 column vectors")
    }
    val colX = decodePoint(cols[0].asArray("$owner.columns[0]"), "$owner.columns[0]")
    val colY = decodePoint(cols[1].asArray("$owner.columns[1]"), "$owner.columns[1]")
    val translation = decodePoint(obj.reqArray("translation", owner), "$owner.translation")
    return DrawGroupTransform(colX = colX, colY = colY, translation = translation)
}

private fun decodeInteraction(obj: JsonObject): DrawInteraction = DrawInteraction(
    href = obj.optString("href", "DrawInteraction"),
    target = obj.optString("target", "DrawInteraction"),
    tooltip = obj.optString("tooltip", "DrawInteraction"),
)

private fun decodeItem(obj: JsonObject, markerCount: Int): DrawItem =
    when (val kind = obj.reqString("kind", "DrawItem")) {
        "rect" -> DrawItem.Rect(
            bounds = decodeBox(obj.reqObject("bounds", "DrawItem.rect"), "DrawItem.rect.bounds"),
            radius = obj.optNonNegativeDouble("radius", "DrawItem.rect") ?: 0.0,
            paint = decodePaint(obj.reqObject("paint", "DrawItem.rect"), "DrawItem.rect.paint"),
        )
        "circle" -> DrawItem.Circle(
            center = decodePoint(obj.reqArray("center", "DrawItem.circle"), "DrawItem.circle.center"),
            radius = obj.reqNonNegativeDouble("radius", "DrawItem.circle"),
            paint = decodePaint(obj.reqObject("paint", "DrawItem.circle"), "DrawItem.circle.paint"),
        )
        "ellipse" -> DrawItem.Ellipse(
            center = decodePoint(obj.reqArray("center", "DrawItem.ellipse"), "DrawItem.ellipse.center"),
            radii = decodeNonNegativeRadii(obj.reqArray("radii", "DrawItem.ellipse"), "DrawItem.ellipse.radii"),
            paint = decodePaint(obj.reqObject("paint", "DrawItem.ellipse"), "DrawItem.ellipse.paint"),
        )
        "polygon" -> DrawItem.Polygon(
            points = obj.reqArray("points", "DrawItem.polygon").mapIndexed { index, element ->
                decodePoint(element.asArray("DrawItem.polygon.points[$index]"), "DrawItem.polygon.points[$index]")
            },
            paint = decodePaint(obj.reqObject("paint", "DrawItem.polygon"), "DrawItem.polygon.paint"),
        )
        "path" -> DrawItem.Path(
            path = decodePath(obj, markerCount, "DrawItem.path"),
        )
        "windowedPath" -> DrawItem.WindowedPath(
            path = decodePath(obj.reqObject("path", "DrawItem.windowedPath"), markerCount, "DrawItem.windowedPath.path"),
            window = decodeClipWindow(obj.reqObject("window", "DrawItem.windowedPath")),
        )
        "text" -> DrawItem.Text(
            text = obj.reqString("text", "DrawItem.text"),
            position = decodePoint(obj.reqArray("position", "DrawItem.text"), "DrawItem.text.position"),
            dy = obj.optFiniteDouble("dy", "DrawItem.text") ?: 0.0,
            anchor = decodeTextAnchor(obj.reqString("anchor", "DrawItem.text")),
            baseline = decodeTextBaseline(obj.reqString("baseline", "DrawItem.text")),
            style = decodeTextStyle(obj.reqObject("style", "DrawItem.text")),
            reservedBounds = obj.optObject("reservedBounds", "DrawItem.text")?.let {
                decodeBox(it, "DrawItem.text.reservedBounds")
            },
        )
        "textRuns" -> DrawItem.TextRuns(
            runs = obj.reqArray("runs", "DrawItem.textRuns").mapIndexed { index, element ->
                val runObj = element.asObject("DrawItem.textRuns.runs[$index]")
                DrawTextRun(
                    text = runObj.reqString("text", "DrawTextRun"),
                    position = decodePoint(runObj.reqArray("position", "DrawTextRun"), "DrawTextRun.position"),
                    dy = runObj.optFiniteDouble("dy", "DrawTextRun") ?: 0.0,
                )
            },
            anchor = decodeTextAnchor(obj.reqString("anchor", "DrawItem.textRuns")),
            baseline = decodeTextBaseline(obj.reqString("baseline", "DrawItem.textRuns")),
            style = decodeTextStyle(obj.reqObject("style", "DrawItem.textRuns")),
            textLength = obj.optFiniteDouble("textLength", "DrawItem.textRuns")?.also {
                if (it < 0.0) throw MermanDrawListException("DrawItem.textRuns.textLength must be non-negative")
            },
            reservedBounds = obj.optObject("reservedBounds", "DrawItem.textRuns")?.let {
                decodeBox(it, "DrawItem.textRuns.reservedBounds")
            },
        )
        else -> throw MermanDrawListException("Unsupported DrawItem.kind `$kind`")
    }

private fun decodePath(obj: JsonObject, markerCount: Int, owner: String): DrawPath {
    val commands = decodePathCommands(obj.reqArray("commands", owner), "$owner.commands")
    val paint = decodePaint(obj.reqObject("paint", owner), "$owner.paint")
    val startMarker = obj.optMarkerIndex("startMarker", markerCount, owner)
    val endMarker = obj.optMarkerIndex("endMarker", markerCount, owner)
    val clips = obj.optArray("clips", owner)?.mapIndexed { index, element ->
        decodeLocalClip(element.asObject("$owner.clips[$index]"))
    } ?: emptyList()
    return DrawPath(
        commands = commands,
        paint = paint,
        startMarker = startMarker,
        endMarker = endMarker,
        clips = clips,
    )
}

private fun decodeLocalClip(obj: JsonObject): DrawLocalClip =
    when (val kind = obj.reqString("kind", "DrawLocalClip")) {
        "rect" -> DrawLocalClip.Rect(
            bounds = decodeBox(obj.reqObject("bounds", "DrawLocalClip.rect"), "DrawLocalClip.rect.bounds"),
            radius = obj.optNonNegativeDouble("radius", "DrawLocalClip.rect") ?: 0.0,
        )
        "transformedRect" -> DrawLocalClip.TransformedRect(
            bounds = decodeBox(
                obj.reqObject("bounds", "DrawLocalClip.transformedRect"),
                "DrawLocalClip.transformedRect.bounds",
            ),
            transform = decodeTransform(
                obj.reqObject("transform", "DrawLocalClip.transformedRect"),
                "DrawLocalClip.transformedRect.transform",
            ),
        )
        else -> throw MermanDrawListException("Unsupported DrawLocalClip.kind `$kind`")
    }

private fun decodePathCommands(array: JsonArray, owner: String): List<DrawPathCommand> =
    array.mapIndexed { index, element ->
        val obj = element.asObject("$owner[$index]")
        when (val op = obj.reqString("op", "$owner[$index]")) {
            "moveTo" -> DrawPathCommand.MoveTo(
                end = decodePoint(obj.reqArray("end", "$owner[$index]"), "$owner[$index].end"),
            )
            "lineTo" -> DrawPathCommand.LineTo(
                end = decodePoint(obj.reqArray("end", "$owner[$index]"), "$owner[$index].end"),
            )
            "quadTo" -> DrawPathCommand.QuadTo(
                control = decodePoint(obj.reqArray("control", "$owner[$index]"), "$owner[$index].control"),
                end = decodePoint(obj.reqArray("end", "$owner[$index]"), "$owner[$index].end"),
            )
            "cubicTo" -> DrawPathCommand.CubicTo(
                control1 = decodePoint(obj.reqArray("control1", "$owner[$index]"), "$owner[$index].control1"),
                control2 = decodePoint(obj.reqArray("control2", "$owner[$index]"), "$owner[$index].control2"),
                end = decodePoint(obj.reqArray("end", "$owner[$index]"), "$owner[$index].end"),
            )
            "arcTo" -> DrawPathCommand.ArcTo(
                radii = decodeNonNegativeRadii(obj.reqArray("radii", "$owner[$index]"), "$owner[$index].radii"),
                xAxisRotationDeg = obj.reqFiniteDouble("xAxisRotationDeg", "$owner[$index]"),
                largeArc = obj.reqBoolean("largeArc", "$owner[$index]"),
                clockwise = obj.reqBoolean("clockwise", "$owner[$index]"),
                end = decodePoint(obj.reqArray("end", "$owner[$index]"), "$owner[$index].end"),
            )
            "close" -> DrawPathCommand.Close
            else -> throw MermanDrawListException("Unsupported DrawPathCommand.op `$op`")
        }
    }

private fun decodeClipWindow(obj: JsonObject): DrawClipWindow = DrawClipWindow(
    frame = decodeClipRect(obj.reqObject("frame", "DrawClipWindow"), "DrawClipWindow.frame"),
    cutouts = obj.optArray("cutouts", "DrawClipWindow")?.mapIndexed { index, element ->
        decodeClipRect(element.asObject("DrawClipWindow.cutouts[$index]"), "DrawClipWindow.cutouts[$index]")
    } ?: emptyList(),
    separateMarkers = obj.optBoolean("separateMarkers", "DrawClipWindow") ?: false,
    circleCutouts = obj.optArray("circleCutouts", "DrawClipWindow")?.mapIndexed { index, element ->
        val circle = element.asObject("DrawClipWindow.circleCutouts[$index]")
        DrawClipCircle(
            center = decodePoint(circle.reqArray("center", "DrawClipCircle"), "DrawClipCircle.center"),
            radius = circle.reqNonNegativeDouble("radius", "DrawClipCircle"),
        )
    } ?: emptyList(),
)

private fun decodeClipRect(obj: JsonObject, owner: String): DrawClipRect {
    val min = decodePoint(obj.reqArray("min", owner), "$owner.min")
    val max = decodePoint(obj.reqArray("max", owner), "$owner.max")
    if (max.x < min.x || max.y < min.y) {
        throw MermanDrawListException("$owner max must be >= min")
    }
    return DrawClipRect(min = min, max = max)
}

private fun decodePaint(obj: JsonObject, owner: String): DrawPaint = DrawPaint(
    fill = obj.optObject("fill", owner)?.let { decodeColor(it, "$owner.fill") },
    stroke = obj.optObject("stroke", owner)?.let { decodeStroke(it, "$owner.stroke") },
)

private fun decodeStroke(obj: JsonObject, owner: String): DrawStroke {
    val color = decodeColor(obj.reqObject("color", owner), "$owner.color")
    val width = obj.reqNonNegativeDouble("width", owner)
    val dash = obj.optArray("dash", owner)?.let { array ->
        if (array.size != 2) throw MermanDrawListException("$owner.dash must have 2 elements")
        val d0 = array[0].asNonNegativeDouble("$owner.dash[0]")
        val d1 = array[1].asNonNegativeDouble("$owner.dash[1]")
        d0 to d1
    }
    val lineCap = when (val raw = obj.optString("lineCap", owner) ?: "butt") {
        "butt" -> DrawLineCap.Butt
        "round" -> DrawLineCap.Round
        "square" -> DrawLineCap.Square
        else -> throw MermanDrawListException("Unsupported $owner.lineCap `$raw`")
    }
    val lineJoin = when (val raw = obj.optString("lineJoin", owner) ?: "miter") {
        "miter" -> DrawLineJoin.Miter
        "round" -> DrawLineJoin.Round
        "bevel" -> DrawLineJoin.Bevel
        else -> throw MermanDrawListException("Unsupported $owner.lineJoin `$raw`")
    }
    return DrawStroke(
        color = color,
        width = width,
        dash = dash,
        lineCap = lineCap,
        lineJoin = lineJoin,
    )
}

private fun decodeTextAnchor(raw: String): DrawTextAnchor = when (raw) {
    "start" -> DrawTextAnchor.Start
    "middle" -> DrawTextAnchor.Middle
    "end" -> DrawTextAnchor.End
    else -> throw MermanDrawListException("Unsupported DrawTextAnchor `$raw`")
}

private fun decodeTextBaseline(raw: String): DrawTextBaseline = when (raw) {
    "alphabetic" -> DrawTextBaseline.Alphabetic
    "central" -> DrawTextBaseline.Central
    "middle" -> DrawTextBaseline.Middle
    else -> throw MermanDrawListException("Unsupported DrawTextBaseline `$raw`")
}

private fun decodeTextStyle(obj: JsonObject): DrawTextStyle {
    val families = obj.reqArray("families", "DrawTextStyle").mapIndexed { index, element ->
        decodeFontFamily(element.asObject("DrawTextStyle.families[$index]"))
    }
    val size = obj.reqPositiveDouble("size", "DrawTextStyle")
    val weight = obj.optInt("weight", "DrawTextStyle")?.also {
        if (it !in 1..1000) throw MermanDrawListException("DrawTextStyle.weight out of range: $it")
    }
    val style = when (val raw = obj.reqString("style", "DrawTextStyle")) {
        "normal" -> DrawFontStyle.Normal
        "italic" -> DrawFontStyle.Italic
        "oblique" -> DrawFontStyle.Oblique
        else -> throw MermanDrawListException("Unsupported DrawFontStyle `$raw`")
    }
    val fill = decodeColor(obj.reqObject("fill", "DrawTextStyle"), "DrawTextStyle.fill")
    return DrawTextStyle(
        families = families,
        size = size,
        weight = weight,
        style = style,
        fill = fill,
    )
}

private fun decodeFontFamily(obj: JsonObject): DrawFontFamily {
    val kind = obj.reqString("kind", "DrawFontFamily")
    val name = obj.reqString("name", "DrawFontFamily")
    return when (kind) {
        "named" -> DrawFontFamily.Named(name)
        "generic" -> {
            val generic = DrawGenericFontFamily.entries.firstOrNull { it.wireName == name }
                ?: throw MermanDrawListException("Unsupported generic font family `$name`")
            DrawFontFamily.Generic(generic)
        }
        else -> throw MermanDrawListException("Unsupported DrawFontFamily.kind `$kind`")
    }
}

private fun decodeEdgeLayers(obj: JsonObject, markerCount: Int): DrawEdgeLayers {
    val clips = obj.optArray("clips", "DrawEdgeLayers")?.mapIndexed { index, element ->
        if (element is JsonNull) {
            null
        } else {
            val clipObj = element.asObject("DrawEdgeLayers.clips[$index]")
            DrawSurfaceClip(
                bounds = decodeBox(clipObj.reqObject("bounds", "DrawSurfaceClip"), "DrawSurfaceClip.bounds"),
                radius = clipObj.optNonNegativeDouble("radius", "DrawSurfaceClip") ?: 0.0,
            )
        }
    } ?: emptyList()

    val paths = obj.optArray("paths", "DrawEdgeLayers")?.mapIndexed { rowIndex, rowElement ->
        rowElement.asArray("DrawEdgeLayers.paths[$rowIndex]").mapIndexed { colIndex, layerElement ->
            val layerObj = layerElement.asObject("DrawEdgeLayers.paths[$rowIndex][$colIndex]")
            val clipIndex = layerObj.reqInt("clip", "DrawEdgeLayer")
            if (clipIndex !in clips.indices || clips[clipIndex] == null) {
                throw MermanDrawListException(
                    "DrawEdgeLayer.clip index $clipIndex does not reference a live surface clip",
                )
            }
            DrawEdgeLayer(
                clip = clipIndex,
                color = decodeColor(layerObj.reqObject("color", "DrawEdgeLayer"), "DrawEdgeLayer.color"),
                startMarker = layerObj.optMarkerIndex("startMarker", markerCount, "DrawEdgeLayer"),
                endMarker = layerObj.optMarkerIndex("endMarker", markerCount, "DrawEdgeLayer"),
            )
        }
    } ?: emptyList()

    return DrawEdgeLayers(clips = clips, paths = paths)
}

private fun decodePoint(array: JsonArray, owner: String): DrawPoint {
    if (array.size != 2) throw MermanDrawListException("$owner must be a 2-element [x, y] array")
    return DrawPoint(
        x = array[0].asFiniteDouble("$owner[0]"),
        y = array[1].asFiniteDouble("$owner[1]"),
    )
}

private fun decodeNonNegativeRadii(array: JsonArray, owner: String): DrawPoint {
    if (array.size != 2) throw MermanDrawListException("$owner must be a 2-element [rx, ry] array")
    return DrawPoint(
        x = array[0].asNonNegativeDouble("$owner[0]"),
        y = array[1].asNonNegativeDouble("$owner[1]"),
    )
}

private fun JsonObject.optMarkerIndex(key: String, markerCount: Int, owner: String): Int? =
    optInt(key, owner)?.also { index ->
        if (index !in 0 until markerCount) {
            throw MermanDrawListException(
                "$owner.$key index $index out of range for markers table of size $markerCount",
            )
        }
    }

private fun JsonElement.asObject(owner: String): JsonObject =
    this as? JsonObject ?: throw MermanDrawListException("$owner must be a JSON object")

private fun JsonElement.asArray(owner: String): JsonArray =
    this as? JsonArray ?: throw MermanDrawListException("$owner must be a JSON array")

private fun JsonElement.asFiniteDouble(owner: String): Double {
    val primitive = this as? JsonPrimitive
    val number = primitive
        ?.takeUnless { it.isString || it.booleanOrNull != null }
        ?.doubleOrNull
        ?: throw MermanDrawListException("$owner must be a finite JSON number")
    if (!number.isFinite()) throw MermanDrawListException("$owner must be finite")
    return number
}

private fun JsonElement.asNonNegativeDouble(owner: String): Double =
    asFiniteDouble(owner).also {
        if (it < 0.0) throw MermanDrawListException("$owner must be non-negative")
    }

private fun JsonObject.reqObject(key: String, owner: String): JsonObject =
    (this[key] ?: throw MermanDrawListException("Missing $owner.$key")).asObject("$owner.$key")

private fun JsonObject.optObject(key: String, owner: String): JsonObject? =
    when (val raw = this[key]) {
        null, JsonNull -> null
        else -> raw.asObject("$owner.$key")
    }

private fun JsonObject.reqArray(key: String, owner: String): JsonArray =
    (this[key] ?: throw MermanDrawListException("Missing $owner.$key")).asArray("$owner.$key")

private fun JsonObject.optArray(key: String, owner: String): JsonArray? =
    when (val raw = this[key]) {
        null, JsonNull -> null
        else -> raw.asArray("$owner.$key")
    }

private fun JsonObject.reqString(key: String, owner: String): String {
    val primitive = this[key] as? JsonPrimitive
        ?: throw MermanDrawListException("Missing or non-string $owner.$key")
    if (!primitive.isString) throw MermanDrawListException("$owner.$key must be a JSON string")
    return primitive.content
}

private fun JsonObject.optString(key: String, owner: String): String? =
    when (val raw = this[key]) {
        null, JsonNull -> null
        is JsonPrimitive -> {
            if (!raw.isString) throw MermanDrawListException("$owner.$key must be a JSON string")
            raw.content
        }
        else -> throw MermanDrawListException("$owner.$key must be a JSON string")
    }

private fun JsonObject.reqBoolean(key: String, owner: String): Boolean {
    val primitive = this[key] as? JsonPrimitive
        ?: throw MermanDrawListException("Missing or non-boolean $owner.$key")
    if (primitive.isString) throw MermanDrawListException("$owner.$key must be a JSON boolean")
    return primitive.booleanOrNull
        ?: throw MermanDrawListException("$owner.$key must be a JSON boolean")
}

private fun JsonObject.optBoolean(key: String, owner: String): Boolean? =
    when (val raw = this[key]) {
        null, JsonNull -> null
        is JsonPrimitive -> {
            if (raw.isString) throw MermanDrawListException("$owner.$key must be a JSON boolean")
            raw.booleanOrNull ?: throw MermanDrawListException("$owner.$key must be a JSON boolean")
        }
        else -> throw MermanDrawListException("$owner.$key must be a JSON boolean")
    }

private fun JsonObject.reqInt(key: String, owner: String): Int {
    val primitive = this[key] as? JsonPrimitive
        ?: throw MermanDrawListException("Missing or non-integer $owner.$key")
    if (primitive.isString || primitive.booleanOrNull != null) {
        throw MermanDrawListException("$owner.$key must be a JSON integer")
    }
    return primitive.intOrNull
        ?: throw MermanDrawListException("$owner.$key must be a 32-bit JSON integer")
}

private fun JsonObject.optInt(key: String, owner: String): Int? =
    when (val raw = this[key]) {
        null, JsonNull -> null
        is JsonPrimitive -> {
            if (raw.isString || raw.booleanOrNull != null) {
                throw MermanDrawListException("$owner.$key must be a JSON integer")
            }
            raw.intOrNull ?: throw MermanDrawListException("$owner.$key must be a 32-bit JSON integer")
        }
        else -> throw MermanDrawListException("$owner.$key must be a JSON integer")
    }

private fun JsonObject.reqFiniteDouble(key: String, owner: String): Double =
    (this[key] ?: throw MermanDrawListException("Missing $owner.$key")).asFiniteDouble("$owner.$key")

private fun JsonObject.optFiniteDouble(key: String, owner: String): Double? =
    when (val raw = this[key]) {
        null, JsonNull -> null
        else -> raw.asFiniteDouble("$owner.$key")
    }

private fun JsonObject.reqNonNegativeDouble(key: String, owner: String): Double =
    reqFiniteDouble(key, owner).also {
        if (it < 0.0) throw MermanDrawListException("$owner.$key must be non-negative")
    }

private fun JsonObject.optNonNegativeDouble(key: String, owner: String): Double? =
    optFiniteDouble(key, owner)?.also {
        if (it < 0.0) throw MermanDrawListException("$owner.$key must be non-negative")
    }

private fun JsonObject.reqPositiveDouble(key: String, owner: String): Double =
    reqFiniteDouble(key, owner).also {
        if (it <= 0.0) throw MermanDrawListException("$owner.$key must be > 0")
    }
