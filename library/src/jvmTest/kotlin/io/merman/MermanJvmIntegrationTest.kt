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
import io.merman.scene.enclosingElements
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
        assertTrue(scene.textRuns().any { it == "Compose" })
        assertFalse(json.contains("<svg"))
        assertFalse(json.contains("foreignObject"))
        val catalog = Merman.runtimeCatalogJson()
        assertContains(catalog, "\"scene\"")
        // The Scene is projected from the resvg-safe SVG, so the SVG renderer stays compiled
        // while raster exports do not.
        assertContains(catalog, "\"svg\"")
        assertFalse(catalog.contains("\"png\""))
    }

    @Test
    fun mathLabelsArriveAsTextRunsPlusHoistedGlyphPaths() {
        val json = Merman.renderSceneJson(
            """flowchart LR
                A["Energy ${'$'}${'$'}E=mc^2${'$'}${'$'}"] --> B[Done]
            """.trimIndent(),
        )
        val scene = MermanScene.decode(json)

        assertTrue(scene.textRuns().any { it == "Energy" })
        assertFalse(json.contains("$$"))
        assertFalse(json.contains("<svg"))
        assertFalse(json.contains("foreignObject"))
        assertFalse(scene.commands.any { it is SceneCommand.DrawGlyph })
        // The formula is hoisted out of the HTML label as a group scaled by the 16px font size
        // whose children are RaTeX glyph outlines.
        val hoisted = scene.commands.withIndex().filter { (index, command) ->
            command is SceneCommand.PushGroup &&
                command.transform.scaleX == 16.0 &&
                command.transform.scaleY == 16.0 &&
                scene.commands.getOrNull(index + 1) is SceneCommand.DrawPath
        }
        assertEquals(1, hoisted.size, "expected one hoisted formula group")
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
                    click Android "https://example.com/android" "Android tooltip"
                """.trimIndent(),
            ),
        )

        val mermanNode = scene.nodeShape("Merman")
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
            .flatMap { it.lines }
            .flatMap { it.runs }
            .first { it.text == "Merman" }
        assertEquals(ScenePaint.Solid(SceneColor(0x1e, 0x3a, 0x8a, 0xff)), mermanLabel.fill)

        assertEquals(
            ScenePaint.Solid(SceneColor(0xfe, 0xf3, 0xc7, 0xff)),
            scene.nodeShape("Android").fill,
        )
        val androidElement = scene.nodeElement("Android")
        assertEquals("https://example.com/android", androidElement.link)
        assertEquals("Android tooltip", androidElement.tooltip)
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

private fun MermanScene.textRuns(): List<String> =
    commands.filterIsInstance<SceneCommand.DrawText>()
        .flatMap { it.lines }
        .flatMap { it.runs }
        .map { it.text }

/** Element metadata of the group that wraps the flowchart node `nodeId`. */
private fun MermanScene.nodeElement(nodeId: String) =
    enclosingElements().first { element ->
        element?.role == "node" && element.id.contains("flowchart-$nodeId-")
    }!!

/** The first shape drawn inside the flowchart node `nodeId`. */
private fun MermanScene.nodeShape(nodeId: String): SceneCommand.DrawPath {
    val elements = enclosingElements()
    return commands.withIndex().first { (index, command) ->
        val element = elements[index]
        command is SceneCommand.DrawPath &&
            element?.role == "node" &&
            element.id.contains("flowchart-$nodeId-")
    }.value as SceneCommand.DrawPath
}
