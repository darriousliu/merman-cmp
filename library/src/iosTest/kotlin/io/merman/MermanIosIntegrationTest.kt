package io.merman

import io.merman.scene.MermanScene
import io.merman.scene.SceneColor
import io.merman.scene.SceneCommand
import io.merman.scene.ScenePaint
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

        val mermanNode = scene.commands.filterIsInstance<SceneCommand.DrawPath>()
            .first { it.element?.id == "Merman" && it.element.role == "node" }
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
            .first { it.element?.id == "Merman" && it.element.role == "node-label" }
        assertEquals(
            ScenePaint.Solid(SceneColor(0x1e, 0x3a, 0x8a, 0xff)),
            mermanLabel.lines.first().runs.first().fill,
        )

        assertTrue(scene.commands.any { it is SceneCommand.DrawPath })
        assertTrue(scene.commands.any { it is SceneCommand.DrawText })
        assertFalse(json.contains("<svg"))
        assertTrue(Merman.runtimeCatalogJson().contains("\"scene\""))
    }
}
