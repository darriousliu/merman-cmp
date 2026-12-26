package io.merman.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.merman.Merman
import io.merman.MermanEngine
import io.merman.MermanEngineServices
import io.merman.MermanException
import io.merman.drawlist.MermanDrawList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renders Mermaid source directly through Merman DrawListBin v1 (`MDLB`) and Compose [MermanDrawListCanvas].
 *
 * No WebView, browser DOM, SVG decoder, bitmap export, or Material3 dependency participates in this
 * path. Rust performs parsing and layout once (measuring labels via [rememberMermanTextMeasurer]),
 * then Compose paints resolved geometry, colors, platform text runs, and RaTeX math outlines across
 * Android, iOS, Desktop JVM, Kotlin/JS, and Kotlin/WasmJS.
 *
 * If [unsupportedFallbackContent] is supplied and a diagram hits a DrawList v1 admission refusal
 * (for example explicit `handDrawn` / `neo` looks, rich HTML or Markdown labels, or explicit
 * `sankey.linkColor: gradient`), the host can lazily obtain the engine's built-in `renderSvg`
 * output via `svgFallback()` and display it with a host-chosen renderer.
 */
@Composable
fun MermanDiagram(
    source: String,
    modifier: Modifier = Modifier,
    config: MermanDiagramConfig = MermanDiagramConfig.Default,
    onInteractionClick: ((DrawGroupInteractionEvent) -> Unit)? = null,
    loadingContent: @Composable () -> Unit = {},
    errorContent: @Composable (MermanException) -> Unit = { error ->
        BasicText(
            text = error.message ?: "Unable to render Mermaid diagram",
            modifier = Modifier.padding(12.dp),
            style = TextStyle(color = Color(0xFFB91C1C), fontSize = 13.sp),
        )
    },
    unsupportedFallbackContent: (@Composable (svgFallback: () -> String, error: MermanException) -> Unit)? = null,
) {
    val textMeasurer = rememberMermanTextMeasurer()
    var state by remember {
        mutableStateOf<MermanDiagramState>(MermanDiagramState.Loading)
    }

    LaunchedEffect(source, config, textMeasurer) {
        if (state !is MermanDiagramState.Ready) {
            state = MermanDiagramState.Loading
        }
        state = try {
            Merman.initialize()
            val drawList = withContext(Dispatchers.Default) {
                val optionsJson = config.toDrawListOptionsJson(source)
                MermanEngine(
                    optionsJson = optionsJson,
                    services = MermanEngineServices(textMeasurer = textMeasurer),
                ).use { engine ->
                    MermanDrawList.decodeBinary(engine.drawListBinary(source))
                }
            }
            MermanDiagramState.Ready(drawList)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            val mermanError = error as? MermanException
                ?: MermanException(error.message ?: "Unable to render Mermaid diagram")
            MermanDiagramState.Failed(mermanError)
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when (val current = state) {
            MermanDiagramState.Loading -> loadingContent()
            is MermanDiagramState.Failed -> {
                if (unsupportedFallbackContent != null && current.error.isDrawListAdmissionFailure()) {
                    val svgProvider = remember(source, config, textMeasurer) {
                        var cachedSvg: String? = null
                        return@remember {
                            cachedSvg ?: MermanEngine(
                                optionsJson = config.toSvgFallbackOptionsJson(),
                                services = MermanEngineServices(textMeasurer = textMeasurer),
                            ).use { engine ->
                                engine.renderSvg(source)
                            }.also { cachedSvg = it }
                        }
                    }
                    unsupportedFallbackContent(svgProvider, current.error)
                } else {
                    errorContent(current.error)
                }
            }
            is MermanDiagramState.Ready -> MermanDrawListCanvas(
                drawList = current.drawList,
                modifier = Modifier.fillMaxSize(),
                onInteractionClick = onInteractionClick,
            )
        }
    }
}

/** Convenience overload accepting raw Options JSON v4 directly. */
@Composable
fun MermanDiagram(
    source: String,
    optionsJson: String?,
    modifier: Modifier = Modifier,
    applyCompactDefaults: Boolean = true,
    loadingContent: @Composable () -> Unit = {},
    errorContent: @Composable (MermanException) -> Unit = { error ->
        BasicText(
            text = error.message ?: "Unable to render Mermaid diagram",
            modifier = Modifier.padding(12.dp),
            style = TextStyle(color = Color(0xFFB91C1C), fontSize = 13.sp),
        )
    },
) {
    MermanDiagram(
        source = source,
        modifier = modifier,
        config = MermanDiagramConfig(
            applyCompactDefaults = applyCompactDefaults,
            rawOptionsJson = optionsJson,
        ),
        loadingContent = loadingContent,
        errorContent = errorContent,
    )
}

private fun MermanException.isDrawListAdmissionFailure(): Boolean {
    // Parse errors (code 5) and no-diagram (code 4) are syntax errors, whereas render/unsupported
    // errors (code 6 / 7) indicate a valid Mermaid diagram rejected by DrawList v1 admission.
    return code == 6 || code == 7
}

private sealed interface MermanDiagramState {
    data object Loading : MermanDiagramState
    data class Ready(val drawList: MermanDrawList) : MermanDiagramState
    data class Failed(val error: MermanException) : MermanDiagramState
}
