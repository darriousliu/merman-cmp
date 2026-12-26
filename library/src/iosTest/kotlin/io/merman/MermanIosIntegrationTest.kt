package io.merman

import io.merman.compose.MermanDiagramConfig
import io.merman.drawlist.DrawItem
import io.merman.drawlist.DrawRole
import io.merman.drawlist.MermanDrawList
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MermanIosIntegrationTest {
    @Test
    fun nativeAbiV4RendersDirectDrawList() {
        val json = Merman.drawListJson(
            """
            flowchart LR
                Compose --> Merman
                Merman --> iOS
                classDef engine fill:#dbeafe,stroke:#2563eb,color:#1e3a8a,stroke-width:2px
                class Merman engine
            """.trimIndent(),
            MermanDiagramConfig.Default.toDrawListOptionsJson(),
        )
        val drawList = MermanDrawList.decode(json)
        assertEquals(1, drawList.schemaVersion)
        assertEquals("flowchart", drawList.family)

        val paint = drawList.groups
            .filter { it.role == DrawRole.Node }
            .flatMap { it.items }
            .mapNotNull { item ->
                when (item) {
                    is DrawItem.Rect -> item.paint
                    is DrawItem.Path -> item.path.paint
                    is DrawItem.Polygon -> item.paint
                    else -> null
                }
            }
            .first { it.fill != null && abs(it.fill.red - 0xdb) < 1.0 }
        assertNotNull(paint.fill)
        assertTrue(abs(paint.fill.red - 0xdb) < 1.0)
        assertEquals(2.0, paint.stroke?.width)

        val mermanStyle = drawList.groups
            .flatMap { it.items }
            .firstNotNullOf { item ->
                when (item) {
                    is DrawItem.Text -> item.style.takeIf { item.text == "Merman" }
                    is DrawItem.TextRuns -> item.style.takeIf { item.runs.any { r -> r.text == "Merman" } }
                    else -> null
                }
            }
        assertTrue(abs(mermanStyle.fill.red - 0x1e) < 1.0)
        assertFalse(json.contains("<svg"))
        assertFalse(json.contains("foreignObject"))

        val catalog = Merman.runtimeCatalogJson()
        assertTrue(catalog.contains("\"draw-list\""))
        assertTrue(catalog.contains("\"draw-list-bin\""))
        assertTrue(catalog.contains("\"layout-shoal\""))
        assertTrue(catalog.contains("\"parity-svg\""))
        assertTrue(catalog.contains("\"rough-svg\""))
        assertTrue(catalog.contains("\"svg\""))

        val options = MermanDiagramConfig.Default.toDrawListOptionsJson()
        val stepSource =
            "---\nconfig:\n  look: classic\n  htmlLabels: false\n  flowchart:\n    curve: step\n---\nflowchart LR\nA --> B --> C"
        val stepFromJson = MermanDrawList.decode(Merman.drawListJson(stepSource, options))
        val stepFromBin = MermanDrawList.decodeBinary(Merman.drawListBinary(stepSource, options))
        assertEquals(stepFromJson, stepFromBin)

        val jsonDrawList = MermanDrawList.decodeBinary(
            Merman.drawListBinary("json\n{\"platform\":\"iOS\",\"families\":35}", options),
        )
        assertEquals("json", jsonDrawList.family)
        assertTrue(jsonDrawList.groups.isNotEmpty())

        val mindmapDrawList = MermanDrawList.decodeBinary(
            Merman.drawListBinary("mindmap\n  root((iOS))\n    DrawList\n    Shoal", options),
        )
        assertEquals("mindmap", mindmapDrawList.family)
        assertTrue(mindmapDrawList.groups.isNotEmpty())

        val c4BetaDrawList = MermanDrawList.decodeBinary(
            Merman.drawListBinary(
                "c4-beta context\n  person u \"User\"\n  softwareSystem s \"iOS App\"\n  u --> s : \"Uses\"",
                options,
            ),
        )
        assertEquals("c4", c4BetaDrawList.family)
        assertTrue(c4BetaDrawList.groups.isNotEmpty())
    }
}
