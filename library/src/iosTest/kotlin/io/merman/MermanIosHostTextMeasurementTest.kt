package io.merman

import io.merman.compose.MermanDiagramConfig
import io.merman.drawlist.MermanDrawList
import kotlin.test.Test
import kotlin.test.assertTrue

private const val EDGE_LABEL_SOURCE = """erDiagram
    CUSTOMER ||--o{ ORDER : contains"""

class MermanIosHostTextMeasurementTest {
    private val defaultOptions = MermanDiagramConfig.Default.toDrawListOptionsJson()

    @Test
    fun theNativeEngineLaysOutLabelsWithHostSuppliedWidths() {
        val unmeasuredWidth = diagramViewportWidth(measurer = null)
        val measuredWidth = diagramViewportWidth(
            measurer = MermanTextMeasurer { request ->
                when (request.operation) {
                    MermanTextMeasurementOperation.WRAPPED,
                    MermanTextMeasurementOperation.MEASURE,
                    -> MermanTextMeasureResult.metrics(
                        width = STUB_LABEL_WIDTH,
                        height = request.fontSize * 1.5,
                        lineCount = 1,
                    )
                    MermanTextMeasurementOperation.COMPUTED_LENGTH,
                    MermanTextMeasurementOperation.SIMPLE_BBOX_WIDTH,
                    MermanTextMeasurementOperation.RAW_BBOX_WIDTH,
                    MermanTextMeasurementOperation.TSPAN_BBOX_WIDTH,
                    -> MermanTextMeasureResult.length(STUB_LABEL_WIDTH)
                    else -> null
                }
            },
        )

        assertTrue(
            measuredWidth > unmeasuredWidth + 200.0,
            "Expected host-measured viewport width ($measuredWidth) >> unmeasured ($unmeasuredWidth)",
        )
    }

    private fun diagramViewportWidth(measurer: MermanTextMeasurer?): Double {
        val json = if (measurer == null) {
            Merman.drawListJson(EDGE_LABEL_SOURCE, defaultOptions)
        } else {
            MermanEngine(
                optionsJson = defaultOptions,
                services = MermanEngineServices(textMeasurer = measurer),
            ).use { it.drawListJson(EDGE_LABEL_SOURCE) }
        }
        return MermanDrawList.decode(json).viewport.width
    }

    private companion object {
        const val STUB_LABEL_WIDTH = 500.0
    }
}
