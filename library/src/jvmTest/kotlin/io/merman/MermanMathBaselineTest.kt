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
import io.merman.compose.sceneFontFamily
import io.merman.compose.sceneTextTop
import io.merman.scene.MermanScene
import io.merman.scene.SceneCommand
import io.merman.scene.ScenePathCommand
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Merman hoists inline math out of the label and anchors the RaTeX box on the label origin without
 * consulting any font, while the run beside it stays host-shaped text. The two only sit on a shared
 * baseline when the host resolves `central` from the drawn font's own metrics.
 */
@OptIn(ExperimentalTextApi::class)
class MermanMathBaselineTest {
    @Test
    fun hoistedFormulaSharesTheBaselineOfTheTextBesideIt() {
        val scene = MermanScene.decode(
            Merman.renderSceneJson("flowchart LR\n    Math[\"RaTeX \$\$E=mc^2\$\$\"]"),
        )

        val line = scene.commands
            .filterIsInstance<SceneCommand.DrawText>()
            .flatMap { it.lines }
            .single { line -> line.runs.any { it.text.contains("RaTeX") } }
        val measurer = TextMeasurer(
            defaultFontFamilyResolver = createFontFamilyResolver(),
            defaultDensity = Density(density = 1f, fontScale = 1f),
            defaultLayoutDirection = LayoutDirection.Ltr,
            cacheSize = 8,
        )
        val layout = measurer.measure(
            text = line.runs.joinToString("") { it.text },
            style = TextStyle(
                fontSize = line.runs.first().fontSize.toFloat().sp,
                fontFamily = line.runs.first().fontFamilies
                    .sceneFontFamily(FontWeight.Normal, FontStyle.Normal),
            ),
            softWrap = false,
            maxLines = 1,
        )
        val textBaseline =
            sceneTextTop(line.origin.y.toFloat(), line.baseline, layout) + layout.firstBaseline

        assertTrue(
            abs(textBaseline - scene.hoistedMathBaseline()) <= BASELINE_TOLERANCE,
            "text baseline $textBaseline and formula baseline ${scene.hoistedMathBaseline()} " +
                "are more than $BASELINE_TOLERANCE scene units apart",
        )
    }

    /**
     * The RaTeX glyphs arrive as outlines under one scaled group, drawn downwards from the group
     * origin, so the lowest point of the group's non-descending glyphs is the formula's baseline.
     */
    private fun MermanScene.hoistedMathBaseline(): Float {
        val index = commands.indexOfFirst {
            it is SceneCommand.PushGroup && it.transform.scaleX >= 2.0
        }
        assertTrue(index >= 0, "the scene carries no scaled RaTeX group")
        val group = commands[index] as SceneCommand.PushGroup
        val lowest = commands.asSequence()
            .drop(index + 1)
            .takeWhile { it !is SceneCommand.PopGroup }
            .filterIsInstance<SceneCommand.DrawPath>()
            .flatMap { command -> command.path.asSequence().mapNotNull(ScenePathCommand::endY) }
            .max()
        return (group.transform.translateY + lowest * group.transform.scaleY).toFloat()
    }

    private companion object {
        /** Round glyphs overshoot the baseline by about 1% of the em. */
        const val BASELINE_TOLERANCE = 1.5f
    }
}

private fun ScenePathCommand.endY(): Double? = when (this) {
    is ScenePathCommand.MoveTo -> point.y
    is ScenePathCommand.LineTo -> point.y
    is ScenePathCommand.QuadTo -> end.y
    is ScenePathCommand.CubicTo -> end.y
    ScenePathCommand.Close -> null
}
