package io.merman

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import io.merman.compose.MermanComposeTextMeasurer
import io.merman.compose.sceneFontFamily
import io.merman.scene.MermanScene
import io.merman.scene.SceneCommand
import io.merman.scene.ScenePaint
import io.merman.scene.ScenePathCommand
import io.merman.scene.SceneTextRun
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val EDGE_LABEL_SOURCE = """erDiagram
    CUSTOMER ||--o{ ORDER : contains"""

private const val WRAPPED_LABEL_SOURCE = """flowchart LR
    A["A very long label that should certainly need wrapping across several lines"] --> B[Short]"""

/**
 * Merman lays a diagram out before Compose paints it, so its label boxes only fit the drawn text
 * when the host answers text measurement with the same font stack the canvas draws with.
 */
@OptIn(ExperimentalTextApi::class)
class MermanHostTextMeasurementTest {
    private val composeMeasurer = TextMeasurer(
        defaultFontFamilyResolver = createFontFamilyResolver(),
        defaultDensity = Density(density = 1f, fontScale = 1f),
        defaultLayoutDirection = LayoutDirection.Ltr,
        cacheSize = 256,
    )

    @Test
    fun edgeLabelBackgroundFitsTheTextComposeDraws() {
        val scene = renderScene(MermanComposeTextMeasurer(composeMeasurer))
        val label = requireNotNull(scene.textLine("contains")) { "the edge label is missing" }
        val drawnWidth = drawnWidth("contains", label.runs.first())

        // The edge label's background rect is sized to the label alone, with no padding to hide a
        // measurement error, which is exactly why it was the first place text escaped its box.
        val background = requireNotNull(scene.edgeLabelBackgroundWidth()) {
            "the edge label background is missing"
        }
        assertTrue(
            background + FIT_TOLERANCE_PX >= drawnWidth,
            "background $background must fit the $drawnWidth wide text Compose draws",
        )
    }

    @Test
    fun everyWrappedLineFitsTheNodeItIsDrawnIn() {
        val scene = renderScene(MermanComposeTextMeasurer(composeMeasurer), WRAPPED_LABEL_SOURCE)
        val lines = scene.commands
            .filterIsInstance<SceneCommand.DrawText>()
            .flatMap { it.lines }
        assertTrue(lines.size > 3, "the label must wrap onto several lines")

        // Merman re-wraps the label through the same host measurements, so the widest line it emits
        // has to fit the node box it sized from them.
        val widestNode = requireNotNull(scene.nodeWidths().maxOrNull()) { "no node shapes" }
        lines.forEach { line ->
            val text = line.runs.joinToString("") { it.text }
            val width = drawnWidth(text, line.runs.first())
            assertTrue(
                width <= widestNode + FIT_TOLERANCE_PX,
                "line `$text` is $width wide but the widest node is only $widestNode",
            )
        }
    }

    @Test
    fun theHostAnswersEveryWidthRequestItReceives() {
        val delegate = MermanComposeTextMeasurer(composeMeasurer)
        var requested = 0
        var answered = 0
        renderScene(
            MermanTextMeasurer { request ->
                requested += 1
                delegate.measure(request)?.also { answered += 1 }
            },
        )

        assertTrue(requested > 0, "Merman must consult the host measurer")
        assertEquals(requested, answered, "every request this diagram raises must be answered")
    }

    @Test
    fun aFailingHostMeasurerFallsBackToTheBuiltInModel() {
        val scene = renderScene(
            MermanTextMeasurer { error("the host measurer is broken") },
        )

        // A failed request falls back per request, so the diagram still renders.
        assertTrue(scene.textLine("contains") != null)
    }

    private fun renderScene(
        measurer: MermanTextMeasurer,
        source: String = EDGE_LABEL_SOURCE,
    ): MermanScene = MermanEngine(services = MermanEngineServices(textMeasurer = measurer))
        .use { engine -> MermanScene.decode(engine.renderSceneJson(source)) }

    /** Measures the way the canvas draws: same size, same resolved family. */
    private fun drawnWidth(text: String, run: SceneTextRun): Double = composeMeasurer.measure(
        text = text,
        style = TextStyle(
            fontSize = run.fontSize.toFloat().sp,
            fontFamily = run.fontFamilies.sceneFontFamily(FontWeight.Normal, FontStyle.Normal),
        ),
        softWrap = false,
        maxLines = 1,
    ).multiParagraph.getLineWidth(0).toDouble()

    private fun MermanScene.textLine(text: String) = commands
        .filterIsInstance<SceneCommand.DrawText>()
        .flatMap { it.lines }
        .firstOrNull { line -> line.runs.joinToString("") { it.text } == text }

    /** The Mermaid edge-label backdrop, which the theme paints as an opaque light-grey plate. */
    private fun MermanScene.edgeLabelBackgroundWidth(): Double? = commands
        .filterIsInstance<SceneCommand.DrawPath>()
        .mapNotNull { command ->
            val color = (command.fill as? ScenePaint.Solid)?.color ?: return@mapNotNull null
            if (color.red != 232 || color.green != 232 || color.blue != 232) return@mapNotNull null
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

    /** Widths of the filled node shapes, which Merman sizes from the label metrics it was given. */
    private fun MermanScene.nodeWidths(): List<Double> = commands
        .filterIsInstance<SceneCommand.DrawPath>()
        .filter { it.fill != null }
        .mapNotNull { command ->
            val xs = command.path.mapNotNull { step ->
                when (step) {
                    is ScenePathCommand.MoveTo -> step.point.x
                    is ScenePathCommand.LineTo -> step.point.x
                    else -> null
                }
            }
            if (xs.size > 2) xs.max() - xs.min() else null
        }

    private companion object {
        /** Compose rounds a drawn line box up to whole pixels; the scene keeps subpixel widths. */
        const val FIT_TOLERANCE_PX = 1.0
    }
}
