package io.merman

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.merman.compose.MermanCompatibility
import io.merman.compose.MermanDiagramConfig
import io.merman.compose.MermanLayout

@Composable
@Preview
fun App() {
    MaterialTheme {
        val defaultPreset = MERMAN_V1_SHOWCASE_PRESETS.first()
        var selectedPreset by remember { mutableStateOf(defaultPreset) }
        var editorSource by remember { mutableStateOf(defaultPreset.source) }
        var renderedSource by remember { mutableStateOf(defaultPreset.source) }
        var selectedLayout by remember { mutableStateOf(MermanLayout.Auto) }
        var selectedTheme by remember { mutableStateOf<String?>(null) }
        var selectedCompatibility by remember { mutableStateOf(MermanCompatibility.Mermaid13) }
        var lastInteraction by remember { mutableStateOf<String?>(null) }

        val config = remember(selectedLayout, selectedTheme, selectedCompatibility) {
            MermanDiagramConfig(
                theme = selectedTheme,
                layout = selectedLayout,
                background = "#ffffff",
                compatibility = selectedCompatibility,
            )
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .safeContentPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Header()

                Text(
                    text = "DrawList v1 / DrawListBin (MDLB) 全部 35 类图表族预设（含 v0.14.0 新增示例）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MERMAN_V1_SHOWCASE_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = selectedPreset.id == preset.id,
                            onClick = {
                                selectedPreset = preset
                                editorSource = preset.source
                                renderedSource = preset.source
                                lastInteraction = null
                            },
                            label = { Text(preset.title) },
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        MermanLayout.Auto to "自动 (Shoal 优先)",
                        MermanLayout.Dagre to "Dagre",
                        MermanLayout.Shoal to "Shoal",
                        MermanLayout.Elk to "ELK",
                    ).forEach { (layout, label) ->
                        FilterChip(
                            selected = selectedLayout == layout,
                            onClick = { selectedLayout = layout },
                            label = { Text("布局: $label") },
                        )
                    }
                    listOf(
                        MermanCompatibility.Mermaid13 to "Mermaid 13",
                        MermanCompatibility.Mermaid12 to "Mermaid 12",
                    ).forEach { (compat, label) ->
                        FilterChip(
                            selected = selectedCompatibility == compat,
                            onClick = { selectedCompatibility = compat },
                            label = { Text("语义: $label") },
                        )
                    }
                    listOf(
                        null to "Mermaid Classic",
                        "prism" to "Prism",
                        "monograph" to "Monograph",
                    ).forEach { (themeId, label) ->
                        FilterChip(
                            selected = selectedTheme == themeId,
                            onClick = { selectedTheme = themeId },
                            label = { Text("主题: $label") },
                        )
                    }
                }

                ZoomableDiagram(
                    source = renderedSource,
                    config = config,
                    onInteractionClick = { event ->
                        lastInteraction = buildString {
                            append("点击分组 ")
                            append(event.groupId ?: event.role.wireName)
                            event.interaction.href?.let { append(" · href=$it") }
                            event.interaction.tooltip?.let { append(" · tooltip=$it") }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(440.dp),
                )

                lastInteraction?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                OutlinedTextField(
                    value = editorSource,
                    onValueChange = { editorSource = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp),
                    label = { Text("Mermaid source (${selectedPreset.family})") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    supportingText = {
                        Text("五端统一通过 Merman DrawList v1 + Compose Canvas 矢量渲染。")
                    },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(onClick = { renderedSource = editorSource }) {
                        Text("重新渲染")
                    }
                    Button(onClick = {
                        editorSource = selectedPreset.source
                        renderedSource = selectedPreset.source
                    }) {
                        Text("恢复当前预设")
                    }
                }
            }
        }
    }
}

@Composable
private fun Header() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Merman v0.14.0 · Compose Multiplatform",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "DrawListBin v1 (MDLB) 原生矢量渲染，运行于 ${getPlatform().name}",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InfoPill("DrawListBin v1 · 35 Families")
            InfoPill("Compose Canvas + RaTeX")
            InfoPill("Zero WebView")
        }
    }
}

@Composable
private fun InfoPill(text: String) {
    Box(
        modifier = Modifier
            .background(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(50),
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}
