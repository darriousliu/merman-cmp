package io.merman

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.merman.compose.MermanSceneCanvas
import io.merman.scene.MermanScene
import io.merman.scene.SceneColor
import io.merman.scene.SceneCommand
import io.merman.scene.ScenePaint
import io.merman.scene.enclosingElements
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class MermanAndroidSceneTest {
    @Test
    fun jniSceneTextRendersToComposePixels() = runComposeUiTest {
        val json = Merman.renderSceneJson(
            """
            flowchart LR
                Source["Mermaid source"] --> Merman{"Merman Rust"}
                Merman --> Android["Android / JNI"]
                classDef engine fill:#dbeafe,stroke:#2563eb,color:#1e3a8a,stroke-width:2px
                class Merman engine
            """.trimIndent(),
        )
        val scene = MermanScene.decode(json)
        val elements = scene.enclosingElements()
        val mermanNode = scene.commands.withIndex().first { (index, command) ->
            val element = elements[index]
            command is SceneCommand.DrawPath &&
                element?.role == "node" &&
                element.id.contains("flowchart-Merman-")
        }.value as SceneCommand.DrawPath
        assertEquals(
            ScenePaint.Solid(SceneColor(0xdb, 0xea, 0xfe, 0xff)),
            mermanNode.fill,
        )
        assertEquals(
            ScenePaint.Solid(SceneColor(0x25, 0x63, 0xeb, 0xff)),
            mermanNode.stroke?.paint,
        )
        assertEquals(2.0, mermanNode.stroke?.width ?: 0.0, 0.0)

        val mermanLabel = scene.commands.filterIsInstance<SceneCommand.DrawText>()
            .flatMap { it.lines }
            .flatMap { it.runs }
            .first { it.text == "Merman Rust" }
        assertEquals(ScenePaint.Solid(SceneColor(0x1e, 0x3a, 0x8a, 0xff)), mermanLabel.fill)
        val textCommands = scene.commands.filterIsInstance<SceneCommand.DrawText>()
        assertTrue("Rust must emit ordinary text commands", textCommands.isNotEmpty())
        assertFalse(json.contains("<svg"))
        assertFalse(json.contains("foreignObject"))

        setContent {
            MermanSceneCanvas(
                scene = scene.copy(
                    background = SceneColor(255, 255, 255, 255),
                    commands = textCommands,
                ),
                modifier = Modifier.size(800.dp, 480.dp),
            )
        }

        val pixels = onRoot().captureToImage().toPixelMap()
        var visibleTextPixels = 0
        for (y in 0 until pixels.height) {
            for (x in 0 until pixels.width) {
                val color = pixels[x, y]
                if (
                    color.alpha > 0.5f &&
                    color.red < 0.65f &&
                    color.green < 0.65f &&
                    color.blue < 0.65f
                ) {
                    visibleTextPixels += 1
                }
            }
        }
        assertTrue("Expected Compose to rasterize Scene text", visibleTextPixels > 100)
    }
}
