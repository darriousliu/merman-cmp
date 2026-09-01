package io.merman

import androidx.compose.foundation.background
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.merman.compose.MermanDiagram

private val initialDiagram = """
    flowchart LR
        Source["Mermaid source"] --> Merman{"Merman Rust"}
        Merman --> Android["Android / JNI"]
        Merman --> Apple["iOS / C ABI"]
        Merman --> Desktop["Desktop / JNA"]
        Merman --> Web["Web / WASM"]
        Merman --> Math["RaTeX ${'$'}${'$'}E=mc^2${'$'}${'$'}"]
        classDef engine fill:#dbeafe,stroke:#2563eb,color:#1e3a8a,stroke-width:2px
        classDef platform fill:#fef3c7,stroke:#d97706,color:#78350f
        class Merman engine
        class Android,Apple,Desktop,Web,Math platform
""".trimIndent()

@Composable
@Preview
fun App() {
    MaterialTheme {
        var editorSource by remember { mutableStateOf(initialDiagram) }
        var renderedSource by remember { mutableStateOf(initialDiagram) }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .safeContentPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Header()

                OutlinedTextField(
                    value = editorSource,
                    onValueChange = { editorSource = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                    label = { Text("Mermaid source") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    supportingText = {
                        Text("在所有目标上调用同一套 io.merman API。")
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
                        editorSource = initialDiagram
                        renderedSource = initialDiagram
                    }) {
                        Text("恢复示例")
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp)
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        MermanDiagram(
                            source = renderedSource,
                            modifier = Modifier.fillMaxSize(),
                        )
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
            text = "Merman · Compose Multiplatform",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Rust 驱动的 Mermaid 渲染，运行于 ${getPlatform().name}",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Keep native loading inside MermanDiagram's guarded render effect. On Android,
            // reading a non-const expect/actual property initializes the JNI-backed object.
            InfoPill("Merman transport")
            InfoPill("Scene JSON · Canvas")
            InfoPill("ASCII")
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
