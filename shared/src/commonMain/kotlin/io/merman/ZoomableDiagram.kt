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
import androidx.compose.ui.unit.dp
import io.merman.compose.MermanDiagram

private const val MIN_SCALE = 0.5f
private const val MAX_SCALE = 8f
private const val BUTTON_STEP = 1.4f

/**
 * The diagram inside a pan-and-zoom viewport.
 *
 * A scene is aspect-fit into its box, so a dense diagram arrives too small to read. Zoom is applied
 * as a layer transform rather than by re-rendering: Merman's layout is resolution independent, so
 * re-running it per gesture frame would be slower and would change nothing.
 *
 * Pinch and drag cover touch and trackpads, and the buttons cover a plain mouse. The controls sit
 * outside the gesture area so they neither cover the diagram nor compete with it for pointers, and
 * the wheel is left to the page that scrolls behind this card.
 */
@Composable
fun ZoomableDiagram(source: String, modifier: Modifier = Modifier) {
    var scale by remember(source) { mutableFloatStateOf(1f) }
    var offset by remember(source) { mutableStateOf(Offset.Zero) }

    fun zoomBy(factor: Float) {
        val next = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        // Grow around the middle of the viewport, which is where the diagram is centred.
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
                    .pointerInput(source) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val next = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                            val applied = next / scale
                            // Hold the point under the fingers still while the scale changes.
                            offset = (offset + centroid - centroid * applied) * applied + pan
                            scale = next
                        }
                    }
                    .pointerInput(source) {
                        detectTapGestures(onDoubleTap = { reset() })
                    },
            ) {
                MermanDiagram(
                    source = source,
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
