package io.merman

import io.merman.scene.MermanScene
import io.merman.scene.SceneColor
import io.merman.scene.SceneCommand
import io.merman.scene.ScenePaint
import io.merman.scene.enclosingElements
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MermanIosIntegrationTest {
    @Test
    fun nativeAbiRendersDirectScene() {
        val json = Merman.renderSceneJson(
            """
            flowchart LR
                Compose --> Merman
                Merman --> iOS
                classDef engine fill:#dbeafe,stroke:#2563eb,color:#1e3a8a,stroke-width:2px
                class Merman engine
            """.trimIndent(),
        )
        val scene = MermanScene.decode(json)

        val elements = scene.enclosingElements()
        val mermanNode = scene.commands.withIndex().first { (index, command) ->
            val element = elements[index]
            command is SceneCommand.DrawPath &&
                element?.role == "node" &&
                element.id.contains("flowchart-Merman-")
        }.value as SceneCommand.DrawPath
        assertEquals(
            ScenePaint.Solid(SceneColor(0xdb, 0xea, 0xfe, 0xff)),
            mermanNode.fill,
        )
        assertEquals(
            ScenePaint.Solid(SceneColor(0x25, 0x63, 0xeb, 0xff)),
            mermanNode.stroke?.paint,
        )
        assertEquals(2.0, mermanNode.stroke?.width)

        val mermanLabel = scene.commands.filterIsInstance<SceneCommand.DrawText>()
            .flatMap { it.lines }
            .flatMap { it.runs }
            .first { it.text == "Merman" }
        assertEquals(ScenePaint.Solid(SceneColor(0x1e, 0x3a, 0x8a, 0xff)), mermanLabel.fill)

        assertTrue(scene.commands.any { it is SceneCommand.DrawPath })
        assertTrue(scene.commands.any { it is SceneCommand.DrawText })
        assertFalse(json.contains("<svg"))
        assertFalse(json.contains("foreignObject"))
        val catalog = Merman.runtimeCatalogJson()
        assertTrue(catalog.contains("\"scene\""))
        assertTrue(catalog.contains("\"svg\""))
    }
}
