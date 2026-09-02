package io.merman.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.merman.Merman
import io.merman.MermanEngine
import io.merman.MermanEngineServices
import io.merman.scene.MermanScene
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renders Mermaid source directly through Merman Scene JSON and Compose Canvas.
 *
 * No WebView, browser DOM, SVG decoder, bitmap export, or third-party image loader participates in
 * this path. Rust performs parsing and layout once, then Compose draws resolved geometry, colors,
 * platform text runs, and RaTeX commands on every supported target.
 *
 * Rendering restarts when [source] or [optionsJson] changes. Give [modifier] bounded dimensions
 * when its parent does not constrain children; the scene is aspect-fit into those dimensions.
 */
@Composable
fun MermanDiagram(
    source: String,
    modifier: Modifier = Modifier,
    optionsJson: String? = null,
    loadingContent: @Composable () -> Unit = { CircularProgressIndicator() },
    errorContent: @Composable (Throwable) -> Unit = { error ->
        Text(error.message ?: "Unable to render Mermaid diagram")
    },
) {
    val textMeasurer = rememberMermanTextMeasurer()
    var state by remember(source, optionsJson) {
        mutableStateOf<MermanDiagramState>(MermanDiagramState.Loading)
    }

    LaunchedEffect(source, optionsJson, textMeasurer) {
        state = MermanDiagramState.Loading
        state = try {
            Merman.initialize()
            val scene = withContext(Dispatchers.Default) {
                // Rust lays the diagram out before anything is painted, so it measures labels
                // through the same Compose text stack the canvas draws with. Without this the
                // engine falls back to a font-agnostic estimate and labels overflow their boxes.
                MermanEngine(
                    optionsJson = optionsJson,
                    services = MermanEngineServices(textMeasurer = textMeasurer),
                ).use { engine ->
                    MermanScene.decode(engine.renderSceneJson(source))
                }
            }
            MermanDiagramState.Ready(scene)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            MermanDiagramState.Failed(error)
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when (val current = state) {
            MermanDiagramState.Loading -> loadingContent()
            is MermanDiagramState.Failed -> errorContent(current.error)
            is MermanDiagramState.Ready -> MermanSceneCanvas(
                scene = current.scene,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private sealed interface MermanDiagramState {
    data object Loading : MermanDiagramState
    data class Ready(val scene: MermanScene) : MermanDiagramState
    data class Failed(val error: Throwable) : MermanDiagramState
}
