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
        assertEquals("0.12.3", Merman.packageVersion)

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

        val svg = Merman.renderSvg("mindmap\n  root((Merman))\n    Web\n    Native")
        assertContains(svg, "<svg")
    }
}
