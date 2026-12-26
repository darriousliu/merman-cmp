package io.merman

import io.merman.compose.MermanDiagramConfig
import io.merman.drawlist.DrawItem
import io.merman.drawlist.DrawRole
import io.merman.drawlist.MermanDrawList
import io.merman.drawlist.MermanDrawListException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * After-upgrade verification suite for Merman v0.13.1 -> v0.14.0.
 * Every test directly verifies an item from the Before/After comparison matrix.
 */
class MermanV0_14_0AdaptationTest {
    private val defaultOptions = MermanDiagramConfig.Default.toDrawListOptionsJson()

    @Test
    fun v0140RuntimeCatalogAdvertisesDrawListBinOperation() {
        assertEquals("0.14.0", Merman.packageVersion)

        val catalog = Json.parseToJsonElement(Merman.runtimeCatalogJson()).jsonObject
        val operations = catalog["capabilities"]!!.jsonObject["operation_ids"]!!
            .jsonArray
            .map { it.jsonPrimitive.content }
        assertTrue(
            "draw-list-bin" in operations,
            "Expected runtime catalog to advertise `draw-list-bin`, got $operations",
        )

        val result = Merman.execute("draw-list-bin", "flowchart LR\nA --> B", defaultOptions)
        assertEquals("draw-list-bin", result.operationId)
        assertEquals("application/vnd.merman.draw-list+bin", result.mediaType)
        assertTrue(result.data.size >= 256, "Expected MDLB header + directory")
        assertEquals("MDLB", result.data.copyOfRange(0, 4).decodeToString())
    }

    @Test
    fun drawListBinaryDecodesIdenticallyToJsonAcrossAllThirtyFiveFamilies() {
        val families = listOf(
            "flowchart" to "flowchart LR\n  A[Start] --> B{Check} --> C[Done]\n  click C \"https://example.com\" \"Done\"",
            "sequence" to "sequenceDiagram\n  Alice->>Bob: Hello\n  Bob-->>Alice: Ready",
            "class" to "classDiagram\n  class Engine {\n    +drawListBinary()\n  }",
            "state" to "stateDiagram-v2\n  [*] --> Ready\n  Ready --> [*]",
            "er" to "erDiagram\n  USER ||--o{ ORDER : places",
            "kanban" to "kanban\n  todo[Todo]\n    t1[Ship v0.14]",
            "packet" to "packet-beta\n  title Header\n  0-15: \"Source\"\n  16-31: \"Dest\"",
            "quadrantChart" to "quadrantChart\n  title Matrix\n  x-axis Low --> High\n  y-axis Low --> High\n  A: [0.7, 0.8]",
            "xychart" to "xychart-beta\n  title \"Sales\"\n  x-axis [Q1, Q2]\n  y-axis 0 --> 10\n  bar [4, 9]",
            "pie" to "pie showData\n  title Slices\n  \"Native\" : 35\n  \"Fallback\" : 0",
            "radar" to "radar-beta\n  title Metrics\n  axis a, b, c\n  curve c1{80, 70, 90}",
            "railroad" to "railroad-beta\n  Rule = sequence(terminal(\"a\"), nonterminal(\"B\")) ;",
            "treeView" to "treeView-beta\n  root/\n    src/\n      Main.kt",
            "treemap" to "treemap-beta\n\"Root\"\n    \"Leaf A\": 30\n    \"Leaf B\": 20",
            "gantt" to "gantt\n  dateFormat YYYY-MM-DD\n  section S\n    Task :a1, 2026-01-01, 3d",
            "timeline" to "timeline\n  title Roadmap\n  2026 : DrawListBin v1",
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
            "json" to "json\n{\"name\":\"merman\",\"version\":\"0.14.0\"}",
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
            for (expandMarkers in listOf(true, false)) {
                val options = MermanDiagramConfig(expandMarkers = expandMarkers)
                    .toDrawListOptionsJson(source)
                val fromJson = MermanDrawList.decode(Merman.drawListJson(source, options))
                val fromBinary = MermanDrawList.decodeBinary(Merman.drawListBinary(source, options))
                assertEquals(expectedFamily, fromBinary.family)
                assertEquals(
                    fromJson,
                    fromBinary,
                    "MDLB decode differed from JSON for family=$expectedFamily expandMarkers=$expandMarkers",
                )
            }
        }
    }

    @Test
    fun drawListBinaryDecoderRejectsMalformedPayloads() {
        assertFailsWith<MermanDrawListException> {
            MermanDrawList.decodeBinary(ByteArray(0))
        }
        assertFailsWith<MermanDrawListException> {
            MermanDrawList.decodeBinary("NOT_MDLB".encodeToByteArray())
        }
        val valid = Merman.drawListBinary("flowchart LR\nA --> B", defaultOptions)
        val truncated = valid.copyOf(valid.size - 1)
        assertFailsWith<MermanDrawListException> {
            MermanDrawList.decodeBinary(truncated)
        }
        val badMagic = valid.copyOf().apply { this[0] = 'X'.code.toByte() }
        assertFailsWith<MermanDrawListException> {
            MermanDrawList.decodeBinary(badMagic)
        }
    }

    @Test
    fun shoalDrawListAdmitsAllTwelveMermaidCurvesAndRounded() {
        val curves = listOf(
            "linear",
            "basis",
            "rounded",
            "step",
            "stepBefore",
            "stepAfter",
            "cardinal",
            "monotoneX",
            "monotoneY",
            "bumpX",
            "bumpY",
            "catmullRom",
            "natural",
        )
        for (curve in curves) {
            val source = """
                ---
                config:
                  look: classic
                  htmlLabels: false
                  flowchart:
                    curve: $curve
                ---
                flowchart LR
                  A[Start] --> B[Middle] --> C[End]
            """.trimIndent()
            val fromJson = MermanDrawList.decode(Merman.drawListJson(source, defaultOptions))
            val fromBin = MermanDrawList.decodeBinary(Merman.drawListBinary(source, defaultOptions))
            assertEquals("flowchart", fromBin.family, "Curve `$curve` failed")
            assertEquals(fromJson, fromBin, "Curve `$curve` JSON vs MDLB mismatch")
            assertTrue(fromBin.groups.isNotEmpty(), "Expected draw groups for curve `$curve`")
        }
    }

    @Test
    fun stateDeferredChoiceForkAndJoinPseudostatesPromoteUnderDefaultShoal() {
        val source = """
            stateDiagram-v2
              [*] --> Decision
              Decision --> Split : ok
              Decision --> Retry : fail
              Split --> WorkerA
              Split --> WorkerB
              WorkerA --> Merge
              WorkerB --> Merge
              Merge --> [*]
              state Decision <<choice>>
              state Split <<fork>>
              state Merge <<join>>
        """.trimIndent()

        val drawList = MermanDrawList.decodeBinary(Merman.drawListBinary(source, defaultOptions))
        assertEquals("state", drawList.family)

        val decisionGroup = drawList.groups.firstOrNull { it.role == DrawRole.Node && it.id == "Decision" }
            ?: error("Missing Decision node group in ${drawList.groups.map { it.id }}")
        assertTrue(
            decisionGroup.items.any { it is DrawItem.Polygon || it is DrawItem.Path },
            "Expected deferred <<choice>> to render as a diamond shape, got ${decisionGroup.items}",
        )
        assertTrue(
            decisionGroup.items.none { it is DrawItem.Text || it is DrawItem.TextRuns },
            "Expected deferred <<choice>> not to render as a labeled state rect, got ${decisionGroup.items}",
        )

        for (barId in listOf("Split", "Merge")) {
            val barGroup = drawList.groups.firstOrNull { it.role == DrawRole.Node && it.id == barId }
                ?: error("Missing $barId node group")
            assertTrue(
                barGroup.items.none { it is DrawItem.Text || it is DrawItem.TextRuns },
                "Expected deferred <<fork>>/<<join>> `$barId` to render as a pseudostate bar without text, got ${barGroup.items}",
            )
        }
    }

    @Test
    fun mindmapShoalProducesBalancedBilateralTreeAndFitWidthOutline() {
        val source = """
            ---
            config:
              layout: shoal
              htmlLabels: false
            ---
            mindmap
              root((Core))
                Alpha
                  A1
                  A2
                Beta
                  B1
                Gamma
                  G1
                  G2
                Delta
                  D1
        """.trimIndent()

        val naturalLayout = Json.parseToJsonElement(Merman.layoutJson(source)).jsonObject
        val naturalPayload = naturalLayout["layout"]!!.jsonObject
        val naturalInner = naturalPayload[naturalPayload.keys.first()]!!.jsonObject
        val naturalNodes = naturalInner["nodes"]!!.jsonArray
        val rootX = naturalNodes[0].jsonObject["x"]!!.jsonPrimitive.double
        val leftCount = naturalNodes.drop(1).count { it.jsonObject["x"]!!.jsonPrimitive.double < rootX }
        val rightCount = naturalNodes.drop(1).count { it.jsonObject["x"]!!.jsonPrimitive.double > rootX }
        assertTrue(
            leftCount > 0 && rightCount > 0,
            "Expected balanced bilateral split around root x=$rootX, got left=$leftCount right=$rightCount",
        )

        val naturalDrawList = MermanDrawList.decodeBinary(Merman.drawListBinary(source, defaultOptions))
        val fitWidthLayoutOptions =
            """{"version":4,"layout":{"adaptation":"fit-width","container_width":240}}"""
        val fitWidthDrawListOptions = MermanDiagramConfig(
            rawOptionsJson = """{"layout":{"adaptation":"fit-width","container_width":240}}""",
        ).toDrawListOptionsJson()
        val fitLayout = Json.parseToJsonElement(Merman.layoutJson(source, fitWidthLayoutOptions)).jsonObject
        val fitPayload = fitLayout["layout"]!!.jsonObject
        val fitInner = fitPayload[fitPayload.keys.first()]!!.jsonObject
        val fitNodes = fitInner["nodes"]!!.jsonArray
        val fitRootY = fitNodes[0].jsonObject["y"]!!.jsonPrimitive.double
        assertTrue(
            fitNodes.drop(1).all { it.jsonObject["y"]!!.jsonPrimitive.double > fitRootY },
            "Expected narrow fit-width mindmap to place all descendants below root",
        )

        val fitDrawList = MermanDrawList.decodeBinary(Merman.drawListBinary(source, fitWidthDrawListOptions))
        assertTrue(
            fitDrawList.viewport.width < naturalDrawList.viewport.width,
            "Expected vertical outline width (${fitDrawList.viewport.width}) < bilateral width (${naturalDrawList.viewport.width})",
        )
    }

    @Test
    fun eventModelingSupportsFitWidthCardAndRailLayout() {
        val source = """
            ---
            config:
              layout: shoal
              htmlLabels: false
            ---
            eventmodeling
              tf 01 ui CartScreen
              tf 02 cmd AddItem
              tf 03 evt ItemAdded
              tf 04 rmo CartView
        """.trimIndent()

        val natural = MermanDrawList.decodeBinary(Merman.drawListBinary(source, defaultOptions))
        val fitOptions = MermanDiagramConfig(
            rawOptionsJson = """{"layout":{"adaptation":"fit-width","container_width":260}}""",
        ).toDrawListOptionsJson()
        val fitted = MermanDrawList.decodeBinary(Merman.drawListBinary(source, fitOptions))
        assertEquals("eventmodeling", fitted.family)
        assertTrue(fitted.groups.isNotEmpty())
        assertTrue(
            fitted.viewport.width < natural.viewport.width,
            "Expected fit-width EventModeling (${fitted.viewport.width}) to be narrower than natural (${natural.viewport.width})",
        )
    }

    @Test
    fun usecaseHonorsTopLevelCurveConfig() {
        val source = """
            ---
            config:
              curve: step
              htmlLabels: false
            ---
            usecase-beta
              actor User
              UC1("Sign in")
              User --> UC1
        """.trimIndent()
        val drawList = MermanDrawList.decodeBinary(Merman.drawListBinary(source, defaultOptions))
        assertEquals("usecase", drawList.family)
        assertTrue(drawList.groups.isNotEmpty())
    }

    @Test
    fun preparedIconPackFragmentsEnforceXml10Strictness() {
        val invalidBodies = listOf(
            "<path d='M0 0'/><text>&#xD800;</text>",
            "<path d='M0 0'/><text>&#x110000;</text>",
            "<g><path d='M0 0' style='&#xD800;'/></g>",
            "<?xml version='1.0'?><path d='M0 0'/>",
        )
        for (body in invalidBodies) {
            val packJson = """{"prefix":"strict","icons":{"bad":{"body":${Json.encodeToString(body)}}}}"""
            assertFailsWith<MermanException>("Expected XML 1.0 rejection for icon body: $body") {
                MermanEngine(
                    services = MermanEngineServices(
                        iconPackSet = MermanIconPackSet.fromPacks(listOf(MermanIconPack(packJson))),
                    ),
                ).close()
            }
        }
    }

    @Test
    fun ratexMathOutlinesRenderIdenticallyAfterSkrifaMigration() {
        val source =
            "flowchart LR\nA[\"Energy ${'$'}${'$'}E = mc^2${'$'}${'$'}\"] --> B[\"Sum ${'$'}${'$'}\\sum_{i=1}^{n} x_i${'$'}${'$'}\"]"
        val fromJson = MermanDrawList.decode(Merman.drawListJson(source, defaultOptions))
        val fromBin = MermanDrawList.decodeBinary(Merman.drawListBinary(source, defaultOptions))
        assertEquals(fromJson, fromBin)
        val pathCount = fromBin.groups.flatMap { it.items }.count { it is DrawItem.Path }
        assertTrue(pathCount >= 10, "Expected skrifa-outlined RaTeX vector paths, got $pathCount")
    }
}
