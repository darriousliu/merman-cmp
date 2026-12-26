package io.merman

import io.merman.compose.MermanDiagramConfig
import io.merman.drawlist.MermanDrawList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MermanWebIntegrationTest {
    @Test
    fun webRenderNpmPackageRendersDrawListAndSvgFallback() = runTest {
        Merman.initialize()
        assertEquals(12, Merman.transportApiVersion)
        assertEquals("0.14.0", Merman.packageVersion)

        val options = MermanDiagramConfig.Default.toDrawListOptionsJson()
        var callbackCount = 0
        val (json, binary) = MermanEngine(
            optionsJson = options,
            services = MermanEngineServices(
                textMeasurer = MermanTextMeasurer {
                    callbackCount += 1
                    null
                },
            ),
        ).use { engine ->
            val src = "flowchart LR\nA[Web WASM] --> B[DrawListBin v1]"
            engine.drawListJson(src) to engine.drawListBinary(src)
        }
        val drawList = MermanDrawList.decode(json)
        val binaryDrawList = MermanDrawList.decodeBinary(binary)
        assertEquals(1, drawList.schemaVersion)
        assertEquals("flowchart", drawList.family)
        assertEquals(drawList, binaryDrawList)
        assertTrue(callbackCount > 0, "Expected Web WASM transport to invoke host text measurer")

        val stepCurveDrawList = MermanDrawList.decodeBinary(
            Merman.drawListBinary(
                "---\nconfig:\n  look: classic\n  htmlLabels: false\n  flowchart:\n    curve: step\n---\nflowchart LR\nA --> B --> C",
                options,
            ),
        )
        assertEquals("flowchart", stepCurveDrawList.family)
        assertTrue(stepCurveDrawList.groups.isNotEmpty())

        val jsonDiagram = MermanDrawList.decodeBinary(
            Merman.drawListBinary("json\n{\"target\":\"web\",\"version\":\"0.14.0\"}", options),
        )
        assertEquals("json", jsonDiagram.family)
        assertTrue(jsonDiagram.groups.isNotEmpty())

        val mindmapDrawList = MermanDrawList.decodeBinary(
            Merman.drawListBinary("mindmap\n  root((Merman))\n    Web\n    Native", options),
        )
        assertEquals("mindmap", mindmapDrawList.family)
        assertTrue(mindmapDrawList.groups.isNotEmpty())

        val c4BetaDrawList = MermanDrawList.decodeBinary(
            Merman.drawListBinary(
                "c4-beta context\n  person u \"User\"\n  softwareSystem s \"Web\"\n  u --> s : \"Uses\"",
                options,
            ),
        )
        assertEquals("c4", c4BetaDrawList.family)
        assertTrue(c4BetaDrawList.groups.isNotEmpty())

        val svg = Merman.renderSvg("---\nconfig:\n  look: handDrawn\n---\nflowchart LR\nA --> B")
        assertContains(svg, "<svg")
    }
}
