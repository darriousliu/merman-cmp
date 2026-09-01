package io.merman.scene

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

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
        assertEquals(
            "Compose",
            (scene.commands[1] as SceneCommand.DrawText).lines.single().runs.single().text,
        )
    }

    @Test
    fun rejectsUnsupportedProtocolVersions() {
        assertFailsWith<MermanSceneException> {
            MermanScene.decode(
                """{"version":2,"viewport":{"minX":0,"minY":0,"width":1,"height":1}}""",
            )
        }
    }
}
