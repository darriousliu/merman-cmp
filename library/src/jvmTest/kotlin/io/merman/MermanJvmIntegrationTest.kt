package io.merman

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.merman.compose.MermanDiagramConfig
import io.merman.compose.MermanDrawListCanvas
import io.merman.compose.svgArcTo
import io.merman.drawlist.DrawColor
import io.merman.drawlist.DrawItem
import io.merman.drawlist.DrawRole
import io.merman.drawlist.MermanDrawList
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MermanJvmIntegrationTest {
    private val defaultDrawListOptions =
        MermanDiagramConfig.Default.toDrawListOptionsJson()

    @Test
    fun nativeAbiV4RendersDirectDrawListThroughJna() {
        val json = Merman.drawListJson(
            """
            flowchart LR
                Compose --> Merman
                Merman --> JVM
            """.trimIndent(),
            defaultDrawListOptions,
        )
        val drawList = MermanDrawList.decode(json)

        assertEquals(1, drawList.schemaVersion)
        assertEquals("flowchart", drawList.family)
        assertTrue(drawList.markers.isEmpty(), "expand_markers=true should clear marker table")
        assertTrue(drawList.allTexts().contains("Compose"))
        assertFalse(json.contains("<svg"))
        assertFalse(json.contains("foreignObject"))

        val catalog = Merman.runtimeCatalogJson()
        assertContains(catalog, "\"draw-list\"")
        assertContains(catalog, "\"layout-shoal\"")
        assertContains(catalog, "\"parity-svg\"")
        assertContains(catalog, "\"rough-svg\"")
        assertContains(catalog, "\"svg\"")
        assertFalse(catalog.contains("\"ascii\""))
        assertFalse(catalog.contains("\"analysis\""))
        assertFalse(catalog.contains("\"png\""))
    }

    @Test
    fun mathLabelsArriveAsNativeVectorPathsWithoutForeignObject() {
        val json = Merman.drawListJson(
            """
            flowchart LR
                A["Energy ${'$'}${'$'}E=mc^2${'$'}${'$'}"] --> B[Done]
            """.trimIndent(),
            defaultDrawListOptions,
        )
        val drawList = MermanDrawList.decode(json)

        assertTrue(drawList.allTexts().any { it.contains("Energy") })
        assertFalse(json.contains("$$"))
        assertFalse(json.contains("<svg"))
        assertFalse(json.contains("foreignObject"))
        val vectorItems = drawList.groups.flatMap { it.items }.count {
            it is DrawItem.Path || it is DrawItem.Rect
        }
        assertTrue(vectorItems > 5, "Expected RaTeX math vector primitives, got $vectorItems")
    }

    @Test
    fun classDefStylesAndClickInteractionSurviveNativeDrawListBoundary() {
        val drawList = MermanDrawList.decode(
            Merman.drawListJson(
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
                defaultDrawListOptions,
            ),
        )

        val mermanPaints = drawList.groups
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
        val mermanPaint = mermanPaints.first { paint ->
            paint.fill != null && abs(paint.fill.red - 0xdb) < 1.0
        }
        assertColorRgb(mermanPaint.fill, 0xdb, 0xea, 0xfe)
        assertColorRgb(mermanPaint.stroke?.color, 0x25, 0x63, 0xeb)
        assertEquals(2.0, mermanPaint.stroke?.width)

        val mermanTextStyle = drawList.groups
            .flatMap { it.items }
            .firstNotNullOf { item ->
                when (item) {
                    is DrawItem.Text -> item.style.takeIf { item.text == "Merman" }
                    is DrawItem.TextRuns -> item.style.takeIf { item.runs.any { r -> r.text == "Merman" } }
                    else -> null
                }
            }
        assertColorRgb(mermanTextStyle.fill, 0x1e, 0x3a, 0x8a)

        val androidPaint = mermanPaints.first { paint ->
            paint.fill != null && abs(paint.fill.red - 0xfe) < 1.0
        }
        assertColorRgb(androidPaint.fill, 0xfe, 0xf3, 0xc7)

        val androidGroup = drawList.groups.first { group ->
            group.interaction?.href == "https://example.com/android"
        }
        assertEquals("https://example.com/android", androidGroup.interaction?.href)
        assertEquals("Android tooltip", androidGroup.interaction?.tooltip)
    }

    @Test
    fun allThirtyFiveDrawListV1FamiliesDecodeAndRenderCleanly() {
        val families = listOf(
            "flowchart" to "flowchart LR\n  A[Start] --> B{Check} --> C[Done]",
            "sequence" to "sequenceDiagram\n  Alice->>Bob: Hello\n  Bob-->>Alice: Ready",
            "class" to "classDiagram\n  class Engine {\n    +drawListJson()\n  }",
            "state" to "stateDiagram-v2\n  [*] --> Ready\n  Ready --> [*]",
            "er" to "erDiagram\n  USER ||--o{ ORDER : places",
            "kanban" to "kanban\n  todo[Todo]\n    t1[Ship v1]",
            "packet" to "packet-beta\n  title Header\n  0-15: \"Source\"\n  16-31: \"Dest\"",
            "quadrantChart" to "quadrantChart\n  title Matrix\n  x-axis Low --> High\n  y-axis Low --> High\n  A: [0.7, 0.8]",
            "xychart" to "xychart-beta\n  title \"Sales\"\n  x-axis [Q1, Q2]\n  y-axis 0 --> 10\n  bar [4, 9]",
            "pie" to "pie showData\n  title Slices\n  \"Native\" : 35\n  \"Fallback\" : 0",
            "radar" to "radar-beta\n  title Metrics\n  axis a, b, c\n  curve c1{80, 70, 90}",
            "railroad" to "railroad-beta\n  Rule = sequence(terminal(\"a\"), nonterminal(\"B\")) ;",
            "treeView" to "treeView-beta\n  root/\n    src/\n      Main.kt",
            "treemap" to "treemap-beta\n\"Root\"\n    \"Leaf A\": 30\n    \"Leaf B\": 20",
            "gantt" to "gantt\n  dateFormat YYYY-MM-DD\n  section S\n    Task :a1, 2026-01-01, 3d",
            "timeline" to "timeline\n  title Roadmap\n  2026 : DrawList v1",
            "gitGraph" to "gitGraph\n  commit id: \"c1\"\n  branch dev\n  commit id: \"c2\"\n  checkout main\n  merge dev",
            "agentflow" to "agentflow-beta LR\n  flow F[Agent]\n    A[Ask]@{shape: input}\n    B[Run]@{shape: tool}\n    A --> B\n  end",
            "journey" to "journey\n  title Flow\n  section Step\n    Try CMP: 5: Dev",
            "c4" to "C4Context\n  Person(u, \"User\")\n  System(s, \"Merman\")\n  Rel(u, s, \"Renders\")",
            "architecture" to "architecture-beta\n  service api(server)[API]\n  service db(database)[DB]\n  api:R --> L:db",
            "block" to "block-beta\n  columns 2\n  A[\"App\"] B[\"DB\"]\n  A --> B",
            "cynefin" to "cynefin-beta\n  clear\n    \"Runbook\"\n  complex\n    \"Retrospective\"\n  clear --> complex : \"Probe\"",
            "eventmodeling" to "eventmodeling\n  tf 01 ui CartScreen\n  tf 02 cmd AddItem\n  tf 03 evt ItemAdded",
            "info" to "info",
            "ishikawa" to "ishikawa-beta\n  Problem\n    Cause A",
            "json" to "json\n{\"name\":\"merman\",\"version\":13.1}",
            "mindmap" to "mindmap\n  root((Plan))\n    Research\n    Delivery",
            "requirement" to "requirementDiagram\n  requirement Approval {\n    id: 1\n    text: Obtain approval\n    risk: high\n  }",
            "sankey" to "sankey-beta\nSource,Target,5",
            "swimlane" to "swimlane-beta LR\n  subgraph Customer\n    Request[Request]\n  end\n  subgraph Support\n    Answer[Answer]\n  end\n  Request --> Answer",
            "usecase" to "usecase-beta\n  actor User\n  A[Sign in]\n  User --> A",
            "venn" to "venn-beta\n  set A[\"Alpha\"]:20\n  set B[\"Beta\"]:12\n  union A,B[\"AB\"]:3",
            "wardley" to "wardley-beta\n  anchor User [0.95, 0.90]\n  component App [0.75, 0.85]\n  User -> App",
            "zenuml" to "zenuml\n  Alice->Bob: Hello\n  Bob-->Alice: Reply",
        )

        assertEquals(35, families.size)
        for ((expectedFamily, source) in families) {
            val options = MermanDiagramConfig.Default.toDrawListOptionsJson(source)
            val drawList = MermanDrawList.decode(Merman.drawListJson(source, options))
            assertEquals(expectedFamily, drawList.family, "Family mismatch for $expectedFamily")
            assertTrue(drawList.groups.isNotEmpty(), "Expected non-empty groups for $expectedFamily")
        }
    }

    @Test
    fun composeCanvasRendersDrawListPixelsAndThemeColors() = runComposeUiTest {
        val drawList = MermanDrawList.decode(
            Merman.drawListJson(
                "flowchart LR\nA[Visible label] --> B{Ready?} --> C[Done]",
                MermanDiagramConfig(background = "#ffffff").toDrawListOptionsJson(),
            ),
        )

        setContent {
            MermanDrawListCanvas(
                drawList = drawList,
                modifier = Modifier.size(800.dp, 480.dp),
            )
        }

        val pixels = onRoot().captureToImage().toPixelMap()
        var darkPixels = 0
        var coloredPixels = 0
        for (y in 0 until pixels.height) {
            for (x in 0 until pixels.width) {
                val color = pixels[x, y]
                val spread = maxOf(color.red, color.green, color.blue) -
                    minOf(color.red, color.green, color.blue)
                if (color.alpha > 0.5f && spread > 0.04f) coloredPixels += 1
                if (color.alpha > 0.5f && color.red < 0.65f && color.green < 0.65f && color.blue < 0.65f) {
                    darkPixels += 1
                }
            }
        }
        assertTrue(darkPixels > 100, "Expected text and stroke rasterization, got $darkPixels")
        assertTrue(coloredPixels > 200, "Expected resolved theme fills, got $coloredPixels")

        val arcPath = Path().apply {
            moveTo(100f, 50f)
            svgArcTo(100.0, 50.0, 50.0, 50.0, 0.0, largeArc = true, clockwise = true, x2 = 50.0, y2 = 0.0)
        }
        val bounds = arcPath.getBounds()
        assertTrue(bounds.left in -0.1f..0.1f, "Expected Skia Path arc left ~0, got ${bounds.left}")
        assertTrue(bounds.bottom in 99.9f..100.1f, "Expected Skia Path arc bottom ~100, got ${bounds.bottom}")
    }
}

private fun MermanDrawList.allTexts(): List<String> =
    groups.flatMap { it.items }.flatMap { item ->
        when (item) {
            is DrawItem.Text -> listOf(item.text)
            is DrawItem.TextRuns -> item.runs.map { it.text }
            else -> emptyList()
        }
    }

private fun assertColorRgb(color: DrawColor?, r: Int, g: Int, b: Int) {
    assertNotNull(color)
    assertTrue(abs(color.red - r) < 1.0, "Expected red=$r, got ${color.red}")
    assertTrue(abs(color.green - g) < 1.0, "Expected green=$g, got ${color.green}")
    assertTrue(abs(color.blue - b) < 1.0, "Expected blue=$b, got ${color.blue}")
}
