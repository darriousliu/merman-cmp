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
import io.merman.compose.MermanDiagramConfig
import io.merman.compose.MermanDrawListCanvas
import io.merman.drawlist.DrawItem
import io.merman.drawlist.MermanDrawList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class MermanAndroidSceneTest {
    @Test
    fun jniDrawListRendersToComposePixels() = runComposeUiTest {
        val source = """
            flowchart LR
                Source["Mermaid source"] --> Merman{"Merman Rust"}
                Merman --> Android["Android / JNI"]
                classDef engine fill:#dbeafe,stroke:#2563eb,color:#1e3a8a,stroke-width:2px
                class Merman engine
        """.trimIndent()
        val options = MermanDiagramConfig(background = "#ffffff").toDrawListOptionsJson()
        val json = Merman.drawListJson(source, options)
        val drawList = MermanDrawList.decode(json)
        val binaryDrawList = MermanDrawList.decodeBinary(Merman.drawListBinary(source, options))
        assertEquals(drawList, binaryDrawList)
        assertEquals(1, drawList.schemaVersion)
        assertEquals("flowchart", drawList.family)
        assertTrue(
            drawList.groups.flatMap { it.items }.filterIsInstance<DrawItem.Text>().isNotEmpty(),
        )
        assertFalse(json.contains("<svg"))
        assertFalse(json.contains("foreignObject"))

        setContent {
            MermanDrawListCanvas(
                drawList = drawList,
                modifier = Modifier.size(800.dp, 480.dp),
            )
        }

        val pixels = onRoot().captureToImage().toPixelMap()
        var visibleTextOrStrokePixels = 0
        for (y in 0 until pixels.height) {
            for (x in 0 until pixels.width) {
                val color = pixels[x, y]
                if (
                    color.alpha > 0.5f &&
                    color.red < 0.65f &&
                    color.green < 0.65f &&
                    color.blue < 0.65f
                ) {
                    visibleTextOrStrokePixels += 1
                }
            }
        }
        assertTrue("Expected Compose to rasterize DrawList v1", visibleTextOrStrokePixels > 100)
    }
}
