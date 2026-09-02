package io.merman.compose

import io.merman.scene.ScenePoint
import io.merman.scene.SceneTextAnchor
import io.merman.scene.SceneTextBaseline
import io.merman.scene.SceneTextLine
import io.merman.scene.SceneTextRun
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Vertical placement has to come from the scene's line metrics rather than the platform line box.
 *
 * A Compose line box carries platform leading and an asymmetric ascent, so resolving `central` from
 * it drops text below where Merman placed it — by a different amount on every text stack, which is
 * why the same code looked right on Android and low on the three Skiko targets.
 */
class SceneTextBaselineTest {
    private fun line(
        baseline: SceneTextBaseline,
        ascent: Double = 11.2,
        descent: Double = 2.8,
        fontSize: Double = 14.0,
    ) = SceneTextLine(
        origin = ScenePoint(0.0, 0.0),
        anchor = SceneTextAnchor.Middle,
        advance = 0.0,
        ascent = ascent,
        descent = descent,
        baseline = baseline,
        runs = listOf(
            SceneTextRun(text = "contains", fontSize = fontSize, fontWeight = 400, italic = false),
        ),
    )

    @Test
    fun alphabeticKeepsTheOriginOnTheBaseline() {
        assertEquals(0f, line(SceneTextBaseline.Alphabetic).baselineFromOrigin())
    }

    @Test
    fun centralPutsTheOriginBetweenTheAscentAndDescent() {
        assertEquals(4.2f, line(SceneTextBaseline.Central).baselineFromOrigin())
    }

    @Test
    fun hangingPutsTheOriginOnTheTopEdge() {
        assertEquals(11.2f, line(SceneTextBaseline.Hanging).baselineFromOrigin())
    }

    @Test
    fun ideographicPutsTheOriginOnTheBottomEdge() {
        assertEquals(-2.8f, line(SceneTextBaseline.Ideographic).baselineFromOrigin())
    }

    @Test
    fun degenerateLineMetricsFallBackToMermansOwnVerticalModel() {
        val degenerate = line(SceneTextBaseline.Central, ascent = 0.0, descent = 0.0)
        // 14 * (0.8 - 0.2) / 2
        assertEquals(4.2f, degenerate.baselineFromOrigin())
    }
}
