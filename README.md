# Merman-CMP

English | [简体中文](README.zh-CN.md)

[![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin-Multiplatform-blue.svg?logo=kotlin)](https://www.jetbrains.com/kotlin-multiplatform/)
[![Merman](https://img.shields.io/badge/Merman-0.14.0-375a7f.svg)](https://github.com/Latias94/merman/releases/tag/v0.14.0)
[![License](https://img.shields.io/badge/License-MIT%20OR%20Apache--2.0-orange.svg)](library/build.gradle.kts)

**Merman-CMP** renders Mermaid diagrams in Compose Multiplatform. Pass Mermaid source to
`MermanDiagram` in `commonMain` and use the same component on Android, iOS, JVM Desktop, JS and WasmJS.

The [Merman](https://github.com/Latias94/merman) Rust engine asks Compose to measure labels during
layout, then streams DrawListBin v1 (`MDLB`) vector commands to a Compose `Canvas`. This path natively covers
all **35 diagram families** without a WebView, SVG decoder or Material 3 dependency.
For non-compact styles (such as explicit `handDrawn` looks, rich HTML labels or gradient Sankey
links), the engine can generate Parity SVG for your app to display.

## 🌍 Supported Platforms

| Platform | Targets and runtime |
| --- | --- |
| Android | API 23+ on `arm64-v8a` and `x86_64`. The AAR includes both JNI v2 libraries. |
| iOS | `iosArm64` and `iosSimulatorArm64` only. The cinterop KLIB embeds the C ABI v4 static library. |
| JVM Desktop | Java 17+ on macOS, Linux and Windows. JNA loads a [platform-specific runtime](#jvm-desktop-runtimes) (C ABI v4). |
| Web | The `js(IR)` and `wasmJs` browser targets share `@mermanjs/web-render@0.14.0` (Web API v12). |

## 📷 Diagram Previews

| Sequence diagram with RaTeX math | Pie chart of diagram support |
| :---: | :---: |
| ![Compose measures label widths for Merman, which converts a summation to paths](docs/previews/merman-v1-02-sequence.png) | ![Merman supports 20 diagram families on Canvas and 14 more through SVG](docs/previews/merman-v1-10-pie.png) |

Both images come from the [Desktop exporter](desktopApp/src/main/kotlin/io/merman/ExportV1Previews.kt).
The [sample app](shared/src/commonMain/kotlin/io/merman/App.kt) lets you edit all
[40 presets across 35 families](shared/src/commonMain/kotlin/io/merman/MermanShowcasePresets.kt), switch layouts,
compatibility policies and themes, pan, zoom and inspect clicks.

## 🚀 Usage

### 1. Add Merman with a Gradle version catalog

This checkout builds [Merman-CMP 0.14.0](gradle.properties) with
[Merman v0.14.0](https://github.com/Latias94/merman/releases/tag/v0.14.0) on Android, iOS and
JVM Desktop, and `@mermanjs/web-render@0.14.0` on the web.

In `settings.gradle.kts`, include `google()` and `mavenCentral()` in your dependency repositories.
To try this checkout, [publish to Maven Local](#publish-to-maven-local) and add `mavenLocal()`
before those repositories.

Merge the following entries into **`gradle/libs.versions.toml`**. A single `merman` key in
`[versions]` keeps the library and Desktop runtimes in sync. Keep only the Desktop aliases
for the platforms you ship.

```toml
[versions]
merman = "0.14.0"

[libraries]
merman = { module = "io.github.darriousliu:merman", version.ref = "merman" }

# JVM Desktop
mermanMacosArm64 = { module = "io.github.darriousliu:merman-native-darwin-aarch64", version.ref = "merman" }
mermanMacosX64 = { module = "io.github.darriousliu:merman-native-darwin-x86-64", version.ref = "merman" }
mermanLinuxArm64 = { module = "io.github.darriousliu:merman-native-linux-aarch64", version.ref = "merman" }
mermanLinuxX64 = { module = "io.github.darriousliu:merman-native-linux-x86-64", version.ref = "merman" }
mermanWindowsX64 = { module = "io.github.darriousliu:merman-native-windows-x86-64", version.ref = "merman" }
```

In your module's **`build.gradle.kts`**, add `libs.merman` to `commonMain`. Only JVM Desktop
needs the `jvmMain` block.

```kotlin
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.merman)
        }

        // JVM Desktop only. This example targets Apple Silicon.
        jvmMain.dependencies {
            runtimeOnly(libs.mermanMacosArm64)
        }
    }
}
```

#### JVM Desktop runtimes

Add one `runtimeOnly` dependency for each OS and JVM architecture you distribute.
The [Desktop sample](desktopApp/build.gradle.kts) selects the runtime for the current host.

| JVM target | Argument to `runtimeOnly(...)` |
| --- | --- |
| macOS arm64 | `libs.mermanMacosArm64` |
| macOS x86_64 | `libs.mermanMacosX64` |
| Linux arm64 | `libs.mermanLinuxArm64` |
| Linux x86_64 | `libs.mermanLinuxX64` |
| Windows x86_64 | `libs.mermanWindowsX64` |

### 2. Render a diagram

Give the diagram a bounded area. It scales to fit and keeps its aspect ratio.

```kotlin
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.merman.compose.MermanDiagram

@Composable
fun ReviewFlow() {
    MermanDiagram(
        source = "flowchart LR\n  A[Write] --> B[Review] --> C[Publish]",
        modifier = Modifier.fillMaxWidth().height(180.dp),
    )
}
```

`MermanDiagram` initializes the engine, measures text with Compose and renders the result.
Use `loadingContent` and `errorContent` to customize the loading and error states.

### 3. Choose a layout and handle clicks

```kotlin
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.merman.compose.MermanDiagram
import io.merman.compose.MermanDiagramConfig
import io.merman.compose.MermanLayout

@Composable
fun LinkedDiagram(onLink: (String) -> Unit) {
    MermanDiagram(
        source = """
            flowchart LR
                Source[Mermaid] --> Engine[Merman] --> Canvas[Compose Canvas]
                click Engine "https://github.com/Latias94/merman" "Open Merman"
        """.trimIndent(),
        modifier = Modifier.fillMaxSize(),
        config = MermanDiagramConfig(
            layout = MermanLayout.Shoal,
            theme = "prism",
            background = "#ffffff",
        ),
        onInteractionClick = { event ->
            event.interaction.href?.let(onLink)
        },
    )
}
```

The callback also exposes `groupId`, `role` and `interaction.tooltip`. Your app decides how to
handle links and tooltips. For math in flowcharts and sequence diagrams, wrap LaTeX in
`$$...$$`. For example, [RaTeX](https://github.com/erweixin/RaTeX) converts the formula in
`Energy["$$E = mc^2$$"]` to vector paths.

### 4. Display non-compact styles with your SVG renderer

All 35 diagram families render natively on Compose Canvas via DrawList v1. When a diagram requests
features outside compact admission (for example `look: handDrawn`, rich HTML labels, or explicit
`sankey.linkColor: gradient`), pass a composable that displays SVG markup. The first call to
`svgFallback()` generates Parity SVG and caches it for subsequent calls.

```kotlin
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.merman.compose.MermanDiagram

@Composable
fun HandDrawnFlow(showSvg: @Composable (String) -> Unit) {
    MermanDiagram(
        source = "---\nconfig:\n  look: handDrawn\n---\nflowchart LR\n  A[Sketch] --> B[SVG]",
        modifier = Modifier.fillMaxSize(),
        unsupportedFallbackContent = { svgFallback, _ ->
            showSvg(svgFallback())
        },
    )
}
```

`unsupportedFallbackContent` runs for render or unsupported errors (codes 6 and 7).
Without it, these errors go to `errorContent`. Missing diagrams and parse errors (codes 4 and 5)
always go to `errorContent`.

### 5. Use the engine directly

For one-off calls, use `Merman`. On JS and WasmJS, call the suspending `Merman.initialize()`
before accessing the engine. The same code works on all targets.

```kotlin
import io.merman.Merman
import io.merman.compose.MermanDiagramConfig
import io.merman.drawlist.MermanDrawList

suspend fun loadDiagram(source: String): MermanDrawList {
    Merman.initialize()
    val options = MermanDiagramConfig.Default.toDrawListOptionsJson(source)
    return MermanDrawList.decodeBinary(Merman.drawListBinary(source, options))
}
```

Pass the result to `MermanDrawListCanvas` to paint it more than once. For SVG markup, call
`Merman.renderSvg(source)` directly. For repeated operations with Compose text measurement,
create a [MermanEngine](library/src/commonMain/kotlin/io/merman/MermanEngine.kt) with
`MermanEngineServices(textMeasurer = rememberMermanTextMeasurer())` and close it with `use`.

The [engine API](library/src/commonMain/kotlin/io/merman/Merman.kt) also exposes parsing, layout,
edge geometry, SVG plans, theme presets and runtime capabilities. Use `MermanResourceOptions`
for work limits and `MermanOperationControl` for cancellation and timeouts. On Web, the control
is checked before synchronous execution begins.

## 🧩 Diagram Support

DrawList v1 (JSON and `MDLB` binary) natively supports all **35 diagram families** in Merman v0.14.0. The table lists
Mermaid source keywords. Each family has its own
[supported syntax and styles](https://github.com/Latias94/merman/blob/v0.14.0/docs/rendering/DRAW_LIST.md).

| Category | Mermaid keywords |
| --- | --- |
| Graphs and models | `flowchart` / `graph`, `sequenceDiagram`, `classDiagram`, `stateDiagram` / `stateDiagram-v2`, `erDiagram`, `agentflow-beta`, `swimlane-beta`, `block-beta`, `requirementDiagram`, `usecase-beta`, `zenuml` |
| Architecture and C4 | `architecture-beta`, `c4-beta` and `C4Context` / `C4Container` / `C4Component` / `C4Dynamic` / `C4Deployment` |
| Charts and data | `pie`, `xychart-beta`, `quadrantChart`, `radar-beta`, `treemap-beta`, `sankey-beta`, `venn-beta` |
| Planning and mapping | `gantt`, `timeline`, `kanban`, `journey`, `gitGraph`, `mindmap`, `eventmodeling`, `cynefin-beta`, `ishikawa-beta`, `wardley-beta` |
| Protocols, data and info | `packet-beta`, `railroad-beta`, `treeView-beta`, `json` / `json-beta` / `yaml` / `yaml-beta`, `info` |

The [Canvas renderer](library/src/commonMain/kotlin/io/merman/compose/MermanDrawListCanvas.kt)
draws shapes, paths, text and styled text runs. It supports clipping, transforms, group opacity
and edge cutouts. By default Merman expands arrowheads and relationship markers into paths.

## ⚠️ Current Limitations

**Styles, labels and SVG fallback.** DrawList rejects inputs it cannot reproduce natively on Canvas.
The default [MermanDiagramConfig](library/src/commonMain/kotlin/io/merman/compose/MermanDiagramConfig.kt)
sets `look: classic`, `htmlLabels: false`, `treeView.showIcons: false`, `elk.lineHops: false`,
`flowchart.curve: linear`, and classic look defaults for `agentflow`, `usecase`, and `venn`, while
omitting an explicit root `site_config.layout` so mixed-family documents work under Mermaid 13.
With `MermanLayout.Auto`, Merman prefers Shoal for the 11 supported graph families (`flowchart`,
`agentflow`, `swimlane`, `class`, `state`, `er`, `requirement`, `usecase`, `architecture`, `c4`,
`block`), uses `tidy-tree` for `mindmap`, and keeps each remaining family's native layout. Use
`preferShoal = false` or `compatibility = MermanCompatibility.Mermaid12` to disable implicit Shoal
or replay Mermaid 12.4.1 semantics. Source frontmatter and `rawOptionsJson` (Options JSON v4) can
override these defaults.

- Avoid `handDrawn`, `neo`, rich HTML or Markdown labels, embedded images, tree view icons and
  explicit `sankey.linkColor: gradient` in DrawList mode; pass `unsupportedFallbackContent` to
  render them with Parity SVG (`parity-svg` and `rough-svg` are compiled on all five platforms).
- Under Mermaid 13, explicit root `layout` selections (e.g., `MermanLayout.Shoal` on `pie` or
  `MermanLayout.Dagre` on `mindmap`) fail closed with a structured
  `merman.render.unsupported_layout_backend` diagnostic instead of silently falling back.
- A literal `&` in a flowchart or agentflow label can trigger a rejection after HTML escaping.
  Use `and` or `+` where it preserves the meaning.
- For flowcharts, Dagre requires `linear`. ELK requires `elk.lineHops: false` and routes that
  draw as straight segments. Shoal natively supports all 12 Mermaid curve styles (`basis`, `linear`,
  `step`, `stepBefore`, `stepAfter`, `cardinal`, `monotoneX`, `monotoneY`, `bumpX`, `bumpY`,
  `catmullRom`, `natural`) plus `rounded` bends, and is also available as an opt-in layout for
  `eventmodeling` (with `fit-width` card-and-rail layout) and `mindmap` (with balanced bilateral
  tree and `fit-width` vertical outline). Cytoscape is available for supported SVG layouts.

**Export formats.** These builds omit editor analysis and fixes, ASCII output and Rust-side
PNG, JPEG and PDF export. The Desktop preview task saves PNGs from Compose Canvas.

## 🧭 Repository Overview

- [library](library) contains the Kotlin engine API, DrawList model and Compose components.
- [shared](shared) contains the editor, presets and [pan and zoom gestures](shared/src/commonMain/kotlin/io/merman/ZoomableDiagram.kt) used by [androidApp](androidApp), [iosApp](iosApp), [desktopApp](desktopApp) and [webApp](webApp).
- [desktop-native](desktop-native) and [build-logic](build-logic) package the JVM runtimes.
- [external/merman](external/merman) pins the Rust source. The [integration notes](docs/drawlist-v1-integration-design.md) describe the DrawList design in Chinese.

## 🛠️ Local Development

### Prepare the checkout

From the repository root, initialize the pinned submodule. Use JDK 21 as in CI. Native builds
also need Bash and rustup with Rust `1.100.0`. The scripts install the required Rust targets.

```bash
git submodule update --init --recursive
```

### Run the sample

- **JVM Desktop** — Run `./gradlew :desktopApp:run` or use `./gradlew :desktopApp:hotRun --auto`
  for hot reload. Gradle calls `./prepare-jvm-rust.sh` for the host automatically.
- **Android** — Install SDK 37, NDK `30.0.16248370` and Python 3. Set `ANDROID_HOME`, run
  `./prepare-android-rust.sh` to build `libmerman_android_jni.so` for both ABIs, then build
  the APK with `./gradlew :androidApp:assembleDebug`.
- **iOS** — On macOS, run `./prepare-ios-rust.sh` to build `libmerman_ffi.a`, then open
  [iosApp.xcodeproj](iosApp/iosApp.xcodeproj) in Xcode.
- **Web** — Run `./gradlew :webApp:jsBrowserDevelopmentRun` or
  `./gradlew :webApp:wasmJsBrowserDevelopmentRun`. Gradle fetches the npm package automatically.

### Run tests and export previews

Run the tasks for the targets you have configured. Browser tests use Chrome. The Android
device test requires a connected device or emulator.

```bash
./gradlew :library:jvmTest
./gradlew :library:testAndroidHostTest
./gradlew :library:connectedAndroidDeviceTest
./gradlew :library:iosSimulatorArm64Test
./gradlew :library:jsBrowserTest :library:wasmJsBrowserTest
./gradlew :desktopApp:exportV1Previews
```

The exporter writes all 40 preset PNGs (covering all 35 families) to `desktopApp/build/previews/v1/`. To choose a different
directory, append `--args="/absolute/path/to/previews"`.

### Publish to Maven Local

After preparing the Android and iOS libraries on macOS, publish the KMP library and the
Desktop runtime you need. This example uses Apple Silicon.

```bash
./gradlew -PskipSigning :library:publishToMavenLocal :desktop-native:darwin-aarch64:publishToMavenLocal
```

To build all Desktop targets supported by the Rust script, run `./prepare-jvm-rust.sh --all`.
To publish the Desktop runtimes supported by Gradle on this host, run
`./gradlew -PskipSigning publishSupportedDesktopNativePublicationsToMavenLocal`.
Cross-compiling for Linux or Windows may require Zig and `cargo-zigbuild`.
See the [publishing workflow](.github/workflows/publish.yml) for the release builds.

## 🙏 License and Acknowledgements

The [Maven configuration](library/build.gradle.kts) lists MIT and Apache 2.0.
Thanks to [Merman](https://github.com/Latias94/merman) for diagram parsing and layout,
[Mermaid](https://github.com/mermaid-js/mermaid) for the diagram syntax and
[RaTeX](https://github.com/erweixin/RaTeX) for math rendering.
Merman's [third-party notices](https://github.com/Latias94/merman/blob/v0.14.0/THIRD_PARTY_NOTICES.md)
cover bundled dependencies, including ELK (EPL-2.0).
