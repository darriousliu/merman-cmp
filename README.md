# Merman Compose Multiplatform

`merman-cmp` 将上游 Rust [Merman](https://github.com/Latias94/merman) 引擎（当前基线 [`v0.12.3`](https://github.com/Latias94/merman/releases/tag/v0.12.3)）封装为 **Compose Multiplatform** 原生图表渲染库，支持 **Android、iOS、Desktop (JVM)、Kotlin/JS 与 Kotlin/WasmJS** 五端。

渲染链路完全基于上游官方的 **`DrawList v1` (`draw-list-json`)** 结构化绘制指令协议：Rust 引擎在布局阶段回调宿主的 Compose `TextMeasurer` 获取目标平台真实字体的排版字宽，随后直接从 `PaintScene` 中间表示输出样式与几何已解析的矢量指令，由 `commonMain` 中的 `MermanDrawListCanvas` 在各平台 Compose `Canvas` 上直接绘制——**全程无 WebView、无浏览器 SVG DOM、无平台 SVG 解码器、无位图编码传输，且核心库零 `compose.material3` 依赖**。

- `:library`：对外发布的单模块库（Maven 坐标 `io.github.latias94:merman`），包含 `io.merman` 引擎 API、`io.merman.drawlist` 数据模型与 `io.merman.compose` UI 组件。
- `:shared` / `:androidApp` / `:iosApp` / `:desktopApp` / `:webApp`：共享交互式多端 Demo（内置 20 类 DrawList v1 图表预设、布局/主题切换、平移缩放与源码实时编辑）。
- 架构设计详稿见 [docs/drawlist-v1-integration-design.md](./docs/drawlist-v1-integration-design.md)。

---

## 支持平台与传输矩阵

| 平台 | Kotlin Target | 底层传输协议 | 原生 / Web 产物形态 |
| :--- | :--- | :--- | :--- |
| **Android** (`minSdk 23`) | `android` | JNI Transport v2 | `libmerman_android_jni.so` (`arm64-v8a`, `x86_64`)，随 AAR 自动打包 |
| **iOS** | `iosArm64`, `iosSimulatorArm64` | Kotlin/Native `cinterop` (C ABI v4) | 静态库 `libmerman_ffi.a`，直接内嵌于 `.klib` |
| **Desktop JVM** (JDK 17+) | `jvm` | JNA (C ABI v4) | 按宿主平台引入 `merman-native-<os>-<arch>` 动态库构件 |
| **Web (JS)** | `js(IR)` | `@JsModule` ES Interop (Transport v12) | 官方 npm 包 `@mermanjs/web-render@0.12.3` |
| **Web (Wasm)** | `wasmJs` | `@JsModule` Wasm Interop (Transport v12) | 官方 npm 包 `@mermanjs/web-render@0.12.3` |

---

## 核心功能

### 1. 原生支持 DrawList v1 全部 20 类图表族

以下 **20 类** Mermaid 图表均由 Compose `Canvas` 原生矢量绘制：

| 类别 | 支持的图表族（语法标识） |
| :--- | :--- |
| **软件工程与架构** | 流程图 (`flowchart` / `graph`)、时序图 (`sequenceDiagram`)、类图 (`classDiagram`)、状态图 (`stateDiagram` / `stateDiagram-v2`)、实体关系图 (`erDiagram`)、C4 架构图 (`C4Context` / `C4Container` / `C4Component` / `C4Dynamic` / `C4Deployment`)、智能体编排流图 (`agentflow-beta`) |
| **数据统计与分析** | 饼图 (`pie`)、柱线混合图 (`xychart-beta`)、四象限图 (`quadrantChart`)、雷达图 (`radar-beta`)、矩形树图 (`treemap-beta`) |
| **项目管理与流程** | 甘特图 (`gantt`)、时间轴 (`timeline`)、看板图 (`kanban`)、用户旅程图 (`journey`)、Git 分支演进图 (`gitGraph`) |
| **结构、语法与协议** | 协议报文图 (`packet-beta`)、语法铁路图 (`railroad-beta`)、目录树图 (`treeView-beta`) |

### 2. 宿主字体精确测量闭环

- `rememberMermanTextMeasurer()` 使用与实际绘制完全一致的 Compose `TextMeasurer` 与跨端 CSS 字体族映射（具名系统字体 + `sans-serif` / `serif` / `monospace` 回退栈）响应 Rust 布局期的测量回调，从根源消除无头估算导致的节点文字溢出或截断。

### 3. 四大布局引擎与 RaTeX 原生数学公式

- **四大布局引擎**：完整内置 `Dagre`（经典默认有向图布局）、`Shoal`（Merman 自研新一代布局，支持圆角/样条曲线与跨边界镂空）、`ELK`（大规模多层正交布局）与 `Cytoscape`（力导向布局，供 SVG 兜底图表使用）。
- **原生矢量数学公式（RaTeX）**：标签内的 LaTeX 公式（如 `$$E = mc^2$$`、`$$\sum_{i=1}^{n} x_i$$`）在 Rust 侧直接烘焙为原生矢量字形轮廓与几何路径，宿主应用无需打包任何 KaTeX 字体或 HTML 渲染器。

### 4. 完整 DrawList v1 图元、视觉特性与交互

- 支持全部 8 类绘制原语：`rect`、`circle`、`ellipse`、`polygon`、`path`（含 **SVG 2 Appendix F.6.5/F.6.6 端点参数化椭圆弧 `arcTo` 三次贝塞尔精确拟合**）、`windowedPath`（基于 `PathOperation.Difference` 的布尔镂空裁剪，用于透明背景下的 ER 空心基数环与边标签避让）、`text`、`textRuns`（含 `textLength` 水平缩放对齐）。
- 支持 `edgeLayers` 跨容器表面对比度叠层重绘、组级局部裁剪与仿射变换矩阵，以及基于硬件离屏图层（`Canvas.saveLayer`）的组透明度合成。
- 默认开启 `draw_list.expand_markers = true`，由引擎将箭头、UML 菱形/空心三角、ER 鸦爪符号精确展开为矢量路径，同时内置未展开 `markers` 表的客户端几何求解回退。
- 保留节点与分组的 `id`、`role` 及 `click` 链接 / Tooltip 元数据，支持通过 `onInteractionClick` 监听点击命中事件。

### 5. 分层 API 设计

- **高层 Compose 组件**：`MermanDiagram` + `MermanDiagramConfig`（默认保留 `dagre` 布局并自动合入经典纯文本准入底座，普通 Mermaid 代码无需手写 YAML frontmatter 即可开箱即渲染）。
- **底层无 UI 引擎**：`Merman` 单例与可复用 `MermanEngine` 实例原样透传 Options JSON v4，提供 `drawListJson`、`renderSvg`、`parseJson`、`layoutJson`、`edgeGeometryJson`、`svgPlanJson`、主题解析/导出（`resolveThemeJson` / `exportThemePresetJson`）、运行时能力目录查询以及超时/取消/工作量配额控制（`MermanOperationControl`）。

---

## 快速接入

### 1. 添加 Gradle 依赖

```kotlin
// build.gradle.kts
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("io.github.latias94:merman:<version>")
        }
        jvmMain.dependencies {
            // Desktop JVM 需按运行宿主引入对应的原生动态库构件（择一或多个）：
            // merman-native-darwin-aarch64 / merman-native-darwin-x86-64
            // merman-native-linux-aarch64  / merman-native-linux-x86-64
            // merman-native-windows-x86-64
            runtimeOnly("io.github.latias94:merman-native-darwin-aarch64:<version>")
        }
    }
}
```

### 2. 基础渲染与布局/主题配置

```kotlin
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.merman.compose.MermanDiagram
import io.merman.compose.MermanDiagramConfig
import io.merman.compose.MermanLayout

@Composable
fun DiagramScreen() {
    MermanDiagram(
        source = """
            flowchart LR
                Source["Mermaid 源码"] --> Engine["PaintScene · ${'$'}${'$'}E = mc^2${'$'}${'$'}"]
                Engine --> Canvas{"Compose Canvas"}
                click Canvas "https://github.com/Latias94/merman" "Merman"
        """.trimIndent(),
        modifier = Modifier.fillMaxSize(),
        config = MermanDiagramConfig(
            layout = MermanLayout.Auto, // 默认保持 Dagre；可切换 MermanLayout.Shoal / Elk
            theme = null,               // 支持 "default"、"dark"、"forest"、"prism"、"monograph" 等
            background = "#FFFFFF",
        ),
        onInteractionClick = { event ->
            println("Clicked group=${event.groupId}, href=${event.interaction.href}")
        },
    )
}
```

### 3. 未覆盖图表的可选 SVG 兜底回调

核心库自身不引入任何平台 WebView 或第三方 SVG 渲染库。当输入属于暂未支持 DrawList v1 的图表族（或显式启用了手绘风/富 HTML 标签）时，默认走 `errorContent`；宿主也可传入 `unsupportedFallbackContent` 按需获取同一引擎内置的 `renderSvg` 输出自行渲染：

```kotlin
MermanDiagram(
    source = "mindmap\n  root((Merman))\n    Compose\n    Rust",
    modifier = Modifier.fillMaxSize(),
    unsupportedFallbackContent = { svgFallback, _ ->
        val svgXml: String = svgFallback()
        // 交由宿主应用自选的 SVG 组件或平台视图展示 svgXml
    },
)
```

---

## 目前限制（Current Limitations）

1. **其余 14 类图表族暂未支持原生 DrawList v1**
   - 上游 Merman `v0.12.3` 共支持 34 类图表，除上述已原生支持 DrawList v1 的 **20 类**外，其余 **14 类**（`architecture`、`block`、`cynefin`、`eventModeling`、`info`、`ishikawa`、`mindmap`、`requirement`、`sankey`、`swimlane`、`usecase`、`venn`、`wardley`、`zenuml`）目前仅支持 Parity SVG 输出。
   - 直接使用 `MermanDiagram` 渲染这 14 类图表会返回准入拒绝错误（`MermanException`），需通过 `unsupportedFallbackContent`（或底层 `Merman.renderSvg` / `MermanEngine.renderSvg`）获取 SVG 字符串由宿主自行兜底。

2. **DrawList v1 采用严格准入策略（Fail-Closed Admission）**
   - **不支持富 HTML / `<foreignObject>` 标签与内嵌位图/图标字体**：`DrawList v1` 仅面向纯文本矢量排版（支持换行符与 `<br/>`）与 `$$...$$` RaTeX 数学公式。以下情况会被引擎明确拒绝而非静默忽略：
     - 在源码 frontmatter 或 `rawOptionsJson` 中显式开启 `htmlLabels: true`；
     - 标签内包含富 HTML 元素（如 `<b>`、`<img>`、自定义 DOM 样式）或被 Mermaid 词法器转义为 HTML 实体的写法（例如在 `flowchart` / `agentflow` 节点或边标签中直接书写 `&` 会产生 `&amp;` 源投影差异，建议改写为 `+` / `and`）；
     - 在 `treeView-beta` 中显式开启 `showIcons: true`（`MermanDiagramConfig.Default` 已默认设为 `false`）。
   - **仅支持 `classic` 经典几何外观**：不支持 `look: handDrawn`（Rough.js 手绘风）与 `look: neo`（依赖 CSS 滤镜/材质的新版外观）。若源码头部显式指定这两种外观，将触发准入拒绝（可通过 `unsupportedFallbackContent` 回退至 `renderSvg`）。
   - **流程图连线曲线（`curve`）受所选布局引擎约束**：
     - 默认 **`dagre` 布局**在 DrawList v1 下仅准入 `flowchart.curve: "linear"`（直线折线，`MermanDiagramConfig.Default` 已自动配置）；若在 `dagre` 下强制指定 `curve: basis` 等样条曲线会被拒绝。
     - **`elk` 布局**在 DrawList v1 下仅准入直线正交路由且需关闭跳线弧（`elk.lineHops: false`，默认已配置），不支持 `interpolate rounded` 圆角弯折。
     - 如需平滑曲线（`basis`）、圆角折线（`rounded`）或跨边框镂空连线，请将配置切换为 **`MermanLayout.Shoal`**（或在源码 frontmatter 中指定 `layout: shoal`）。

3. **聚焦图形渲染的能力裁剪**
   - 为减小移动端与桌面端原生产物体积，本库按渲染闭环裁剪了编译特性（Web 端对应轻量包 `@mermanjs/web-render`），**不包含**：
     - 编辑器静态诊断、Linter 与自动修复（`analysis` / `fixes`）；
     - 终端字符画输出（`ascii`）；
     - Rust 侧 `resvg` 位图/文档导出（`png` / `jpeg` / `pdf`）。

4. **平台目标架构与开源许可说明**
   - **iOS 架构范围**：当前构建与发布 `iosArm64`（真机）和 `iosSimulatorArm64`（Apple Silicon 模拟器），不包含旧款 Intel Mac 模拟器的 `iosX64` target。
   - **许可证提示**：本仓库代码以 `MIT OR Apache-2.0` 双许可证开源；由于默认原生编译配置与上游 `@mermanjs/web-render` 均内置了 `layout-elk` 布局引擎，分发包含 ELK 的二进制产物时请留意其上游依赖所适用的 `EPL-2.0` 许可证声明义务。

---

## 本地源码构建与测试

### 1. 初始化上游子模块与构建原生产物

首次克隆后需拉取 `external/merman` 子模块（锁定于官方 `v0.12.3` Tag）：

```shell
git submodule update --init --recursive
```

Web 端（JS / WasmJS）由 Gradle 自动从 npm 拉取官方 `@mermanjs/web-render@0.12.3`，无需本地编译 Rust Web 包。Android、iOS 与 Desktop JVM 原生产物可通过以下脚本构建（需安装 Rust `1.100.0`；Android 需安装与上游锁定的 NDK 版本）：

```shell
./prepare-android-rust.sh              # 构建 Android arm64-v8a + x86_64 JNI 动态库
./prepare-ios-rust.sh                  # 构建 iOS 真机与 Apple Silicon 模拟器静态库 (.a)
./prepare-jvm-rust.sh                  # 构建当前桌面宿主的动态库 (.dylib / .so / .dll)
./prepare-jvm-rust.sh --all            # 交叉构建当前宿主支持的全部桌面目标（需 zig + cargo-zigbuild）
```

### 2. 运行多端 Demo 与导出预览图

- **Android Demo**：`./gradlew :androidApp:assembleDebug`
- **Desktop Demo**：`./gradlew :desktopApp:run`（或热重载 `./gradlew :desktopApp:hotRun --auto`）
- **Web Demo (WasmJS)**：`./gradlew :webApp:wasmJsBrowserDevelopmentRun`
- **Web Demo (JS)**：`./gradlew :webApp:jsBrowserDevelopmentRun`
- **iOS Demo**：使用 Xcode 打开 [`iosApp`](./iosApp) 目录运行
- **批量导出 DrawList v1 全部 20 类图表 PNG 预览**：
  ```shell
  ./gradlew :desktopApp:exportV1Previews
  # 默认输出至 desktopApp/build/previews/v1/（可通过 --args="<输出目录>" 指定路径）
  ```

### 3. 运行五端自动化测试

```shell
./gradlew :library:jvmTest \
          :library:testAndroidHostTest \
          :library:iosSimulatorArm64Test \
          :library:jsBrowserTest \
          :library:wasmJsBrowserTest
```
