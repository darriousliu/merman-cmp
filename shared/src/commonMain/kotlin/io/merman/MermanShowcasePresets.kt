package io.merman

data class MermanShowcasePreset(
    val id: String,
    val family: String,
    val title: String,
    val source: String,
)

/**
 * Complete showcase covering all 20 diagram families supported natively by Merman DrawList v1
 * (`v0.12.3`).
 */
val MERMAN_V1_SHOWCASE_PRESETS: List<MermanShowcasePreset> = listOf(
    MermanShowcasePreset(
        id = "flowchart",
        family = "flowchart",
        title = "1. Flowchart (+ RaTeX Math)",
        source = """
            flowchart LR
                subgraph Pipeline["Merman CMP Pipeline"]
                    Source["Mermaid Source"] -->|Parse| Paint["PaintScene · ${'$'}${'$'}E = mc^2${'$'}${'$'}"]
                    Paint -->|"DrawList v1"| Canvas{"Compose Canvas"}
                end
                Canvas --> Android["Android JNI"]
                Canvas --> Apple["iOS C ABI"]
                Canvas --> Desktop["Desktop JNA"]
                Canvas --> Web["JS + WasmJS"]
                classDef core fill:#dbeafe,stroke:#2563eb,color:#1e3a8a,stroke-width:2px
                classDef target fill:#fef3c7,stroke:#d97706,color:#78350f
                class Paint,Canvas core
                class Android,Apple,Desktop,Web target
                click Canvas "https://github.com/Latias94/merman" "Merman DrawList v1"
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "sequence",
        family = "sequence",
        title = "2. Sequence (+ RaTeX Math)",
        source = """
            sequenceDiagram
                autonumber
                participant App as Compose UI
                participant Measurer as TextMeasurer
                participant Rust as Merman Rust
                App->>+Rust: drawListJson(source)
                Rust->>Measurer: Measure label widths
                Measurer-->>Rust: Exact font advances
                Note over Rust: Project ${'$'}${'$'}\sum_{i=1}^{n} x_i${'$'}${'$'} to paths
                Rust-->>-App: DrawList v1 JSON
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "class",
        family = "class",
        title = "3. Class Diagram",
        source = """
            classDiagram
                namespace DrawListV1 {
                    class MermanDrawList {
                        +Int schemaVersion
                        +String family
                        +DrawViewport viewport
                        +List~DrawGroup~ groups
                    }
                    class DrawGroup {
                        +String id
                        +DrawRole role
                        +List~DrawItem~ items
                    }
                }
                MermanDrawList *-- DrawGroup : owns
                note for MermanDrawList "Zero SVG DOM or WebView"
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "state",
        family = "state",
        title = "4. State Diagram",
        source = """
            stateDiagram-v2
                [*] --> Loading
                state Admission <<choice>>
                Loading --> Admission : drawListJson
                Admission --> Ready : Admitted (20 families)
                Admission --> Fallback : Unsupported family
                state Ready {
                    [*] --> Measure
                    Measure --> PaintCanvas
                }
                Ready --> [*]
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "er",
        family = "er",
        title = "5. ER Diagram",
        source = """
            erDiagram
                DRAW_LIST ||--|{ DRAW_GROUP : contains
                DRAW_GROUP ||--o{ DRAW_ITEM : paints
                DRAW_LIST {
                    int schemaVersion PK
                    string family
                }
                DRAW_GROUP {
                    string id PK
                    string role
                }
                DRAW_ITEM {
                    string kind
                }
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "kanban",
        family = "kanban",
        title = "6. Kanban Board",
        source = """
            kanban
              todo[Backlog]
                t1[Verify WasmJS bundle]@{ ticket: CMP-104, assigned: QA, priority: Low }
              doing[In Progress]
                t2[SVG2 Arc Bezier fitting]@{ ticket: CMP-102, assigned: Engine, priority: High }
              done[Completed]
                t3[C ABI v4 bindings]@{ ticket: CMP-101, assigned: Core }
                t4[20-family gallery]@{ ticket: CMP-103, assigned: UI }
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "packet",
        family = "packet",
        title = "7. Packet Diagram",
        source = """
            packet-beta
            title DrawList Frame Header (32-bit)
            0-3: "Version (v1)"
            4-7: "Flags"
            8-15: "Family ID"
            16-31: "Group Count"
            32-63: "Payload Byte Length"
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "quadrantChart",
        family = "quadrantChart",
        title = "8. Quadrant Chart",
        source = """
            quadrantChart
            title Rendering Strategy Tradeoffs
            x-axis High Latency --> Low Latency
            y-axis Partial Fidelity --> High Fidelity
            quadrant-1 Ideal Native Target
            quadrant-2 Heavy WebView
            quadrant-3 Basic Regex Parser
            quadrant-4 ASCII Terminal
            DrawList v1: [0.86, 0.88]
            WebView DOM: [0.22, 0.82]
            Server PNG: [0.35, 0.72]
            ASCII CLI: [0.80, 0.28]
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "xychart",
        family = "xychart",
        title = "9. XY Chart",
        source = """
            xychart-beta
            title "DrawList Family Coverage Growth"
            x-axis "Release" ["v0.11", "v0.12.0", "v0.12.1", "v0.12.3"]
            y-axis "Families" 0 --> 24
            bar [0, 5, 9, 20]
            line [0, 5, 9, 20]
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "pie",
        family = "pie",
        title = "10. Pie Chart",
        source = """
            pie showData
                title Merman v0.12.3 Diagram Support
                "DrawList v1 Native" : 20
                "SVG Parity Fallback" : 14
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "radar",
        family = "radar",
        title = "11. Radar Chart",
        source = """
            radar-beta
                title Cross-Platform Engine Scorecard
                axis s["Speed"], m["Memory"], f["Fidelity"], p["Portability"], d["Zero-DOM"]
                curve dl["DrawList v1"]{94, 88, 90, 95, 100}
                curve wv["WebView"]{45, 38, 95, 55, 15}
                graticule polygon
                max 100
                min 0
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "railroad",
        family = "railroad",
        title = "12. Railroad Grammar",
        source = """
            railroad-beta
            title "DrawItem Wire Grammar"
            DrawItem = choice(terminal("rect"), terminal("circle"), sequence(terminal("path"), zeroOrMore(nonterminal("Command"))), nonterminal("TextRuns")) ;
            Command = choice(terminal("moveTo"), terminal("lineTo"), terminal("cubicTo"), terminal("arcTo")) ;
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "treeView",
        family = "treeView",
        title = "13. TreeView",
        source = """
            treeView-beta
                merman-cmp/
                    library/
                        commonMain/ :::highlight ## DrawList Canvas
                        androidMain/ ## JNI v2
                        iosMain/ ## cinterop C ABI v4
                        jvmMain/ ## JNA C ABI v4
                        webMain/ ## @mermanjs/web-render
                    shared/ ## Multiplatform Demo
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "treemap",
        family = "treemap",
        title = "14. Treemap",
        source = """
            ---
            title: Native Binary Footprint Share
            ---
            treemap-beta
            "Layout Engines"
                "ELK": 36
                "Dagre": 22
                "Shoal": 18
                "Cytoscape": 18
            "Rendering & Math"
                "PaintScene + SVG": 26
                "RaTeX Fonts": 18
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "gantt",
        family = "gantt",
        title = "15. Gantt Schedule",
        source = """
            gantt
                title CMP Integration Roadmap
                dateFormat YYYY-MM-DD
                section Native FFI
                    Submodule v0.12.3 :done, p1, 2026-12-01, 2d
                    ABI v4 + Web Render :done, p2, after p1, 2d
                section Compose UI
                    DrawList Canvas + Arcs :active, p3, after p2, 3d
                    20-Family Preview :crit, m1, after p3, 1d
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "timeline",
        family = "timeline",
        title = "16. Timeline",
        source = """
            timeline
                title Merman Rendering Evolution
                section Early Stage
                    SVG Only : Parity DOM output
                             : Private Scene fork
                section v0.12 Milestone
                    PaintScene IR : 5 Core families
                                  : 9 Extended charts
                    v0.12.3 Release : 20 Native families
                                    : Official web-render npm
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "gitGraph",
        family = "gitGraph",
        title = "17. GitGraph",
        source = """
            ---
            title: Release Branch Flow
            ---
            gitGraph
                commit id: "init" tag: "v0.8"
                branch drawlist-v1
                checkout drawlist-v1
                commit id: "abi-v4"
                commit id: "arc-bezier" type: HIGHLIGHT
                checkout main
                merge drawlist-v1 id: "release" tag: "v0.12.3"
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "agentflow",
        family = "agentflow",
        title = "18. Agentflow",
        source = """
            agentflow-beta LR
                flow Orchestrator[Diagram Agent]
                    In[Mermaid Prompt]@{shape: input}
                    Tool[Merman Engine]@{shape: tool}
                    In -->|parse + layout| Tool
                end
                connector Out[Compose Canvas]
                Tool -->|DrawList v1| Out
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "journey",
        family = "journey",
        title = "19. User Journey",
        source = """
            journey
                title Developer Integration Experience
                section Build Setup
                    Add Maven coordinate: 5: Android, iOS, Web
                    Official web-render npm: 5: Web
                section Runtime
                    Native Canvas (20 types): 5: Android, iOS, Desktop
                    Optional SVG fallback: 4: Host
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "c4",
        family = "c4",
        title = "20. C4 Context",
        source = """
            C4Context
                title Merman Compose Multiplatform Context
                Person(dev, "App Developer", "Embeds MermanDiagram in CMP UI")
                Enterprise_Boundary(cmp, "merman-cmp (:library)") {
                    System(canvas, "MermanDrawListCanvas", "Compose 2D vector & text painter")
                    SystemDb(rust, "Merman Rust Core", "JNI / C ABI v4 / WASM v12")
                }
                System_Ext(hostSvg, "Optional Host SVG View", "Fallback for non-v1 families")
                Rel(dev, canvas, "Mermaid source")
                BiRel(canvas, rust, "DrawList v1")
                Rel(rust, hostSvg, "renderSvg()")
        """.trimIndent(),
    ),
)
