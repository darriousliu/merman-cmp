package io.merman.drawlist

import androidx.compose.ui.geometry.Offset
import io.merman.compose.MermanCompatibility
import io.merman.compose.MermanDiagramConfig
import io.merman.compose.MermanLayout
import io.merman.compose.composeMatrix
import io.merman.compose.emitSvgArcCubics
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MermanDrawListTest {
    @Test
    fun decodesAllPrimitiveAndMarkerForms() {
        val json = """
            {
              "schemaVersion": 1,
              "family": "flowchart",
              "viewport": {
                "viewBox": { "x": 0, "y": 0, "width": 240, "height": 120 },
                "width": 240,
                "height": 120,
                "canvas": { "red": 255, "green": 255, "blue": 255, "alpha": 1.0 }
              },
              "metadata": { "title": "Sample", "description": "Desc" },
              "markers": [
                {
                  "viewBox": { "x": 0, "y": 0, "width": 10, "height": 10 },
                  "reference": [9, 5],
                  "width": 8,
                  "height": 8,
                  "units": "userSpaceOnUse",
                  "orient": "auto-start-reverse",
                  "roundStroke": false,
                  "commands": [
                    { "op": "moveTo", "end": [0, 0] },
                    { "op": "lineTo", "end": [10, 5] },
                    { "op": "close" }
                  ],
                  "paint": { "fill": { "red": 37, "green": 99, "blue": 235, "alpha": 1.0 }, "stroke": null }
                },
                {
                  "viewBox": null,
                  "reference": [0, 0],
                  "width": 6,
                  "height": 6,
                  "units": "strokeWidth",
                  "orient": { "angle": 45.0 },
                  "roundStroke": true,
                  "commands": [{ "op": "moveTo", "end": [0, 0] }, { "op": "lineTo", "end": [6, 6] }],
                  "paint": {
                    "fill": null,
                    "stroke": {
                      "color": { "red": 0, "green": 0, "blue": 0, "alpha": 0.5 },
                      "width": 1.5,
                      "dash": [4, 2],
                      "lineCap": "round",
                      "lineJoin": "bevel"
                    }
                  }
                }
              ],
              "groups": [
                {
                  "id": "node-A",
                  "role": "node",
                  "effects": {
                    "transform": { "columns": [[1.0, 0.0], [0.0, 1.0]], "translation": [12.0, 24.0] },
                    "opacity": 0.85,
                    "clip": { "x": 0, "y": 0, "width": 100, "height": 50 }
                  },
                  "interaction": { "href": "https://example.com", "target": "_blank", "tooltip": "Node A" },
                  "items": [
                    {
                      "kind": "rect",
                      "bounds": { "x": 0, "y": 0, "width": 80, "height": 40 },
                      "radius": 6,
                      "paint": { "fill": { "red": 219, "green": 234, "blue": 254, "alpha": 1.0 }, "stroke": null }
                    },
                    {
                      "kind": "circle",
                      "center": [40, 20],
                      "radius": 10,
                      "paint": { "fill": { "red": 37, "green": 99, "blue": 235, "alpha": 0.5 }, "stroke": null }
                    },
                    {
                      "kind": "ellipse",
                      "center": [40, 20],
                      "radii": [12, 8],
                      "paint": { "fill": null, "stroke": { "color": { "red": 0, "green": 0, "blue": 0, "alpha": 1.0 }, "width": 1 } }
                    },
                    {
                      "kind": "polygon",
                      "points": [[0, 0], [10, 0], [5, 10]],
                      "paint": { "fill": { "red": 100, "green": 100, "blue": 100, "alpha": 1.0 }, "stroke": null }
                    },
                    {
                      "kind": "text",
                      "text": "Hello",
                      "position": [40, 20],
                      "dy": 0,
                      "anchor": "middle",
                      "baseline": "central",
                      "style": {
                        "families": [
                          { "kind": "named", "name": "Inter" },
                          { "kind": "generic", "name": "sans-serif" }
                        ],
                        "size": 14,
                        "weight": 600,
                        "style": "normal",
                        "fill": { "red": 30, "green": 58, "blue": 138, "alpha": 1.0 }
                      },
                      "reservedBounds": { "x": 10, "y": 10, "width": 60, "height": 20 }
                    },
                    {
                      "kind": "textRuns",
                      "runs": [{ "text": "Run1", "position": [10, 30], "dy": 2 }],
                      "anchor": "start",
                      "baseline": "alphabetic",
                      "style": {
                        "families": [{ "kind": "generic", "name": "monospace" }],
                        "size": 12,
                        "weight": null,
                        "style": "italic",
                        "fill": { "red": 0, "green": 0, "blue": 0, "alpha": 1.0 }
                      },
                      "textLength": 36.0,
                      "reservedBounds": null
                    }
                  ]
                },
                {
                  "id": "edge-0",
                  "role": "edge",
                  "effects": null,
                  "interaction": null,
                  "items": [
                    {
                      "kind": "windowedPath",
                      "path": {
                        "commands": [
                          { "op": "moveTo", "end": [80, 20] },
                          { "op": "arcTo", "radii": [20, 20], "xAxisRotationDeg": 0, "largeArc": false, "clockwise": true, "end": [120, 20] }
                        ],
                        "paint": {
                          "fill": null,
                          "stroke": { "color": { "red": 15, "green": 23, "blue": 42, "alpha": 1.0 }, "width": 2 }
                        },
                        "startMarker": null,
                        "endMarker": 0
                      },
                      "window": {
                        "frame": { "min": [0, 0], "max": [240, 120] },
                        "cutouts": [{ "min": [95, 15], "max": [105, 25] }],
                        "separateMarkers": true,
                        "circleCutouts": [{ "center": [85, 20], "radius": 4 }]
                      }
                    }
                  ]
                }
              ],
              "edgeLayers": {
                "clips": [{ "bounds": { "x": 90, "y": 0, "width": 40, "height": 40 }, "radius": 4 }],
                "paths": [
                  [{ "clip": 0, "color": { "red": 255, "green": 255, "blue": 255, "alpha": 1.0 }, "startMarker": null, "endMarker": null }]
                ]
              }
            }
        """.trimIndent()

        val drawList = MermanDrawList.decode(json)
        assertEquals(1, drawList.schemaVersion)
        assertEquals("flowchart", drawList.family)
        assertEquals(2, drawList.markers.size)
        assertIs<DrawMarkerOrient.AutoStartReverse>(drawList.markers[0].orient)
        assertEquals(DrawMarkerOrient.Angle(45.0), drawList.markers[1].orient)
        assertEquals(2, drawList.groups.size)
        assertEquals(6, drawList.groups[0].items.size)
        assertIs<DrawItem.WindowedPath>(drawList.groups[1].items[0])
        assertEquals(1, drawList.edgeLayers.paths.size)
    }

    @Test
    fun rejectsUnsupportedSchemaVersion() {
        assertFailsWith<MermanDrawListException> {
            MermanDrawList.decode("""{"schemaVersion":2,"family":"flowchart"}""")
        }
    }

    @Test
    fun rejectsMalformedDrawListBinaryPayloads() {
        assertFailsWith<MermanDrawListException> {
            MermanDrawList.decodeBinary(ByteArray(0))
        }
        assertFailsWith<MermanDrawListException> {
            MermanDrawList.decodeBinary(ByteArray(256))
        }
        val badHeader = ByteArray(256)
        badHeader[0] = 'M'.code.toByte()
        badHeader[1] = 'D'.code.toByte()
        badHeader[2] = 'L'.code.toByte()
        badHeader[3] = 'B'.code.toByte()
        assertFailsWith<MermanDrawListException> {
            MermanDrawList.decodeBinary(badHeader)
        }
    }

    @Test
    fun composeMatrixMatchesColumnBasisTransform() {
        val transform = DrawGroupTransform(
            colX = DrawPoint(0.8, 0.6),
            colY = DrawPoint(-0.5, 0.9),
            translation = DrawPoint(30.0, -12.0),
        )
        val expected = transform.map(DrawPoint(15.0, 25.0))
        val mapped = transform.composeMatrix().map(Offset(15f, 25f))
        assertTrue(abs(mapped.x - expected.x.toFloat()) < 1e-4f)
        assertTrue(abs(mapped.y - expected.y.toFloat()) < 1e-4f)
    }

    @Test
    fun svgArcToProducesBoundedCubicSegments() {
        data class Cubic(
            val x0: Double,
            val y0: Double,
            val c1x: Double,
            val c1y: Double,
            val c2x: Double,
            val c2y: Double,
            val x3: Double,
            val y3: Double,
        )

        val cubics = mutableListOf<Cubic>()
        var curX = 100.0
        var curY = 50.0
        emitSvgArcCubics(
            x1 = curX,
            y1 = curY,
            rawRx = 50.0,
            rawRy = 50.0,
            xAxisRotationDeg = 0.0,
            largeArc = true,
            clockwise = true,
            x2 = 50.0,
            y2 = 0.0,
            onLineTo = { lx, ly ->
                error("Unexpected degenerate lineTo($lx, $ly)")
            },
            onCubicTo = { c1x, c1y, c2x, c2y, endX, endY ->
                cubics += Cubic(curX, curY, c1x, c1y, c2x, c2y, endX, endY)
                curX = endX
                curY = endY
            },
        )

        assertEquals(3, cubics.size)
        assertEquals(50.0, cubics.last().x3, 1e-6)
        assertEquals(0.0, cubics.last().y3, 1e-6)

        var minX = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        for (c in cubics) {
            for (step in 0..50) {
                val t = step / 50.0
                val u = 1.0 - t
                val bx = u * u * u * c.x0 +
                    3.0 * u * u * t * c.c1x +
                    3.0 * u * t * t * c.c2x +
                    t * t * t * c.x3
                val by = u * u * u * c.y0 +
                    3.0 * u * u * t * c.c1y +
                    3.0 * u * t * t * c.c2y +
                    t * t * t * c.y3
                if (bx < minX) minX = bx
                if (by > maxY) maxY = by
                val radiusError = abs(hypot(bx - 50.0, by - 50.0) - 50.0)
                assertTrue(radiusError < 0.05, "Expected point on r=50 circle, error=$radiusError")
            }
        }
        assertTrue(minX <= 0.1 && minX >= -0.1, "Expected arc left ~0, got $minX")
        assertTrue(maxY >= 99.9 && maxY <= 100.1, "Expected arc bottom ~100, got $maxY")
    }

    @Test
    fun diagramConfigUsesMixedFamilyDefaultsAndSupportsV013Options() {
        val defaultJson = MermanDiagramConfig.Default.toDrawListOptionsJson("flowchart LR\nA --> B")!!
        assertContains(defaultJson, "\"version\":4")
        assertContains(defaultJson, "\"expand_markers\":true")
        assertContains(defaultJson, "\"curve\":\"linear\"")
        assertContains(defaultJson, "\"usecase\":")
        assertContains(defaultJson, "\"venn\":")
        assertContains(defaultJson, "\"sankey\":")
        assertFalse(defaultJson.contains("\"backend\""))
        assertFalse(defaultJson.contains("\"layout\":\"dagre\""))

        val elkConfig = MermanDiagramConfig(
            layout = MermanLayout.Elk,
            theme = "prism",
            preferShoal = false,
            compatibility = MermanCompatibility.Mermaid12,
        )
        val elkDrawJson = elkConfig.toDrawListOptionsJson("flowchart LR\nA --> B")!!
        assertContains(elkDrawJson, "\"compatibility\":\"mermaid-12\"")
        assertContains(elkDrawJson, "\"backend\":\"elk\"")
        assertContains(elkDrawJson, "\"prefer_shoal\":false")
        assertContains(elkDrawJson, "\"lineHops\":false")
        assertContains(elkDrawJson, "\"theme\":\"prism\"")

        val fallbackJson = elkConfig.toSvgFallbackOptionsJson()!!
        assertContains(fallbackJson, "\"compatibility\":\"mermaid-12\"")
        assertContains(fallbackJson, "\"backend\":\"elk\"")
        assertContains(fallbackJson, "\"prefer_shoal\":false")
        assertFalse(fallbackJson.contains("draw_list"))
    }
}
