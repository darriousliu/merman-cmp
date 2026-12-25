package io.merman.compose

import io.merman.MERMAN_BINDING_OPTIONS_SCHEMA_VERSION
import io.merman.internal.mergeMermanOptionsJson
import io.merman.internal.parseMermanJsonObjectOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Layout engine selection for diagram families that support pluggable graph layout backends. */
enum class MermanLayout(val wireName: String?) {
    /**
     * Uses Merman's family-aware default layout (preferring Shoal for supported graph families
     * under Mermaid 13, `tidy-tree` for Mindmap, and native layouts for non-graph families).
     */
    Auto(null),
    Dagre("dagre"),
    Shoal("shoal"),
    Elk("elk"),
    Cytoscape("cytoscape"),
}

/** Input compatibility policy forwarded to Options JSON v4 (`compatibility`). */
enum class MermanCompatibility(val wireName: String) {
    /** Mermaid 13.0.0 input semantics with implicit Shoal preference on supported families. */
    Mermaid13("mermaid-13"),
    /** Mermaid 12.4.1 replay semantics with implicit Shoal disabled unless opted in. */
    Mermaid12("mermaid-12"),
}

/**
 * High-level rendering configuration for [MermanDiagram].
 *
 * By default ([applyCompactDefaults] = `true`), [MermanDiagram] omits an explicit root
 * `site_config.layout` so mixed-family documents use Merman's family-aware defaults (preferring
 * Shoal on supported graph families under Mermaid 13 without rejecting non-graph families such as
 * `pie`, `kanban`, `mindmap`, or `json`), while injecting DrawList v1 admission-safe `site_config`
 * defaults (`look: "classic"`, `htmlLabels: false`, `flowchart.curve: "linear"`,
 * `agentflow.look: "classic"`, `usecase.look: "classic"`, `venn.look: "classic"`,
 * `sankey.linkColor: "source"`, `treeView.showIcons: false`, `elk.lineHops: false`) and
 * `draw_list.expand_markers: true`.
 * User-authored frontmatter in the diagram source or explicit fields in [rawOptionsJson] still
 * take precedence over `site_config`.
 */
data class MermanDiagramConfig(
    val theme: String? = null,
    val layout: MermanLayout = MermanLayout.Auto,
    val background: String? = null,
    val applyCompactDefaults: Boolean = true,
    val expandMarkers: Boolean = true,
    val rawOptionsJson: String? = null,
    val preferShoal: Boolean? = null,
    val compatibility: MermanCompatibility? = null,
) {
    /** Builds the Options JSON v4 payload passed to `draw-list-json` for [source]. */
    fun toDrawListOptionsJson(source: String? = null): String? {
        val entries = LinkedHashMap<String, JsonElement>()
        entries["version"] = JsonPrimitive(MERMAN_BINDING_OPTIONS_SCHEMA_VERSION)
        compatibility?.let { entries["compatibility"] = JsonPrimitive(it.wireName) }

        if (applyCompactDefaults) {
            entries["site_config"] = JsonObject(
                mapOf(
                    "look" to JsonPrimitive("classic"),
                    "theme" to JsonPrimitive("default"),
                    "htmlLabels" to JsonPrimitive(false),
                    "flowchart" to JsonObject(
                        mapOf(
                            "htmlLabels" to JsonPrimitive(false),
                            "curve" to JsonPrimitive("linear"),
                        ),
                    ),
                    "class" to JsonObject(mapOf("htmlLabels" to JsonPrimitive(false))),
                    "state" to JsonObject(mapOf("htmlLabels" to JsonPrimitive(false))),
                    "agentflow" to JsonObject(
                        mapOf(
                            "look" to JsonPrimitive("classic"),
                            "theme" to JsonPrimitive("default"),
                        ),
                    ),
                    "usecase" to JsonObject(
                        mapOf(
                            "look" to JsonPrimitive("classic"),
                            "theme" to JsonPrimitive("default"),
                        ),
                    ),
                    "venn" to JsonObject(
                        mapOf(
                            "look" to JsonPrimitive("classic"),
                            "theme" to JsonPrimitive("default"),
                        ),
                    ),
                    "sankey" to JsonObject(mapOf("linkColor" to JsonPrimitive("source"))),
                    "treeView" to JsonObject(mapOf("showIcons" to JsonPrimitive(false))),
                    "elk" to JsonObject(mapOf("lineHops" to JsonPrimitive(false))),
                ),
            )
        }

        if (expandMarkers) {
            entries["draw_list"] = JsonObject(
                mapOf("expand_markers" to JsonPrimitive(true)),
            )
        }

        buildLayoutOptionsObject()?.let { entries["layout"] = it }
        theme?.let { entries["theme"] = JsonPrimitive(it) }
        background?.let { entries["background"] = JsonPrimitive(it) }

        val baseJson = if (entries.size == 1 && rawOptionsJson == null) {
            null
        } else {
            JsonObject(entries).toString()
        }
        return mergeMermanOptionsJson(baseJson, rawOptionsJson)
    }

    /**
     * Builds an Options JSON v4 payload suitable for `renderSvg` fallback (omitting `draw_list` and
     * compact-only `site_config` restrictions so Parity SVG succeeds across all 35 diagram families,
     * including explicit `handDrawn` looks, HTML labels, and gradient Sankey links).
     */
    fun toSvgFallbackOptionsJson(): String? {
        val entries = LinkedHashMap<String, JsonElement>()
        entries["version"] = JsonPrimitive(MERMAN_BINDING_OPTIONS_SCHEMA_VERSION)
        compatibility?.let { entries["compatibility"] = JsonPrimitive(it.wireName) }
        buildLayoutOptionsObject()?.let { entries["layout"] = it }
        theme?.let { entries["theme"] = JsonPrimitive(it) }
        background?.let { entries["background"] = JsonPrimitive(it) }

        val sanitizedRaw = rawOptionsJson?.let { raw ->
            val parsed = parseMermanJsonObjectOrNull(raw)
            if (parsed != null && "draw_list" in parsed) {
                JsonObject(parsed.filterKeys { it != "draw_list" }).toString()
            } else {
                raw
            }
        }
        val baseJson = if (entries.size == 1 && sanitizedRaw == null) {
            null
        } else {
            JsonObject(entries).toString()
        }
        return mergeMermanOptionsJson(baseJson, sanitizedRaw)
    }

    private fun buildLayoutOptionsObject(): JsonObject? {
        val layoutEntries = LinkedHashMap<String, JsonElement>()
        layout.wireName?.let { layoutEntries["backend"] = JsonPrimitive(it) }
        preferShoal?.let { layoutEntries["prefer_shoal"] = JsonPrimitive(it) }
        return layoutEntries.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    companion object {
        val Default = MermanDiagramConfig()
    }
}
