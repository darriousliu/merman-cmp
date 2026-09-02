package io.merman.scene

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class MermanSceneTest {
    @Test
    fun decodesVersionedPathAndTextCommands() {
        val scene = MermanScene.decode(
            """
            {
              "version": 1,
              "viewport": {"minX": 0.0, "minY": 0.0, "width": 120.0, "height": 60.0},
              "resources": {"images": []},
              "commands": [
                {
                  "type": "drawPath",
                  "path": [
                    {"op": "moveTo", "point": {"x": 4.0, "y": 4.0}},
                    {"op": "lineTo", "point": {"x": 116.0, "y": 4.0}}
                  ],
                  "fillRule": "nonZero",
                  "paintOrder": "fillThenStroke"
                },
                {
                  "type": "drawText",
                  "lines": [{
                    "origin": {"x": 60.0, "y": 32.0},
                    "anchor": "middle",
                    "advance": 42.0,
                    "ascent": 12.0,
                    "descent": 3.0,
                    "runs": [{
                      "text": "Compose",
                      "fontSize": 16.0,
                      "fontWeight": 400,
                      "italic": false
                    }]
                  }],
                  "paintOrder": "fillThenStroke"
                }
              ]
            }
            """.trimIndent(),
        )

        assertEquals(MERMAN_SCENE_VERSION, scene.version)
        assertIs<SceneCommand.DrawPath>(scene.commands[0])
        val line = (scene.commands[1] as SceneCommand.DrawText).lines.single()
        assertEquals("Compose", line.runs.single().text)
        assertEquals(SceneTextBaseline.Alphabetic, line.baseline)
    }

    @Test
    fun decodesExplicitTextBaselines() {
        val scene = MermanScene.decode(
            """
            {
              "version": 1,
              "viewport": {"minX": 0.0, "minY": 0.0, "width": 10.0, "height": 10.0},
              "commands": [{
                "type": "drawText",
                "lines": [{
                  "origin": {"x": 5.0, "y": 5.0},
                  "anchor": "middle",
                  "baseline": "central",
                  "advance": 0.0,
                  "ascent": 8.0,
                  "descent": 2.0,
                  "runs": [{"text": "x", "fontSize": 10.0, "fontWeight": 400, "italic": false}]
                }],
                "paintOrder": "fillThenStroke"
              }]
            }
            """.trimIndent(),
        )

        val line = (scene.commands.single() as SceneCommand.DrawText).lines.single()
        assertEquals(SceneTextBaseline.Central, line.baseline)
    }

    @Test
    fun rejectsUnsupportedProtocolVersions() {
        assertFailsWith<MermanSceneException> {
            MermanScene.decode(
                """{"version":2,"viewport":{"minX":0,"minY":0,"width":1,"height":1}}""",
            )
        }
    }

    @Test
    fun rejectsImagesWithoutResources() {
        assertFailsWith<MermanSceneException> {
            MermanScene.decode(
                """
                {
                  "version": 1,
                  "viewport": {"minX": 0, "minY": 0, "width": 1, "height": 1},
                  "commands": [{
                    "type": "drawImage",
                    "resourceId": "missing",
                    "destination": {"x": 0, "y": 0, "width": 1, "height": 1},
                    "opacity": 1.0
                  }]
                }
                """.trimIndent(),
            )
        }
    }

    @Test
    fun enclosingElementsPropagateGroupMetadataToChildren() {
        val scene = MermanScene.decode(
            """
            {
              "version": 1,
              "viewport": {"minX": 0, "minY": 0, "width": 10, "height": 10},
              "commands": [
                {"type": "drawPath", "path": [{"op": "moveTo", "point": {"x": 0, "y": 0}}], "fillRule": "nonZero", "paintOrder": "fillThenStroke"},
                {"type": "pushGroup", "blendMode": "sourceOver", "element": {"id": "merman-flowchart-A-0", "role": "node", "tooltip": "tip", "link": "https://example.com"}},
                {"type": "drawPath", "path": [{"op": "moveTo", "point": {"x": 1, "y": 1}}], "fillRule": "nonZero", "paintOrder": "fillThenStroke"},
                {"type": "pushGroup", "blendMode": "sourceOver"},
                {"type": "drawPath", "path": [{"op": "moveTo", "point": {"x": 2, "y": 2}}], "fillRule": "nonZero", "paintOrder": "fillThenStroke"},
                {"type": "popGroup"},
                {"type": "popGroup"},
                {"type": "drawPath", "path": [{"op": "moveTo", "point": {"x": 3, "y": 3}}], "fillRule": "nonZero", "paintOrder": "fillThenStroke", "element": {"id": "own"}}
              ]
            }
            """.trimIndent(),
        )

        val elements = scene.enclosingElements()
        assertEquals(scene.commands.size, elements.size)
        assertNull(elements[0])
        assertEquals("merman-flowchart-A-0", elements[1]?.id)
        assertEquals("node", elements[2]?.role)
        assertEquals("https://example.com", elements[4]?.link)
        assertEquals("merman-flowchart-A-0", elements[5]?.id)
        assertNull(elements[6])
        assertEquals("own", elements[7]?.id)
    }
}
