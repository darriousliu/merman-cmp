package io.merman

data class MermanShowcasePreset(
    val id: String,
    val family: String,
    val title: String,
    val source: String,
)

/**
 * Complete showcase covering all 35 diagram families supported natively by Merman DrawList v1
 * (`v0.14.0`), plus dedicated presets for v0.13 syntax (`yaml`, `c4-beta`) and v0.14 highlights
 * (Shoal `step` curves, deferred State pseudostates, and Mindmap bilateral Shoal layout).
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
                Admission --> Ready : Admitted (35 families)
                Admission --> Fallback : Non-compact style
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
                t4[35-family gallery]@{ ticket: CMP-105, assigned: UI }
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
            x-axis "Release" ["v0.11", "v0.12.0", "v0.12.3", "v0.13.1"]
            y-axis "Families" 0 --> 36
            bar [0, 5, 20, 35]
            line [0, 5, 20, 35]
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "pie",
        family = "pie",
        title = "10. Pie Chart",
        source = """
            pie showData
                title Merman v0.13.1 DrawList Coverage
                "Core & Graph Families" : 11
                "Charts & Planning" : 10
                "Structured & v0.13 New" : 14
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
                    Submodule v0.13.1 :done, p1, 2026-12-01, 2d
                    ABI v4 + Web Render :done, p2, after p1, 2d
                section Compose UI
                    DrawList Canvas + Arcs :active, p3, after p2, 3d
                    35-Family Preview :crit, m1, after p3, 1d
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
                    v0.12.3 Release : 20 Native families
                                    : Official web-render npm
                section v0.13 Milestone
                    v0.13.1 Release : All 35 DrawList families
                                    : Mermaid 13 + Shoal default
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
                commit id: "init" tag: "v0.12"
                branch drawlist-35
                checkout drawlist-35
                commit id: "json-yaml"
                commit id: "shoal-default" type: HIGHLIGHT
                checkout main
                merge drawlist-35 id: "release" tag: "v0.13.1"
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
                    Native Canvas (35 types): 5: Android, iOS, Desktop
                    Optional SVG fallback: 5: Host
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
                System_Ext(hostSvg, "Optional Host SVG View", "Fallback for handDrawn or rich HTML")
                Rel(dev, canvas, "Mermaid source")
                BiRel(canvas, rust, "DrawList v1")
                Rel(rust, hostSvg, "renderSvg()")
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "architecture",
        family = "architecture",
        title = "21. Architecture (v0.13)",
        source = """
            architecture-beta
                service ui(server)[Compose Canvas]
                service core(server)[Merman Rust]
                service cache(database)[Layout Cache]
                ui:R --> L:core
                core:R --> L:cache
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "block",
        family = "block",
        title = "22. Block Diagram (v0.13)",
        source = """
            block-beta
                columns 3
                Parser["Mermaid 13 Parser"] Layout["Shoal / Legacy Layout"] Scene["PaintScene IR"]
                space DrawList["DrawList v1 JSON"] Canvas["Compose Canvas"]
                Parser --> Layout
                Layout --> Scene
                Scene --> DrawList
                DrawList --> Canvas
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "mindmap",
        family = "mindmap",
        title = "23. Mindmap (v0.13)",
        source = """
            mindmap
              root((Merman 0.13.1))
                DrawList v1
                  All 35 Families
                  Zero WebView
                Layout Engines
                  Shoal Default
                  Tidy-Tree Mindmap
                  Dagre and ELK
                Targets
                  Android and iOS
                  JVM and Web
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "swimlane",
        family = "swimlane",
        title = "24. Swimlane (v0.13)",
        source = """
            swimlane-beta LR
                subgraph Host["Compose Host"]
                    Req["Pass Mermaid source"]
                    Paint["Paint DrawList Canvas"]
                end
                subgraph Engine["Merman Core"]
                    Measure["Host TextMeasurer"]
                    Emit["Emit DrawList v1"]
                end
                Req --> Measure
                Measure --> Emit
                Emit --> Paint
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "requirement",
        family = "requirement",
        title = "25. Requirement (v0.13)",
        source = """
            requirementDiagram
                requirement drawlist_coverage {
                    id: 13
                    text: Render all 35 families natively via DrawList v1
                    risk: low
                    verifymethod: test
                }
                element canvas_renderer {
                    type: component
                    docref: MermanDrawListCanvas
                }
                canvas_renderer - satisfies -> drawlist_coverage
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "usecase",
        family = "usecase",
        title = "26. Use Case (v0.13)",
        source = """
            usecase-beta
                actor Dev("Developer")
                actor User("End User")
                UC1("Render DrawList Canvas")
                UC2("Switch Layout and Theme")
                UC3("Inspect Click Events")
                Dev --> UC1
                Dev --> UC2
                User --> UC3
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "json",
        family = "json",
        title = "27. JSON Tree (v0.13 New)",
        source = """
            json
            {
              "library": "merman-cmp",
              "version": "0.13.1",
              "drawListSchema": 1,
              "families": 35,
              "accent": "#2563eb",
              "targets": ["Android", "iOS", "JVM", "JS", "WasmJS"]
            }
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "info",
        family = "info",
        title = "28. Info Banner (v0.13)",
        source = """
            info
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "cynefin",
        family = "cynefin",
        title = "29. Cynefin (v0.13)",
        source = """
            cynefin-beta
                clear
                    "Standard Flowcharts"
                complicated
                    "Multi-Platform ABI"
                complex
                    "Mixed-Family Layout"
                chaotic
                    "Unparsed User Input"
                clear --> complicated : "Scale"
                complex --> complicated : "Stabilize"
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "eventmodeling",
        family = "eventmodeling",
        title = "30. EventModeling (v0.13)",
        source = """
            ---
            config:
              layout: shoal
            ---
            eventmodeling
                tf 01 ui SourceEditor
                tf 02 cmd RenderDiagram
                tf 03 evt DrawListEmitted
                tf 04 rmo CanvasFrame
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "ishikawa",
        family = "ishikawa",
        title = "31. Ishikawa (v0.13)",
        source = """
            ishikawa-beta
                Fast Native Rendering
                    Layout
                        Shoal Default
                        Host TextMeasurer
                    Graphics
                        DrawList v1 JSON
                        Compose Canvas
                    Packaging
                        JNI and C ABI v4
                        Web Render WASM
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "sankey",
        family = "sankey",
        title = "32. Sankey (v0.13)",
        source = """
            sankey-beta
            Mermaid Source,Parser,35
            Parser,Shoal Layout,11
            Parser,Native Layouts,24
            Shoal Layout,DrawList v1,11
            Native Layouts,DrawList v1,24
            DrawList v1,Compose Canvas,35
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "wardley",
        family = "wardley",
        title = "33. Wardley Map (v0.13)",
        source = """
            wardley-beta
                title Merman-CMP Value Chain
                anchor Developer [0.95, 0.72]
                component Compose UI [0.80, 0.78]
                component DrawList Canvas [0.62, 0.58]
                component Shoal Layout [0.42, 0.44]
                component Rust Core [0.22, 0.84]
                Developer -> Compose UI
                Compose UI -> DrawList Canvas
                DrawList Canvas -> Shoal Layout
                Shoal Layout -> Rust Core
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "venn",
        family = "venn",
        title = "34. Venn Diagram (v0.13)",
        source = """
            venn-beta
                set A["Native (Android/iOS/JVM)"]:24
                set B["Web (JS/WasmJS)"]:18
                union A,B["DrawList v1"]:12
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "zenuml",
        family = "zenuml",
        title = "35. ZenUML (v0.13)",
        source = """
            zenuml
                title Merman Engine Call Flow
                Compose->Merman: drawListJson(source)
                Merman->TextMeasurer: measure(label)
                TextMeasurer-->Merman: metrics
                Merman-->Compose: DrawList v1
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "yaml",
        family = "json",
        title = "36. YAML Tree (v0.13 New)",
        source = """
            yaml
            release:
              name: merman-cmp
              version: 0.13.1
              compatibility: mermaid-13
              layout:
                prefer_shoal: true
                mindmap: tidy-tree
              drawList:
                schemaVersion: 1
                families: 35
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "c4-beta",
        family = "c4",
        title = "37. C4-Beta Syntax (v0.13 New)",
        source = """
            c4-beta context
                title Merman v0.14.0 c4-beta View
                person dev "CMP Developer" "Authors Mermaid diagrams"
                group cmp "merman-cmp" {
                    softwareSystem canvas "DrawList Canvas" "Compose 2D vector painter"
                    softwareSystem core "Merman v0.14.0" "DrawListBin v1 (MDLB) · 35 families" :::db
                }
                dev --> canvas : "Renders"
                canvas --> core : "drawListBinary"
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "v014-shoal-curves",
        family = "flowchart",
        title = "38. Shoal Step Curves (v0.14 New)",
        source = """
            ---
            config:
              look: classic
              htmlLabels: false
              flowchart:
                curve: step
            ---
            flowchart LR
                Source["Mermaid Source"] --> Parse["Parse + Shoal"]
                Parse --> Bin["DrawListBin v1 (MDLB)"]
                Parse --> Json["DrawList JSON v1"]
                Bin --> Canvas["Compose Canvas"]
                Json --> Canvas
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "v014-state-pseudostates",
        family = "state",
        title = "39. Deferred Pseudostates (v0.14 Fix)",
        source = """
            stateDiagram-v2
                [*] --> Decision
                Decision --> Split : DrawListBin v1
                Decision --> Fallback : Parity SVG
                Split --> Native
                Split --> Web
                Native --> Merge
                Web --> Merge
                Merge --> [*]
                state Decision <<choice>>
                state Split <<fork>>
                state Merge <<join>>
        """.trimIndent(),
    ),
    MermanShowcasePreset(
        id = "v014-mindmap-bilateral",
        family = "mindmap",
        title = "40. Mindmap Bilateral Shoal (v0.14 New)",
        source = """
            ---
            config:
              layout: shoal
              htmlLabels: false
            ---
            mindmap
              root((Merman 0.14.0))
                DrawListBin v1
                  MDLB Codec
                  Zero-JSON Canvas
                Shoal Polish
                  12 Mermaid Curves
                  Bilateral Mindmap
                Security
                  Skrifa RaTeX
                  XML 1.0 Strict
                Targets
                  Android and iOS
                  JVM and Web
        """.trimIndent(),
    ),
)
