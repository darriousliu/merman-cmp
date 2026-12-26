package io.merman

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.merman.compose.MermanDiagramConfig
import io.merman.compose.MermanDrawListCanvas
import io.merman.compose.rememberMermanTextMeasurer
import io.merman.drawlist.MermanDrawList
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.roundToInt

fun main(args: Array<String>): Unit = runBlocking {
    val outDir = File(args.firstOrNull() ?: "build/previews/v1").apply { mkdirs() }
    Merman.initialize()

    var hostMeasurer: MermanTextMeasurer? = null
    val bootstrapScene = ImageComposeScene(width = 64, height = 64, density = Density(1f))
    try {
        bootstrapScene.setContent {
            hostMeasurer = rememberMermanTextMeasurer()
        }
        bootstrapScene.render()
    } finally {
        bootstrapScene.close()
    }
    val textMeasurer = checkNotNull(hostMeasurer) { "Failed to obtain Compose MermanTextMeasurer" }

    val config = MermanDiagramConfig(background = "#ffffff")
    val failures = mutableListOf<String>()
    for ((idx, preset) in MERMAN_V1_SHOWCASE_PRESETS.withIndex()) {
        val number = (idx + 1).toString().padStart(2, '0')
        val optionsJson = config.toDrawListOptionsJson(preset.source)
        val drawListBytes = try {
            MermanEngine(
                optionsJson = optionsJson,
                services = MermanEngineServices(textMeasurer = textMeasurer),
            ).use { engine ->
                engine.drawListBinary(preset.source)
            }
        } catch (err: Throwable) {
            println("FAIL $number | ${preset.id} | ${err.message}")
            failures += "$number (${preset.id}): ${err.message}"
            continue
        }
        val drawList = MermanDrawList.decodeBinary(drawListBytes)

        val padDp = 16.0
        val rawW = drawList.viewport.width.coerceAtLeast(180.0)
        val rawH = drawList.viewport.height.coerceAtLeast(110.0)
        val logicalW = rawW + padDp * 2.0
        val logicalH = rawH + padDp * 2.0

        val scale = minOf(
            2.0,
            1500.0 / logicalW,
            1200.0 / logicalH,
        ).coerceAtLeast(1.25)

        val pxW = (logicalW * scale).roundToInt().coerceAtLeast(240)
        val pxH = (logicalH * scale).roundToInt().coerceAtLeast(160)

        val scene = ImageComposeScene(
            width = pxW,
            height = pxH,
            density = Density(scale.toFloat()),
        )
        val pngBytes: ByteArray = try {
            scene.setContent {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White)
                        .padding(padDp.dp),
                ) {
                    MermanDrawListCanvas(
                        drawList = drawList,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            val skiaImage = scene.render()
            val encoded = checkNotNull(skiaImage.encodeToData(EncodedImageFormat.PNG, 95)) {
                "Failed to encode PNG for ${preset.id}"
            }
            encoded.bytes
        } finally {
            scene.close()
        }

        val fileName = "merman-v1-$number-${preset.id}.png"
        val outFile = outDir.resolve(fileName)
        outFile.writeBytes(pngBytes)

        println(
            "$number | ${preset.family} | ${drawList.groups.size} groups | " +
                "${rawW.roundToInt()}x${rawH.roundToInt()} -> ${pxW}x${pxH}px | " +
                "${pngBytes.size / 1024} KB | ${outFile.absolutePath}",
        )
    }
    if (failures.isNotEmpty()) {
        error("Failed presets:\n" + failures.joinToString("\n"))
    }
}
