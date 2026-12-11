package io.merman

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import io.merman.compose.MermanComposeTextMeasurer
import io.merman.compose.MermanDiagramConfig
import io.merman.compose.composeFontStyle
import io.merman.compose.drawFontFamily
import io.merman.drawlist.DrawItem
import io.merman.drawlist.DrawRole
import io.merman.drawlist.DrawTextStyle
import io.merman.drawlist.MermanDrawList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val EDGE_LABEL_SOURCE = """erDiagram
    CUSTOMER ||--o{ ORDER : contains"""

private const val WRAPPED_LABEL_SOURCE = """flowchart LR
    A["A very long label that should certainly need wrapping across several lines"] --> B[Short]"""

@OptIn(ExperimentalTextApi::class)
class MermanHostTextMeasurementTest {
    private val composeMeasurer = TextMeasurer(
        defaultFontFamilyResolver = createFontFamilyResolver(),
        defaultDensity = Density(density = 1f, fontScale = 1f),
        defaultLayoutDirection = LayoutDirection.Ltr,
        cacheSize = 256,
    )
    private val defaultOptions = MermanDiagramConfig.Default.toDrawListOptionsJson()

    @Test
    fun edgeLabelReservedBoundsFitTheTextComposeDraws() {
        val drawList = renderDrawList(MermanComposeTextMeasurer(composeMeasurer))
        val label = drawList.groups
            .flatMap { it.items }
            .filterIsInstance<DrawItem.Text>()
            .firstOrNull { it.text == "contains" }
        assertNotNull(label, "the edge label is missing")
        val drawnWidth = drawnWidth(label.text, label.style)
        val reservedWidth = label.reservedBounds?.width
            ?: drawList.edgeLabelBoxWidth()
            ?: error("missing edge label bounds")
        assertTrue(
            reservedWidth + FIT_TOLERANCE_PX >= drawnWidth,
            "reserved width $reservedWidth must fit drawn text width $drawnWidth",
        )
    }

    @Test
    fun everyWrappedLineFitsTheNodeItIsDrawnIn() {
        val drawList = renderDrawList(
            MermanComposeTextMeasurer(composeMeasurer),
            WRAPPED_LABEL_SOURCE,
        )
        val textItems = drawList.groups
            .filter { it.role == DrawRole.Node }
            .flatMap { it.items }
            .filterIsInstance<DrawItem.Text>()
        assertTrue(textItems.size >= 2, "the label must wrap onto multiple lines")

        val widestNode = requireNotNull(drawList.nodeWidths().maxOrNull()) { "no node shapes" }
        textItems.forEach { item ->
            val width = drawnWidth(item.text, item.style)
            assertTrue(
                width <= widestNode + FIT_TOLERANCE_PX,
                "line `${item.text}` is $width wide but the widest node is only $widestNode",
            )
        }
    }

    @Test
    fun theHostAnswersEveryWidthRequestItReceives() {
        val delegate = MermanComposeTextMeasurer(composeMeasurer)
        val widthOperations = setOf(
            MermanTextMeasurementOperation.MEASURE,
            MermanTextMeasurementOperation.COMPUTED_LENGTH,
            MermanTextMeasurementOperation.SIMPLE_BBOX_WIDTH,
            MermanTextMeasurementOperation.RAW_BBOX_WIDTH,
            MermanTextMeasurementOperation.TSPAN_BBOX_WIDTH,
            MermanTextMeasurementOperation.WRAP_PROBE_BBOX_WIDTH,
            MermanTextMeasurementOperation.BOUNDING_CLIENT_RECT_WIDTH,
            MermanTextMeasurementOperation.CANVAS_MEASURE_TEXT_WIDTH,
            MermanTextMeasurementOperation.BBOX_X,
            MermanTextMeasurementOperation.BBOX_X_WITH_ASCII_OVERHANG,
            MermanTextMeasurementOperation.TITLE_BBOX_X,
            MermanTextMeasurementOperation.MERMAID_CALCULATE_TEXT_DIMENSIONS,
            MermanTextMeasurementOperation.WRAPPED,
            MermanTextMeasurementOperation.WRAPPED_WITH_RAW_WIDTH,
        )
        var widthRequested = 0
        var answered = 0
        renderDrawList(
            MermanTextMeasurer { request ->
                if (request.operation in widthOperations) {
                    widthRequested += 1
                }
                delegate.measure(request)?.also { answered += 1 }
            },
        )

        assertTrue(widthRequested > 0, "Merman must consult the host measurer for widths")
        assertEquals(widthRequested, answered, "every width request this diagram raises must be answered")
    }

    @Test
    fun aFailingHostMeasurerFallsBackToTheBuiltInModel() {
        val drawList = renderDrawList(
            MermanTextMeasurer { error("the host measurer is broken") },
        )
        assertTrue(
            drawList.groups.flatMap { it.items }
                .filterIsInstance<DrawItem.Text>()
                .any { it.text == "contains" },
        )
    }

    private fun renderDrawList(
        measurer: MermanTextMeasurer,
        source: String = EDGE_LABEL_SOURCE,
    ): MermanDrawList = MermanEngine(
        optionsJson = defaultOptions,
        services = MermanEngineServices(textMeasurer = measurer),
    ).use { engine ->
        MermanDrawList.decode(engine.drawListJson(source))
    }

    private fun drawnWidth(text: String, style: DrawTextStyle): Double {
        val weight = FontWeight((style.weight ?: 400).coerceIn(1, 1000))
        val fontStyle = style.style.composeFontStyle()
        return composeMeasurer.measure(
            text = text,
            style = TextStyle(
                fontSize = style.size.toFloat().sp,
                fontWeight = weight,
                fontStyle = fontStyle,
                fontFamily = style.families.drawFontFamily(weight, fontStyle),
            ),
            softWrap = false,
            maxLines = 1,
        ).multiParagraph.getLineWidth(0).toDouble()
    }

    private fun MermanDrawList.edgeLabelBoxWidth(): Double? = groups
        .filter { it.role == DrawRole.EdgeLabel }
        .flatMap { it.items }
        .filterIsInstance<DrawItem.Rect>()
        .maxOfOrNull { it.bounds.width }

    private fun MermanDrawList.nodeWidths(): List<Double> = groups
        .filter { it.role == DrawRole.Node }
        .flatMap { it.items }
        .mapNotNull { item ->
            when (item) {
                is DrawItem.Rect -> item.bounds.width
                is DrawItem.Polygon -> if (item.points.size > 2) {
                    item.points.maxOf { it.x } - item.points.minOf { it.x }
                } else {
                    null
                }
                else -> null
            }
        }

    private companion object {
        const val FIT_TOLERANCE_PX = 2.0
    }
}
