package io.merman

import io.merman.compose.MermanCompatibility
import io.merman.compose.MermanDiagramConfig
import io.merman.compose.MermanLayout
import io.merman.drawlist.DrawItem
import io.merman.drawlist.DrawRole
import io.merman.drawlist.MermanDrawList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * After-upgrade verification suite for Merman v0.12.3 -> v0.13.1 (covering v0.12.4, v0.12.5,
 * v0.13.0, and v0.13.1). Every test directly verifies an item from the Before/After matrix.
 */
class MermanV0_13_1AdaptationTest {
    private val defaultOptions = MermanDiagramConfig.Default.toDrawListOptionsJson()

    @Test
    fun v0131RuntimeCatalogAdvertisesNewCapabilitiesAndJsonFamily() {
        assertTrue(Merman.packageVersion.isNotEmpty())

        val diagrams = Json.parseToJsonElement(Merman.supportedDiagramsJson())
            .jsonArray
            .map { it.jsonPrimitive.content }
        assertTrue("json" in diagrams, "Expected supported diagrams to include `json`")

        val catalog = Json.parseToJsonElement(Merman.runtimeCatalogJson()).jsonObject
        val capabilities = catalog["capabilities"]!!.jsonObject["capability_ids"]!!
            .jsonArray
            .map { it.jsonPrimitive.content }
            .toSet()
        assertTrue("draw-list" in capabilities)
        assertTrue("layout-shoal" in capabilities)
        assertTrue("parity-svg" in capabilities)
        assertTrue("rough-svg" in capabilities)

        val optionGroups = catalog["option_group_ids"]!!
            .jsonArray
            .map { it.jsonPrimitive.content }
            .toSet()
        assertTrue("compatibility" in optionGroups)
    }

    @Test
    fun allFourteenPreviouslyUnsupportedDrawListFamiliesNowRender() {
        val newlySupported = listOf(
            "architecture" to "architecture-beta\n  service api(server)[API]\n  service db(database)[DB]\n  api:R --> L:db",
            "block" to "block-beta\n  columns 2\n  A[\"App\"] B[\"DB\"]\n  A --> B",
            "cynefin" to "cynefin-beta\n  clear\n    \"Runbook\"\n  complex\n    \"Retrospective\"\n  clear --> complex : \"Probe\"",
            "eventmodeling" to "eventmodeling\n  tf 01 ui CartScreen\n  tf 02 cmd AddItem\n  tf 03 evt ItemAdded",
            "info" to "info",
            "ishikawa" to "ishikawa-beta\n  Problem\n    Cause A",
            "mindmap" to "mindmap\n  root((Plan))\n    Research\n    Delivery",
            "requirement" to "requirementDiagram\n  requirement Approval {\n    id: 1\n    text: Obtain approval\n    risk: high\n  }",
            "sankey" to "sankey-beta\nSource,Target,5",
            "swimlane" to "swimlane-beta LR\n  subgraph Customer\n    Request[Request]\n  end\n  subgraph Support\n    Answer[Answer]\n  end\n  Request --> Answer",
            "usecase" to "usecase-beta\n  actor User\n  A[Sign in]\n  User --> A",
            "venn" to "venn-beta\n  set A[\"Alpha\"]:20\n  set B[\"Beta\"]:12\n  union A,B[\"AB\"]:3",
            "wardley" to "wardley-beta\n  anchor User [0.95, 0.90]\n  component App [0.75, 0.85]\n  User -> App",
            "zenuml" to "zenuml\n  Alice->Bob: Hello\n  Bob-->Alice: Reply",
        )

        assertEquals(14, newlySupported.size)
        for ((expectedFamily, source) in newlySupported) {
            val drawList = MermanDrawList.decode(Merman.drawListJson(source, defaultOptions))
            assertEquals(expectedFamily, drawList.family)
            assertTrue(drawList.groups.isNotEmpty(), "Expected draw groups for $expectedFamily")
        }
    }

    @Test
    fun newJsonAndYamlHeadersRenderAsJsonDrawListFamily() {
        val cases = listOf(
            "json" to "json\n{\"name\": \"merman\", \"version\": 13.1, \"color\": \"#2563eb\"}",
            "json-beta" to "json-beta\n{\"items\": [1, 2, 3]}",
            "yaml" to "yaml\nservice: merman\nversion: 13.1\nfeatures:\n  - draw-list\n  - shoal",
            "yaml-beta" to "yaml-beta\nstatus: ready",
        )
        for ((label, source) in cases) {
            val drawList = MermanDrawList.decode(Merman.drawListJson(source, defaultOptions))
            assertEquals("json", drawList.family, "Expected family `json` for $label")
            assertTrue(drawList.groups.isNotEmpty(), "Expected non-empty groups for $label")
        }
    }

    @Test
    fun newC4BetaSyntaxRendersAsC4DrawList() {
        val source = """
            c4-beta context
              title Merman CMP Architecture
              person user "Developer" "Authors Mermaid diagrams"
              group app "merman-cmp" {
                softwareSystem canvas "DrawList Canvas" "Compose 2D vector painter"
              }
              user --> canvas : "Renders"
        """.trimIndent()
        val drawList = MermanDrawList.decode(Merman.drawListJson(source, defaultOptions))
        assertEquals("c4", drawList.family)
        assertTrue(drawList.groups.isNotEmpty())
    }

    @Test
    fun optionsV4CompatibilityAndPreferShoalControlLayoutAndMermaid12DrawList() {
        val defaultPlan = Json.parseToJsonElement(
            Merman.svgPlanJson("flowchart LR\nA --> B"),
        ).jsonObject
        val defaultRequired = defaultPlan["required_capability_ids"]!!
            .jsonArray
            .map { it.jsonPrimitive.content }
        assertEquals(listOf("layout-shoal"), defaultRequired)

        val mermaid12Config = MermanDiagramConfig(
            compatibility = MermanCompatibility.Mermaid12,
        )
        val v12Plan = Json.parseToJsonElement(
            Merman.svgPlanJson("flowchart LR\nA --> B", mermaid12Config.toSvgFallbackOptionsJson()),
        ).jsonObject
        val v12Required = v12Plan["required_capability_ids"]!!
            .jsonArray
            .map { it.jsonPrimitive.content }
        assertTrue("layout-shoal" !in v12Required, "Mermaid 12 should disable implicit Shoal: $v12Required")

        // v0.13.1 allows Mermaid 12 native DrawList rendering when explicitly configured.
        val v12DrawList = MermanDrawList.decode(
            Merman.drawListJson(
                "flowchart LR\nA --> B",
                MermanDiagramConfig(
                    compatibility = MermanCompatibility.Mermaid12,
                    layout = MermanLayout.Dagre,
                ).toDrawListOptionsJson(),
            ),
        )
        assertEquals("flowchart", v12DrawList.family)

        // Explicit prefer_shoal=true overrides Mermaid 12's implicit non-Shoal default.
        val v12PreferShoalPlan = Json.parseToJsonElement(
            Merman.svgPlanJson(
                "flowchart LR\nA --> B",
                MermanDiagramConfig(
                    compatibility = MermanCompatibility.Mermaid12,
                    preferShoal = true,
                ).toSvgFallbackOptionsJson(),
            ),
        ).jsonObject
        val v12ShoalRequired = v12PreferShoalPlan["required_capability_ids"]!!
            .jsonArray
            .map { it.jsonPrimitive.content }
        assertEquals(listOf("layout-shoal"), v12ShoalRequired)
    }

    @Test
    fun mermaid13ThemeAliasesFrontmatterExtensionsAndYamlAnchorSecurityWork() {
        for (alias in listOf("auto", "classic", "classic-dark")) {
            val source = """
                ---
                config:
                  look: classic
                  theme: $alias
                  htmlLabels: false
                  flowchart:
                    curve: linear
                ---
                flowchart LR
                  A[Start] --> B[End]
            """.trimIndent()
            val drawList = MermanDrawList.decode(Merman.drawListJson(source, defaultOptions))
            assertEquals("flowchart", drawList.family, "Theme alias `$alias` failed")
        }

        // Leading comment before frontmatter is now accepted under Mermaid 13.
        val leadingCommentSource = """
            %% leading comment before frontmatter
            ---
            title: Leading Comment Diagram
            ---
            flowchart LR
              A --> B
        """.trimIndent()
        val parsed = Merman.parseJson(leadingCommentSource)
        assertContains(parsed, "flowchart")

        // YAML anchors/aliases in frontmatter are rejected under Mermaid 13 security rules.
        val yamlAnchorSource = """
            ---
            base: &b
              k: v
            ref: *b
            ---
            flowchart LR
              A --> B
        """.trimIndent()
        assertFailsWith<MermanException> {
            Merman.parseJson(yamlAnchorSource)
        }
    }

    @Test
    fun mermaid13ExplicitInvalidLayoutFailsClosedWithStructuredDiagnostic() {
        val tidyOnFlow = assertFailsWith<MermanException> {
            Merman.renderSvg("%%{init: {'layout': 'tidy-tree'}}%%\nflowchart LR\nA --> B")
        }
        assertEquals(
            "merman.render.unsupported_layout_backend",
            tidyOnFlow.diagnosticDetails?.code,
        )

        val shoalOnPie = assertFailsWith<MermanException> {
            Merman.renderSvg(
                "pie\n  \"Open\" : 2\n  \"Closed\" : 3",
                MermanDiagramConfig(layout = MermanLayout.Shoal).toSvgFallbackOptionsJson(),
            )
        }
        assertEquals(
            "merman.render.unsupported_layout_backend",
            shoalOnPie.diagnosticDetails?.code,
        )
        assertEquals("pie", shoalOnPie.diagnosticDetails?.diagramType)
    }

    @Test
    fun flowchartCompactEdgeLabelBackplatePreservesFullOpacity() {
        val drawList = MermanDrawList.decode(
            Merman.drawListJson("flowchart LR\nA -->|Edge Label| B", defaultOptions),
        )
        val alphas = drawList.groups
            .filter { it.role == DrawRole.EdgeLabel }
            .flatMap { it.items }
            .mapNotNull { (it as? DrawItem.Rect)?.paint?.fill?.alpha }
        assertTrue(alphas.isNotEmpty(), "Expected flowchart edge-label backplate rect")
        assertTrue(
            alphas.all { abs(it - 0.8) < 0.05 },
            "Expected light-theme edge-label backplate alpha ~0.8 (not halved 0.4), got $alphas",
        )
    }

    @Test
    fun compatibilityMermaid12SegregatesMermaid13OnlyJsonFamily() {
        val jsonSource = "json\n{\"version\": 13.1}"
        val v13 = MermanDrawList.decode(Merman.drawListJson(jsonSource, defaultOptions))
        assertEquals("json", v13.family)

        val v12Error = assertFailsWith<MermanException> {
            Merman.parseJson(
                jsonSource,
                MermanDiagramConfig(compatibility = MermanCompatibility.Mermaid12)
                    .toSvgFallbackOptionsJson(),
            )
        }
        assertEquals(5, v12Error.code)
    }

    @Test
    fun parityAndRoughSvgFallbackRemainAvailableForNonCompactStyles() {
        val handDrawnSource = """
            ---
            config:
              look: handDrawn
            ---
            flowchart LR
              A[Sketch] --> B[Parity SVG]
        """.trimIndent()
        assertFailsWith<MermanException> {
            Merman.drawListJson(handDrawnSource, defaultOptions)
        }
        val handDrawnSvg = Merman.renderSvg(
            handDrawnSource,
            MermanDiagramConfig.Default.toSvgFallbackOptionsJson(),
        )
        assertContains(handDrawnSvg, "<svg")

        val gradientSankey = """
            ---
            config:
              sankey:
                linkColor: gradient
            ---
            sankey-beta
            Source,Target,5
        """.trimIndent()
        val sankeySvg = Merman.renderSvg(
            gradientSankey,
            MermanDiagramConfig.Default.toSvgFallbackOptionsJson(),
        )
        assertContains(sankeySvg, "<svg")
    }

    @Test
    fun optInShoalLayoutWorksForEventModelingAndMindmap() {
        val shoalConfig = MermanDiagramConfig(layout = MermanLayout.Shoal).toDrawListOptionsJson()
        val eventModeling = MermanDrawList.decode(
            Merman.drawListJson(
                "eventmodeling\n  tf 01 ui Screen\n  tf 02 cmd Act\n  tf 03 evt Done",
                shoalConfig,
            ),
        )
        assertEquals("eventmodeling", eventModeling.family)

        val mindmap = MermanDrawList.decode(
            Merman.drawListJson(
                "mindmap\n  root((Merman))\n    Shoal\n    TidyTree",
                shoalConfig,
            ),
        )
        assertEquals("mindmap", mindmap.family)
    }
}
