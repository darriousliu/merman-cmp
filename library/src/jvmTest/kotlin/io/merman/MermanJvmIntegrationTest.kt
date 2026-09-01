package io.merman

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.merman.compose.MermanSceneCanvas
import io.merman.scene.MermanScene
import io.merman.scene.SceneColor
import io.merman.scene.SceneCommand
import io.merman.scene.ScenePaint
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MermanJvmIntegrationTest {
    @Test
    fun nativeAbiRendersDirectSceneThroughJna() {
        val json = Merman.renderSceneJson(
            """
            flowchart LR
                Compose --> Merman
                Merman --> JVM
            """.trimIndent(),
        )
        val scene = MermanScene.decode(json)

        assertTrue(scene.commands.any { it is SceneCommand.DrawPath })
        assertTrue(
            scene.commands.filterIsInstance<SceneCommand.DrawText>()
                .flatMap { it.lines }
                .flatMap { it.runs }
                .any { it.text == "Compose" },
        )
        assertFalse(json.contains("<svg"))
        assertFalse(json.contains("foreignObject"))
        assertContains(Merman.runtimeCatalogJson(), "\"scene\"")
        assertFalse(Merman.runtimeCatalogJson().contains("\"png\""))
        assertFalse(Merman.runtimeCatalogJson().contains("\"svg\""))
    }

    @Test
    fun ratexMathIsEmittedAsSceneCommands() {
        val json = Merman.renderSceneJson(
            """flowchart LR
                A["Energy ${'$'}${'$'}E=mc^2${'$'}${'$'}"] --> B[Done]
            """.trimIndent(),
        )
        val scene = MermanScene.decode(json)

        assertTrue(scene.commands.any { it is SceneCommand.DrawPath })
        assertFalse(scene.commands.any { it is SceneCommand.DrawGlyph })
        assertFalse(json.contains("<svg"))
    }

    @Test
    fun classDefStylesSurviveNativeSceneBoundary() {
        val scene = MermanScene.decode(
            Merman.renderSceneJson(
                """
                flowchart LR
                    Source --> Merman
                    Merman --> Android
                    classDef engine fill:#dbeafe,stroke:#2563eb,color:#1e3a8a,stroke-width:2px
                    classDef platform fill:#fef3c7,stroke:#d97706,color:#78350f
                    class Merman engine
                    class Android platform
                """.trimIndent(),
            ),
        )

        val mermanNode = scene.commands.filterIsInstance<SceneCommand.DrawPath>()
            .first { it.element?.id == "Merman" && it.element.role == "node" }
        assertEquals(
            ScenePaint.Solid(SceneColor(0xdb, 0xea, 0xfe, 0xff)),
            mermanNode.fill,
        )
        assertEquals(
            ScenePaint.Solid(SceneColor(0x25, 0x63, 0xeb, 0xff)),
            mermanNode.stroke?.paint,
        )
        assertEquals(2.0, mermanNode.stroke?.width)

        val mermanLabel = scene.commands.filterIsInstance<SceneCommand.DrawText>()
            .first { it.element?.id == "Merman" && it.element.role == "node-label" }
        assertEquals(
            ScenePaint.Solid(SceneColor(0x1e, 0x3a, 0x8a, 0xff)),
            mermanLabel.lines.first().runs.first().fill,
        )

        val androidNode = scene.commands.filterIsInstance<SceneCommand.DrawPath>()
            .first { it.element?.id == "Android" && it.element.role == "node" }
        assertEquals(
            ScenePaint.Solid(SceneColor(0xfe, 0xf3, 0xc7, 0xff)),
            androidNode.fill,
        )
    }

    @Test
    fun composeCanvasRendersTextPixelsInsteadOfBlankLabels() = runComposeUiTest {
        val scene = MermanScene.decode(
            Merman.renderSceneJson("flowchart LR\nA[Visible label] --> B[Compose]"),
        )
        val textCommands = scene.commands.filterIsInstance<SceneCommand.DrawText>()
        assertTrue(textCommands.isNotEmpty())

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
        var darkPixels = 0
        for (y in 0 until pixels.height) {
            for (x in 0 until pixels.width) {
                val color = pixels[x, y]
                if (
                    color.alpha > 0.5f &&
                    color.red < 0.65f &&
                    color.green < 0.65f &&
                    color.blue < 0.65f
                ) {
                    darkPixels += 1
                }
            }
        }
        assertTrue(darkPixels > 100, "Expected platform text rasterization, got $darkPixels pixels")
    }

    @Test
    fun composeCanvasKeepsThemeColorsWithoutBlackBlocks() = runComposeUiTest {
        val scene = MermanScene.decode(
            Merman.renderSceneJson("flowchart LR\nA[Start] --> B{Ready?} --> C[Done]"),
        ).copy(background = SceneColor(255, 255, 255, 255))

        setContent {
            MermanSceneCanvas(
                scene = scene,
                modifier = Modifier.size(800.dp, 480.dp),
            )
        }

        val pixels = onRoot().captureToImage().toPixelMap()
        var coloredPixels = 0
        var nearBlackPixels = 0
        for (y in 0 until pixels.height) {
            for (x in 0 until pixels.width) {
                val color = pixels[x, y]
                val spread = maxOf(color.red, color.green, color.blue) -
                    minOf(color.red, color.green, color.blue)
                if (color.alpha > 0.5f && spread > 0.04f) coloredPixels += 1
                if (
                    color.alpha > 0.5f &&
                    color.red < 0.1f && color.green < 0.1f && color.blue < 0.1f
                ) {
                    nearBlackPixels += 1
                }
            }
        }
        assertTrue(coloredPixels > 200, "Expected resolved theme colors")
        assertTrue(
            nearBlackPixels < pixels.width * pixels.height / 3,
            "Scene unexpectedly collapsed into a black block",
        )
    }
}
