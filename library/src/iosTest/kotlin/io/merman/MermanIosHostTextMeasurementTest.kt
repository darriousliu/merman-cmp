package io.merman

import io.merman.scene.MermanScene
import io.merman.scene.SceneCommand
import io.merman.scene.ScenePaint
import io.merman.scene.ScenePathCommand
import kotlin.test.Test
import kotlin.test.assertTrue

private const val EDGE_LABEL_SOURCE = """erDiagram
    CUSTOMER ||--o{ ORDER : contains"""

/**
 * Exercises the iOS C-ABI text-measurement callback end to end.
 *
 * The stub reports one deliberately implausible width so a passing assertion can only mean the
 * native engine actually called back into Kotlin and used the answer it received.
 */
class MermanIosHostTextMeasurementTest {
    @Test
    fun theNativeEngineLaysOutLabelsWithHostSuppliedWidths() {
        val unmeasured = edgeLabelBackgroundWidth(measurer = null)
        val measured = edgeLabelBackgroundWidth(
            measurer = MermanTextMeasurer { request ->
                when (request.operation) {
                    MermanTextMeasurementOperation.WRAPPED -> MermanTextMeasureResult.metrics(
                        width = STUB_LABEL_WIDTH,
                        height = request.fontSize * 1.5,
                        lineCount = 1,
                    )
                    else -> null
                }
            },
        )

        assertTrue(unmeasured < STUB_LABEL_WIDTH / 2, "the built-in width should be far smaller")
        assertTrue(
            measured >= STUB_LABEL_WIDTH,
            "the label plate is $measured wide but the host reported $STUB_LABEL_WIDTH",
        )
    }

    private fun edgeLabelBackgroundWidth(measurer: MermanTextMeasurer?): Double {
        val json = if (measurer == null) {
            Merman.renderSceneJson(EDGE_LABEL_SOURCE)
        } else {
            MermanEngine(services = MermanEngineServices(textMeasurer = measurer))
                .use { it.renderSceneJson(EDGE_LABEL_SOURCE) }
        }
        val scene = MermanScene.decode(json)
        return scene.commands
            .filterIsInstance<SceneCommand.DrawPath>()
            .mapNotNull { command ->
                val color = (command.fill as? ScenePaint.Solid)?.color ?: return@mapNotNull null
                if (color.red != 232 || color.green != 232 || color.blue != 232) {
                    return@mapNotNull null
                }
                val xs = command.path.mapNotNull { step ->
                    when (step) {
                        is ScenePathCommand.MoveTo -> step.point.x
                        is ScenePathCommand.LineTo -> step.point.x
                        else -> null
                    }
                }
                if (xs.isEmpty()) null else xs.max() - xs.min()
            }
            .maxOrNull()
            ?: error("the edge label background is missing")
    }

    private companion object {
        const val STUB_LABEL_WIDTH = 400.0
    }
}
