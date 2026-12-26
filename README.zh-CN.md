# Merman-CMP

[English](README.md) | 简体中文

[![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin-Multiplatform-blue.svg?logo=kotlin)](https://www.jetbrains.com/kotlin-multiplatform/)
[![Merman](https://img.shields.io/badge/Merman-0.14.0-375a7f.svg)](https://github.com/Latias94/merman/releases/tag/v0.14.0)
[![许可证](https://img.shields.io/badge/License-MIT%20OR%20Apache--2.0-orange.svg)](library/build.gradle.kts)

**Merman-CMP** 是一个用于 Compose Multiplatform 的 Mermaid 图表渲染库。在 `commonMain` 中把 Mermaid 源码传给
`MermanDiagram`，就能在 Android、iOS、JVM 桌面端、JS 和 WasmJS 上使用同一个图表组件。

Rust 引擎 [Merman](https://github.com/Latias94/merman) 在布局时调用 Compose 测量文字，再通过 DrawListBin v1（`MDLB`）
将矢量绘制指令交给 Compose `Canvas`。这条渲染路径已原生覆盖全部 **35 类图表**，无需 WebView、SVG 解码器或 Material 3。
遇到 `handDrawn`、富 HTML 标签或渐变 Sankey 等非紧凑样式时，可由引擎生成 Parity SVG 交给应用自行展示。

## 🌍 支持平台

| 平台 | 目标与运行时 |
| --- | --- |
| Android | API 23+，支持 `arm64-v8a` 和 `x86_64`。AAR 内含这两种架构的 JNI v2 动态库。 |
| iOS | 仅支持 `iosArm64` 和 `iosSimulatorArm64`。cinterop KLIB 内含 C ABI v4 静态库。 |
| JVM 桌面端 | 支持 macOS、Linux 和 Windows，需 Java 17+。通过 JNA 加载[对应平台的运行时](#jvm-桌面端运行时)（C ABI v4）。 |
| Web | `js(IR)` 和 `wasmJs` 两个浏览器目标共用 `@mermanjs/web-render@0.14.0`（Web API v12）。 |

## 📷 图表预览

| 带 RaTeX 公式的时序图 | 图表支持情况饼图 |
| :---: | :---: |
| ![Compose 为 Merman 测量标签宽度，Merman 将求和公式转换为路径](docs/previews/merman-v1-02-sequence.png) | ![Merman 支持用 Canvas 直接绘制 20 类图表，另外 14 类可用 SVG 展示](docs/previews/merman-v1-10-pie.png) |

两张图均由[桌面端导出工具](desktopApp/src/main/kotlin/io/merman/ExportV1Previews.kt)生成。
在[示例应用](shared/src/commonMain/kotlin/io/merman/App.kt)中，你可以编辑
[覆盖全部 35 类图表的 40 个预设](shared/src/commonMain/kotlin/io/merman/MermanShowcasePresets.kt)的源码，切换布局、兼容语义和主题，平移、缩放图表并查看点击信息。

## 🚀 使用方法

### 1. 通过 Gradle 版本目录引入 Merman

当前源码构建的 [Merman-CMP 0.14.0](gradle.properties) 在 Android、iOS 和 JVM 桌面端使用上游
[Merman v0.14.0](https://github.com/Latias94/merman/releases/tag/v0.14.0)，Web 端使用
`@mermanjs/web-render@0.14.0`。

在 `settings.gradle.kts` 的依赖仓库中配置 `google()` 和 `mavenCentral()`。
如需试用当前源码，请先[发布到 Maven Local](#发布到-maven-local)，再将 `mavenLocal()` 放在这两个仓库之前。

将以下条目合并到 **`gradle/libs.versions.toml`** 的对应分区。主库和桌面端运行时共用
`[versions]` 中的 `merman` 版本号。桌面端只需保留目标平台对应的依赖别名。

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

在模块的 **`build.gradle.kts`** 中，将 `libs.merman` 添加到 `commonMain`。
只有 JVM 桌面端需要下面的 `jvmMain` 配置。

```kotlin
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.merman)
        }

        // 仅 JVM 桌面端需要。此处以 Apple Silicon 为例。
        jvmMain.dependencies {
            runtimeOnly(libs.mermanMacosArm64)
        }
    }
}
```

#### JVM 桌面端运行时

按目标操作系统和 JVM 架构选择运行时。分发到多个平台时，为每个平台添加一条 `runtimeOnly` 依赖。
[桌面端示例](desktopApp/build.gradle.kts)会根据当前主机自动选择运行时。

| JVM 目标 | `runtimeOnly(...)` 的参数 |
| --- | --- |
| macOS arm64 | `libs.mermanMacosArm64` |
| macOS x86_64 | `libs.mermanMacosX64` |
| Linux arm64 | `libs.mermanLinuxArm64` |
| Linux x86_64 | `libs.mermanLinuxX64` |
| Windows x86_64 | `libs.mermanWindowsX64` |

### 2. 渲染图表

为组件指定可用的宽高，图表会按原始宽高比缩放并居中显示。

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

`MermanDiagram` 会自动初始化引擎、通过 Compose 测量文字并绘制图表。
可以通过 `loadingContent` 和 `errorContent` 自定义加载和错误状态。

### 3. 选择布局并处理点击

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

回调还提供 `groupId`、`role` 和 `interaction.tooltip`，由应用决定如何处理链接和提示信息。
在流程图和时序图中，可以用 `$$...$$` 包裹 LaTeX 公式。例如，流程图节点
`Energy["$$E = mc^2$$"]` 中的公式会由 [RaTeX](https://github.com/erweixin/RaTeX) 转换为矢量路径。

### 4. 用应用内的 SVG 组件展示非紧凑样式图表

全部 35 类图表均已支持通过 DrawList v1 在 Compose Canvas 直接绘制。当图表显式请求手绘风格（`look: handDrawn`）、
富 HTML 标签或 `sankey.linkColor: gradient` 等非紧凑特性时，可传入能渲染 SVG 字符串的 Compose 组件。
首次调用 `svgFallback()` 时引擎才会生成 Parity SVG 并缓存结果，具体展示方式由应用决定。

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

渲染失败或图表暂不受支持时（错误码 6、7），组件会调用 `unsupportedFallbackContent`。
如果没有传入这个回调，错误将交给 `errorContent`。未识别到图表或语法解析失败时（错误码 4、5），始终调用 `errorContent`。

### 5. 直接调用引擎

单次调用可以使用 `Merman`。在 JS 和 WasmJS 上，直接访问引擎前需要先调用挂起函数
`Merman.initialize()`。以下代码可在所有目标平台复用。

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

把返回值传给 `MermanDrawListCanvas` 即可多次绘制同一份图表。只需要 SVG 字符串时，直接调用
`Merman.renderSvg(source)`。需要在多次操作中复用 Compose 文字测量服务时，可将
`MermanEngineServices(textMeasurer = rememberMermanTextMeasurer())` 传给
[MermanEngine](library/src/commonMain/kotlin/io/merman/MermanEngine.kt)，并用 `use` 管理引擎生命周期。

[引擎 API](library/src/commonMain/kotlin/io/merman/Merman.kt) 还提供语法解析、布局、连线几何、SVG 渲染计划、主题预设和运行时能力查询。
使用 `MermanResourceOptions` 设置资源限额，使用 `MermanOperationControl` 控制取消和超时。
Web 端仅在同步执行开始前检查取消和超时状态。

## 🧩 图表支持范围

DrawList v1（同时支持 JSON 与 `MDLB` 二进制格式）已原生支持 Merman v0.14.0 的全部 **35 类图表**。下表列出 Mermaid 源码中的语法标识，各类图表的具体限制见
[上游语法与样式支持表](https://github.com/Latias94/merman/blob/v0.14.0/docs/rendering/DRAW_LIST.md)。

| 类别 | Mermaid 语法标识 |
| --- | --- |
| 流程与建模 | `flowchart` / `graph`、`sequenceDiagram`、`classDiagram`、`stateDiagram` / `stateDiagram-v2`、`erDiagram`、`agentflow-beta`、`swimlane-beta`、`block-beta`、`requirementDiagram`、`usecase-beta`、`zenuml` |
| 架构与 C4 | `architecture-beta`、`c4-beta` 及 `C4Context` / `C4Container` / `C4Component` / `C4Dynamic` / `C4Deployment` |
| 数据图表 | `pie`、`xychart-beta`、`quadrantChart`、`radar-beta`、`treemap-beta`、`sankey-beta`、`venn-beta` |
| 计划与映射 | `gantt`、`timeline`、`kanban`、`journey`、`gitGraph`、`mindmap`、`eventmodeling`、`cynefin-beta`、`ishikawa-beta`、`wardley-beta` |
| 协议、数据与信息 | `packet-beta`、`railroad-beta`、`treeView-beta`、`json` / `json-beta` / `yaml` / `yaml-beta`、`info` |

[Canvas 渲染器](library/src/commonMain/kotlin/io/merman/compose/MermanDrawListCanvas.kt)
可绘制几何形状、路径、文字和分段样式文本，支持裁剪、变换、分组透明度和连线镂空。
默认情况下，Merman 会把箭头和关系标记展开为路径。

## ⚠️ 目前限制

**样式、标签与 SVG 回退。** 遇到无法在 Canvas 上原生还原的效果，DrawList 会返回错误。
[MermanDiagramConfig](library/src/commonMain/kotlin/io/merman/compose/MermanDiagramConfig.kt)
默认设置 `look: classic`、`htmlLabels: false`、`treeView.showIcons: false`、`elk.lineHops: false`、
`flowchart.curve: linear`，以及 `agentflow` / `usecase` / `venn` 的经典外观，同时省略根级 `site_config.layout`
以适配 Mermaid 13 多图表族混合渲染。在 `MermanLayout.Auto` 下，11 类图结构图表默认优先使用 Shoal，
`mindmap` 默认使用 `tidy-tree`，其余图表保持各自原生布局。可通过 `preferShoal = false` 或
`compatibility = MermanCompatibility.Mermaid12` 关闭隐式 Shoal 或回放 Mermaid 12.4.1 语义。
源码开头的 YAML 配置和 `rawOptionsJson`（Options JSON v4）可以覆盖这些默认值。

- DrawList 模式下请避免使用 `handDrawn`、`neo`、富 HTML 或 Markdown 标签、内嵌图片、目录树图标以及显式
  `sankey.linkColor: gradient`；如需渲染这些效果，请传入 `unsupportedFallbackContent` 走 Parity SVG
  回退（五端均已内置 `parity-svg` 与 `rough-svg`）。
- 在 Mermaid 13 语义下，向不支持对应布局引擎的图表显式指定根级布局（例如对 `pie` 指定 `MermanLayout.Shoal`
  或对 `mindmap` 指定 `MermanLayout.Dagre`）会直接返回结构化错误 `merman.render.unsupported_layout_backend`，不再静默回退。
- 流程图或 Agentflow 标签中的 `&` 经 HTML 转义后可能导致渲染失败。如不改变原意，可换用“和”或 `+`。
- 流程图使用 Dagre 时，连线须为 `linear`。ELK 要求 `elk.lineHops: false`，且路由结果须能用直线段绘制。
  Shoal 原生支持全部 12 种 Mermaid 曲线样式（`basis`、`linear`、`step`、`stepBefore`、`stepAfter`、`cardinal`、`monotoneX`、`monotoneY`、`bumpX`、`bumpY`、`catmullRom`、`natural`）及 `rounded` 圆角，且可作为 `eventmodeling`（支持 `fit-width` 卡片与轨道布局）和 `mindmap`（支持双侧平衡树及 `fit-width` 纵向大纲）的可选布局。Cytoscape 可用于受支持的 SVG 布局。

**导出格式。** 当前构建未包含编辑器分析与自动修复、ASCII 输出及 Rust 端的 PNG、JPEG 和 PDF 导出。
桌面端预览任务通过 Compose Canvas 生成 PNG。

## 🧭 仓库概览

- [library](library) 包含 Kotlin 引擎 API、DrawList 数据模型和 Compose 组件。
- [shared](shared) 提供编辑器、预设和[平移缩放手势](shared/src/commonMain/kotlin/io/merman/ZoomableDiagram.kt)，供 [androidApp](androidApp)、[iosApp](iosApp)、[desktopApp](desktopApp) 和 [webApp](webApp) 共用。
- [desktop-native](desktop-native) 和 [build-logic](build-logic) 负责打包 JVM 原生运行时。
- [external/merman](external/merman) 锁定上游 Rust 源码版本。架构细节见 [DrawList 接入设计](docs/drawlist-v1-integration-design.md)。

## 🛠️ 本地开发

### 准备源码和环境

在仓库根目录初始化子模块。建议与 CI 一样使用 JDK 21。原生构建还需要 Bash 和 rustup，并使用 Rust
`1.100.0`。各平台脚本会自动安装所需的 Rust 编译目标。

```bash
git submodule update --init --recursive
```

### 运行示例

- **JVM 桌面端** — 运行 `./gradlew :desktopApp:run`，或使用 `./gradlew :desktopApp:hotRun --auto`
  开启热重载。Gradle 会自动为当前主机调用 `./prepare-jvm-rust.sh`。
- **Android** — 安装 SDK 37、NDK `30.0.16248370` 和 Python 3。设置 `ANDROID_HOME` 后，运行
  `./prepare-android-rust.sh` 为两种架构构建 `libmerman_android_jni.so`，再运行
  `./gradlew :androidApp:assembleDebug` 生成 APK。
- **iOS** — 在 macOS 上运行 `./prepare-ios-rust.sh` 构建 `libmerman_ffi.a`，再用 Xcode 打开
  [iosApp.xcodeproj](iosApp/iosApp.xcodeproj)。
- **Web** — 运行 `./gradlew :webApp:jsBrowserDevelopmentRun` 或
  `./gradlew :webApp:wasmJsBrowserDevelopmentRun`。Gradle 自动获取 npm 包。

### 运行测试并导出预览图

按已配置的平台选择任务。浏览器测试需要 Chrome，Android 设备测试需要连接真机或启动模拟器。

```bash
./gradlew :library:jvmTest
./gradlew :library:testAndroidHostTest
./gradlew :library:connectedAndroidDeviceTest
./gradlew :library:iosSimulatorArm64Test
./gradlew :library:jsBrowserTest :library:wasmJsBrowserTest
./gradlew :desktopApp:exportV1Previews
```

导出任务会将全部 40 张预设 PNG（覆盖全部 35 类图表）写入 `desktopApp/build/previews/v1/`。
如需自定义目录，在命令末尾加上 `--args="/absolute/path/to/previews"`。

### 发布到 Maven Local

在 macOS 上准备好 Android 和 iOS 原生库后，可以将 KMP 主库和目标桌面运行时发布到本地仓库。
以下命令以 Apple Silicon 为例。

```bash
./gradlew -PskipSigning :library:publishToMavenLocal :desktop-native:darwin-aarch64:publishToMavenLocal
```

如需构建 Rust 脚本在当前主机上支持的全部桌面目标，运行 `./prepare-jvm-rust.sh --all`。
如需将 Gradle 在当前主机上支持的全部桌面运行时发布到本地仓库，执行
`./gradlew -PskipSigning publishSupportedDesktopNativePublicationsToMavenLocal`。
交叉编译 Linux 或 Windows 产物时可能需要 Zig 和 `cargo-zigbuild`。
正式发布流程见 [GitHub Actions 配置](.github/workflows/publish.yml)。

## 🙏 许可与致谢

[Maven 发布配置](library/build.gradle.kts)中列出了 MIT 和 Apache 2.0 许可证。
感谢 [Merman](https://github.com/Latias94/merman) 提供图表解析和布局能力，
[Mermaid](https://github.com/mermaid-js/mermaid) 提供图表语法，
[RaTeX](https://github.com/erweixin/RaTeX) 提供数学公式渲染能力。
包括 ELK（EPL-2.0）在内的依赖许可信息见 Merman 的[第三方声明](https://github.com/Latias94/merman/blob/v0.14.0/THIRD_PARTY_NOTICES.md)。
