package io.merman

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.merman.compose.DrawGroupInteractionEvent
import io.merman.compose.MermanDiagram
import io.merman.compose.MermanDiagramConfig

private const val MIN_SCALE = 0.5f
private const val MAX_SCALE = 8f
private const val BUTTON_STEP = 1.4f

@Composable
fun ZoomableDiagram(
    source: String,
    modifier: Modifier = Modifier,
    config: MermanDiagramConfig = MermanDiagramConfig.Default,
    onInteractionClick: ((DrawGroupInteractionEvent) -> Unit)? = null,
) {
    var scale by remember(source, config) { mutableFloatStateOf(1f) }
    var offset by remember(source, config) { mutableStateOf(Offset.Zero) }

    fun zoomBy(factor: Float) {
        val next = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        offset *= next / scale
        scale = next
    }

    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .pointerInput(source, config) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val next = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                            val applied = next / scale
                            offset = (offset + centroid - centroid * applied) * applied + pan
                            scale = next
                        }
                    }
                    .pointerInput(source, config) {
                        detectTapGestures(onDoubleTap = { reset() })
                    },
            ) {
                MermanDiagram(
                    source = source,
                    config = config,
                    onInteractionClick = onInteractionClick,
                    loadingContent = { CircularProgressIndicator() },
                    unsupportedFallbackContent = { svgFallback, error ->
                        val svgPreview = remember(source, config) {
                            runCatching { svgFallback() }.getOrNull()
                        }
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "当前图表未进入 DrawList v1 准入，已通过内置 renderSvg 生成兜底 SVG（${svgPreview?.length ?: 0} chars）",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = error.message ?: "Unsupported DrawList construct",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (svgPreview != null) {
                                Text(
                                    text = svgPreview.take(280) + "…",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${(scale * 100).toInt()}% · 双指缩放，双击复位",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { zoomBy(1f / BUTTON_STEP) }) { Text("缩小") }
                TextButton(onClick = { zoomBy(BUTTON_STEP) }) { Text("放大") }
                TextButton(onClick = { reset() }) { Text("复位") }
            }
        }
    }
}
