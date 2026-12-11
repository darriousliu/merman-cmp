package io.merman.compose

import io.merman.MERMAN_BINDING_OPTIONS_SCHEMA_VERSION
import io.merman.internal.mergeMermanOptionsJson
import io.merman.internal.parseMermanJsonObjectOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Layout engine selection for diagram families that support pluggable graph layout backends. */
enum class MermanLayout(val wireName: String?) {
    /** Uses Mermaid's classic default layout (`dagre` for flowcharts, class, state, and ER). */
    Auto(null),
    Dagre("dagre"),
    Shoal("shoal"),
    Elk("elk"),
    Cytoscape("cytoscape"),
}

/**
 * High-level rendering configuration for [MermanDiagram].
 *
 * By default ([applyCompactDefaults] = `true`), [MermanDiagram] preserves Mermaid's classic `dagre`
 * layout while injecting DrawList v1 admission-safe `site_config` defaults (`look: "classic"`,
 * `htmlLabels: false`, `flowchart.curve: "linear"`, `agentflow.look: "classic"`,
 * `elk.lineHops: false`) and `draw_list.expand_markers: true`, so standard Mermaid snippets render
 * out of the box without manual YAML frontmatter. User-authored frontmatter in the diagram source
 * or explicit fields in [rawOptionsJson] still take precedence over `site_config`.
 */
data class MermanDiagramConfig(
    val theme: String? = null,
    val layout: MermanLayout = MermanLayout.Auto,
    val background: String? = null,
    val applyCompactDefaults: Boolean = true,
    val expandMarkers: Boolean = true,
    val rawOptionsJson: String? = null,
) {
    /** Builds the Options JSON v4 payload passed to `draw-list-json` for [source]. */
    fun toDrawListOptionsJson(source: String? = null): String? {
        val entries = LinkedHashMap<String, JsonElement>()
        entries["version"] = JsonPrimitive(MERMAN_BINDING_OPTIONS_SCHEMA_VERSION)

        if (applyCompactDefaults) {
            entries["site_config"] = JsonObject(
                mapOf(
                    "layout" to JsonPrimitive(layout.wireName ?: "dagre"),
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

        layout.wireName?.let { backend ->
            entries["layout"] = JsonObject(
                mapOf("backend" to JsonPrimitive(backend)),
            )
        }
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
     * compact-only `site_config` restrictions so Parity SVG succeeds on all 34 diagram families).
     */
    fun toSvgFallbackOptionsJson(): String? {
        val entries = LinkedHashMap<String, JsonElement>()
        entries["version"] = JsonPrimitive(MERMAN_BINDING_OPTIONS_SCHEMA_VERSION)
        layout.wireName?.let { backend ->
            entries["layout"] = JsonObject(mapOf("backend" to JsonPrimitive(backend)))
        }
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

    companion object {
        val Default = MermanDiagramConfig()
    }
}
