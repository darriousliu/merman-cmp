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
        assertEquals("0.13.1", Merman.packageVersion)

        val options = MermanDiagramConfig.Default.toDrawListOptionsJson()
        var callbackCount = 0
        val json = MermanEngine(
            optionsJson = options,
            services = MermanEngineServices(
                textMeasurer = MermanTextMeasurer {
                    callbackCount += 1
                    null
                },
            ),
        ).use { engine ->
            engine.drawListJson("flowchart LR\nA[Web WASM] --> B[DrawList v1]")
        }
        val drawList = MermanDrawList.decode(json)
        assertEquals(1, drawList.schemaVersion)
        assertEquals("flowchart", drawList.family)
        assertTrue(callbackCount > 0, "Expected Web WASM transport to invoke host text measurer")

        val jsonDiagram = MermanDrawList.decode(
            Merman.drawListJson("json\n{\"target\":\"web\",\"version\":13.1}", options),
        )
        assertEquals("json", jsonDiagram.family)
        assertTrue(jsonDiagram.groups.isNotEmpty())

        val mindmapDrawList = MermanDrawList.decode(
            Merman.drawListJson("mindmap\n  root((Merman))\n    Web\n    Native", options),
        )
        assertEquals("mindmap", mindmapDrawList.family)
        assertTrue(mindmapDrawList.groups.isNotEmpty())

        val c4BetaDrawList = MermanDrawList.decode(
            Merman.drawListJson(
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
