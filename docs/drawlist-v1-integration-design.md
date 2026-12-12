# Merman Compose Multiplatform 接入上游 DrawList v1 架构研讨文档

> **状态**：方案定稿（Approved）  
> **上游基线**：[`Latias94/merman` `v0.12.3`](https://github.com/Latias94/merman/releases/tag/v0.12.3)（2026-12-09 发布）  
> **关联议题**：[Latias94/merman#114](https://github.com/Latias94/merman/issues/114)（结构化跨平台绘制指令提案与 DrawList v1 落地跟进）  
> **目标平台**：Android、iOS（`iosArm64` / `iosSimulatorArm64`）、Desktop JVM（macOS / Linux / Windows）、Web（Kotlin/JS & Kotlin/WasmJS）

---

## 1. 背景与演进目标

### 1.1 现状回顾（私有 `Scene` 原型阶段）

在此前阶段，由于上游 `merman` 仅支持输出 SVG（以及基于 `resvg` 的服务端光栅化与终端 ASCII），缺乏可供客户端原生 Canvas 直接消费的样式已解析矢量指令，本仓库采取了**私有定制分支**的过渡方案：

1. **私有 Rust 分支**：`external/merman` 锁定在自定义提交（`48b993d4`），在 Rust 内部先渲染出 `resvg-safe` SVG，再将其二次解析投影为自定义的 `scene-json`（`MermanScene`），并在上游脚本中新增了 `compose-android-native`、`compose-ios-native`、`compose-desktop-native`、`web-scene` 四个私有 Artifact Profile。
2. **自建 npm 产物耦合**：Web 端依赖私有构建的 `@mermanjs/web-scene` 包，导致每次发布 Maven Central 前必须先自行构建并发布配套的 npm 包，且根工程需通过 `RootPackageJsonTask` 注入本地 `link:` 决议。
3. **现存资产价值**：当前仓库在 Kotlin 侧已经沉淀了质量很高的多端基础设施，包括：
   - 五端传输桥接骨架（Android JNI、iOS `cinterop`、JVM JNA、Web JS/WasmJS Promise 互操作）；
   - 基于 Compose `TextMeasurer` 的宿主文本测量器（`MermanComposeTextMeasurer`）与跨端 CSS 字体栈解析（`SceneFontMapping`）；
   - `commonMain` 中的 Compose `Canvas` 绘制管线与 Demo 缩放平移交互。

### 1.2 上游破局（DrawList v1 正式落地）

围绕 [Issue #114](https://github.com/Latias94/merman/issues/114) 的讨论，上游 `Latias94/merman` 在 `v0.12.0`–`v0.12.3` 中正式交付了端到端的 **DrawList v1**（`schemaVersion: 1`）：

- **原生中间表示直出**：上游构建了与渲染器无关的 `PaintScene` IR（ADR-0104），既可输出 `NativeCompact` SVG，也可直接导出 `DrawList v1` JSON（操作 ID `draw-list-json`），**完全省去 SVG 序列化与二次解析开销**。
- **图表族覆盖快速扩张**：从最初的 5 类扩展至 `v0.12.3` 的 **20 类图表族**（占全部 34 类 Mermaid 图表的核心多数，涵盖 Flowchart、Sequence、Class、State、ER、Kanban、Packet、QuadrantChart、XYChart、Pie、Radar、Railroad、TreeView、Treemap、Gantt、Timeline、GitGraph、Agentflow、Journey、C4）。
- **全平台绑定与官方包就绪**：上游已在 **C ABI v4**、**Android JNI v2**、**UniFFI v8**、**Web WASM Transport v12** 中全量暴露 `draw-list-json`，并将 `@mermanjs/web@0.12.3` 与 `@mermanjs/web-render@0.12.3` 正式发布至 npm。

### 1.3 本次重构的核心目标

1. **彻底去除私有 Rust Fork**：`external/merman` 切回上游官方稳定 Tag（`v0.12.3`+），零上游补丁维护成本。
2. **解除私有 npm 发布耦合**：Web（JS / WasmJS）端直接消费上游官方发布的 `@mermanjs/web*` npm 包。
3. **升级至 C ABI v4 / Options JSON v4 / DrawList v1**：完成五端桥接层、数据模型层与 Compose `Canvas` 绘制层对官方协议的完整适配。
4. **明确产品与 API 边界**：针对 DrawList v1 的准入约束（Admission Rules）、模块拆分、体积裁剪及未覆盖图表兜底策略形成清晰共识。

---

## 2. 协议对比：旧版私有 `Scene` vs 上游官方 `DrawList v1`

### 2.1 管线机制与能力边界对比

| 维度 | 现有私有 `Scene` (`scene-json`) | 上游官方 `DrawList v1` (`draw-list-json`) | 对 CMP 库架构的影响 |
| :--- | :--- | :--- | :--- |
| **生成方式** | `resvg-safe` SVG 渲染后再解析投影 | 从 `PaintScene` IR 直接导出 JSON | 性能显著提升（20 节点流程图 warm 仅 ~0.11–0.16ms），无 XML 往返开销 |
| **图表族覆盖** | 34/34（借道 SVG 管线） | **20/34**（`v0.12.3` 原生支持，持续扩展中） | 需明确剩余 14 类图表（如 Mindmap、Sankey、Block 等）的报错或降级策略 |
| **准入策略** | 宽松（HTML 标签转换后投影） | **Fail-Closed 严格准入** | 默认需配合经典外观与纯文本配置（详见 2.2 节），不支持项返回结构化错误 |
| **分组模型** | 任意深度 `PushGroup` / `PopGroup` 指令栈 | **单层有序 `groups` 数组**（每组含 `items`） | 绘制循环大幅简化，无需校验栈平衡；天然按组携带 `id`/`role`/`interaction` |
| **几何原语** | 全部退化为 `DrawPath`（无圆弧指令） | `rect` / `circle` / `ellipse` / `polygon` / `path`（**含 `arcTo`**）/ **`windowedPath`** | Compose 侧可直接调原生 `drawRoundRect`/`drawCircle`/`drawOval`，但**必须新增 SVG2 `arcTo` 椭圆弧与镂空裁剪实现** |
| **边与表面对比** | 普通路径 | **`windowedPath` 镂空窗口 + `edgeLayers` 跨容器叠层** | 支持透明背景下的空心基数环扣洞（如 ER 图）及 Shoal 边跨越容器时的对比度重绘 |
| **箭头与标记** | 内部已转路径 | 保留 `markers` 表，支持 **`expand_markers: true`** 烘焙为普通路径 | 客户端默认开启 `expand_markers: true` 即可免写 `<marker>` 几何求解器 |
| **画笔与图像** | 纯色 + 线性/径向渐变 + Base64 位图资源表 | **纯色 `fill` / `stroke`**（`alpha` 为 `0..1` 浮点），无渐变与位图资源表 | 移除跨端 `SceneImageDecoder` 位图解码负担；注意颜色 `alpha` 单位变化 |
| **文本与公式** | `DrawText`（含多行与 `ascent`/`descent`）+ 提升的 RaTeX 轮廓组 | `text` + `textRuns`（含结构化字体族、`textLength`、`reservedBounds`）+ **原生 RaTeX 矢量 `path`/`rect`** | 无需打包任何 KaTeX 字体；结构化 `DrawFontFamily` 让系统字体匹配更精准 |

### 2.2 关键陷阱：DrawList v1 的 Fail-Closed 准入与默认配置

上游 `DrawList v1` 与 `NativeCompact` 共享准入边界，**不会静默丢弃不支持的样式，而是直接报错拒绝**。有两个极易踩坑的默认行为必须在 CMP 封装层妥善处理：

1. **Mermaid 默认配置与准入条件的冲突**：
   - Mermaid 规范下，`flowchart` 默认 `htmlLabels: true` 且 Dagre 默认 `curve: basis`；`agentflow` 默认 `look: neo`。
   - 若用户仅传入最简源码 `"flowchart LR\nA --> B"` 且不传任何配置，在 Dagre 布局下会因 `htmlLabels: true` 或 `curve: basis` 被 DrawList 准入器拒绝！
   - **已定方案（分层处理，UI 默认保持 `dagre` 布局）**：
     - **底层原样透传**：`Merman.drawListJson(...)` 与 `MermanEngine.drawListJson(...)` 不做任何隐式参数注入，保持与上游一致的严格契约。
     - **高层 UI 安全准入底座**：`MermanDiagram(...)` 默认通过 `MermanDiagramConfig.Default` 合入面向原生画布的 `site_config` 与 `draw_list` 基线，**保留 Mermaid 默认的 `dagre` 布局**（不强制篡改 `layout`，同时允许调用方通过配置或源码 YAML 头显式切换至 `shoal` / `elk`）：
       ```json
       {
         "version": 4,
         "site_config": {
           "look": "classic",
           "htmlLabels": false,
           "flowchart": { "htmlLabels": false, "curve": "linear" },
           "class": { "htmlLabels": false },
           "state": { "htmlLabels": false },
           "elk": { "lineHops": false }
         },
         "draw_list": {
           "expand_markers": true
         }
       }
       ```
     - **严格模式开关**：在 `MermanDiagramConfig` 中提供 `applyCompactDefaults: Boolean = true`（设为 `false` 时关闭默认 `site_config` 注入），供需要精确复现原始配置报错的高级调用方使用。

### 2.3 绘制层核心技术难点与 Compose 实现方案

从 `MermanSceneCanvas` 升级到 `MermanDrawListCanvas` 时，绝大多数 Compose 2D 绘制与文本排版逻辑可直接复用，但需重点攻克以下 5 项新特性：

1. **SVG2 端点参数化椭圆弧（`DrawPathCommand.ArcTo`）**：
   - 上游在饼图（Pie）、雷达图、圆角路径、UML/ER 符号及 C4 图形中会发出 `arcTo(radii, xAxisRotationDeg, largeArc, clockwise, end)`。
   - Compose `androidx.compose.ui.graphics.Path` 仅提供轴对齐外接矩形的 `arcTo(rect, startAngleDegrees, sweepAngleDegrees, forceMoveTo)`，不支持带 `xAxisRotationDeg` 旋转角的 SVG 端点圆弧。
   - **实现路径**：在 `commonMain` 中按照 **SVG 2 规范 Appendix F.6.5 / F.6.6** 将端点参数转换为椭圆中心参数 `(cx, cy, rx, ry, phi, theta1, dtheta)`，再按每段不超过 $\pi/2$ 拆分为精确的三次贝塞尔曲线（`cubicTo`）写入 Compose `Path`。该算法纯数学计算、零平台差异，五端表现 100% 一致。
2. **镂空路径（`DrawItem.WindowedPath`）**：
   - `DrawClipWindow` 要求路径仅在 `frame` 矩形内可见，并**挖去**所有 `cutouts`（如边标签背景框）和 `circleCutouts`（如透明背景下的 ER 零基数空心圆环）。
   - **实现路径**：利用 Compose 全平台 `commonMain` 原生支持的布尔路径运算 `Path.op(framePath, cutoutsUnionPath, PathOperation.Difference)` 生成精确裁剪路径后调用 `clipPath(...)`（优于单纯依赖 `EvenOdd` 缠绕规则，因为多个 cutout 之间若发生几何重叠，`PathOperation.Difference` 依然完全正确，且兼容 Android `minSdk = 23` 与所有 Skiko 平台）。
3. **跨容器表面对比度叠层（`DrawEdgeLayers`）**：
   - 当 `edgeLayers.paths` 非空时，按顺序对应每个 `role == "edge"` 组内的每个 `DrawItem`：在绘制完基础路径后，立即遍历对应的 `List<DrawEdgeLayer>`，用 `edgeLayers.clips[layer.clip]` 圆角矩形做局部裁剪，并替换为 `layer.color` 重绘该路径。
4. **组级变换、裁剪顺序与半透明离屏合成（`DrawGroupEffects`）**：
   - **CTM 顺序**：`effects.clip` 定义在组的**局部坐标系**中（变换前）。因此在 Compose `DrawScope.withTransform` 中，**必须先应用 `transform(effects.transform.toComposeMatrix())`，再应用 `clipRect(effects.clip)`**，随后绘制 `group.items`。
   - **离屏透明度合成**：当 `effects.opacity < 1.0` 时，若组内图元存在填充与描边重叠，直接把透明度乘到单画笔上会导致重叠处出现双重曝光（Double-alpha）伪影。应通过 `drawIntoCanvas { canvas -> canvas.saveLayer(layerBounds, Paint().apply { alpha = groupOpacity }) ... canvas.restore() }` 启用硬件加速离屏图层合成。
5. **结构化字体栈与文本排版（`DrawText` & `DrawTextRuns`）**：
   - `DrawFontFamily` 已结构化区分 `{"kind": "named", "name": "..."}` 与 `{"kind": "generic", "name": "sans-serif" | "monospace" | ...}`，可直接对接并简化现有的 `SceneFontMapping`（Android `Typeface` + Skiko `FontMgr`）。
   - `DrawTextRuns` 支持可选 `textLength: Double?`：当存在时，先用 `TextMeasurer` 测出各 run 自然宽度总和 `measuredWidth`，若 `measuredWidth > 0` 则围绕 run 锚点施加水平缩放因子 `scaleX = textLength / measuredWidth`。
   - `DrawTextBaseline` 包含 `alphabetic`、`central`、`middle` 三种模式，继续基于绘制字体的真实 `firstBaseline` / `getLineTop(0)` / `getLineBottom(0)` 计算 `topLeft.y`。

---

## 3. 五端绑定与传输层架构方案

### 3.1 总体分层架构图

```mermaid
flowchart TD
    subgraph App["下游跨平台应用 (Android / iOS / Desktop / Web)"]
        UI["MermanDiagram() / MermanDrawListCanvas()"]
        CoreAPI["Merman / MermanEngine / MermanDrawList"]
    end

    subgraph Common["commonMain (100% 共享 Kotlin 代码)"]
        Measurer["MermanComposeTextMeasurer\n(Compose TextMeasurer 宿主测量)"]
        Parser["kotlinx.serialization\nDrawList v1 解码与校验"]
        Painter["Compose Canvas 矢量绘制器\n(含 SVG2 Arc 拟合、WindowedPath 镂空、SaveLayer)"]
    end

    subgraph Bridges["平台传输桥接层 (expect / actual)"]
        AndroidBridge["androidMain\nJNI Transport v2"]
        IosBridge["iosMain (skikoMain)\nKotlin/Native cinterop\nC ABI v4"]
        JvmBridge["jvmMain (skikoMain)\nJNA Structure/Callback\nC ABI v4"]
        WebBridge["webMain (jsMain + wasmJsMain)\n@JsModule ES Interop\nWeb Transport v12"]
    end

    subgraph Artifacts["上游 Latias94/merman (v0.12.3+) 原生/WASM 产物"]
        AndroidSo["libmerman_android_jni.so\n(arm64-v8a, x86_64)"]
        IosStatic["libmerman_ffi.a\n(ios_arm64, ios_simulator_arm64)"]
        JvmDyn["libmerman_ffi.{dylib,so,dll}\n(darwin/linux arm64+x64, win x64)"]
        WebNpm["@mermanjs/web-render@0.12.3\n(官方轻量渲染 npm 包 + merman_wasm_bg.wasm)"]
    end

    UI --> CoreAPI
    UI --> Measurer
    UI --> Painter
    CoreAPI --> Parser
    CoreAPI --> AndroidBridge
    CoreAPI --> IosBridge
    CoreAPI --> JvmBridge
    CoreAPI --> WebBridge
    Measurer -. "同步测量回调 (Protocol v1)" .-> AndroidBridge
    Measurer -. "同步测量回调 (Protocol v1)" .-> IosBridge
    Measurer -. "同步测量回调 (Protocol v1)" .-> JvmBridge
    Measurer -. "同步测量回调 (Protocol v1)" .-> WebBridge
    AndroidBridge --> AndroidSo
    IosBridge --> IosStatic
    JvmBridge --> JvmDyn
    WebBridge --> WebNpm
```

### 3.2 各平台传输技术选型对比

#### (1) Android 平台
| 候选方案 | 实现机制 | 优势 | 劣势 | 结论 |
| :--- | :--- | :--- | :--- | :--- |
| **方案 A1：JNI Transport v2** | 编译上游 `crates/merman-android-jni`，生成 `libmerman_android_jni.so` 打入 AAR `jniLibs` | 零第三方依赖（无需 JNA）、调用开销最低、上游已完成 Android 15+ **16KB Page Size ELF 对齐**验证及 API 23+ `finalize` GC 保活处理，且与现有 `androidMain` 代码高度同构 | 与 JVM 端不共用 JNA 代码 | **推荐采用** |
| **方案 A2：C ABI v4 + JNA** | 编译 `merman-ffi`，与 `jvmMain` 共享 JNA 调用层 | Android 与 JVM 桥接代码合一 | 需额外引入 `jna.aar` 增加包体积与反射开销，回调封送性能弱于原生 JNI | 不采用 |

#### (2) iOS 平台（`iosArm64`、`iosSimulatorArm64`，可选 `iosX64`）
| 候选方案 | 实现机制 | 优势 | 劣势 | 结论 |
| :--- | :--- | :--- | :--- | :--- |
| **方案 I1：`cinterop` + C ABI v4 静态库** | 编译 `merman-ffi` 生成 `libmerman_ffi.a`，通过 `merman.def` (`staticLibraries`) 直接内嵌至 KMP `.klib` | **下游体验最佳**：宿主的 iOS App 仅需常规接入 KMP Umbrella Framework，**无需在 Xcode 额外配置 SwiftPM 或手动拖入 XCFramework**；现有 `MermanNativeBridge.ios.kt` 仅需从 ABI v3 升级常量与操作码至 ABI v4 | 需要构建静态库 `.a` | **推荐采用** |
| **方案 I2：复用上游 `Merman.xcframework`** | 对接上游发布的 SwiftPM / UniFFI 动态或静态 XCFramework | 可直接下载上游 GitHub Release 产物 | 上游 XCFramework 基于 `merman-uniffi`（RustBuffer ABI）而非 `merman.h` C ABI；且外部 XCFramework 无法内嵌进单 Maven `.klib` 自动传递链接 | 不采用 |

> **补充细节**：若无需支持 Intel Mac 上的旧版 x86_64 iOS 模拟器，维持当前 `iosArm64` + `iosSimulatorArm64` 即可；如需覆盖老旧 Intel Mac CI，可在 `prepare-ios-rust.sh` 与 `library/build.gradle.kts` 中顺带增加 `iosX64`（`x86_64-apple-ios`，上游已完整支持该 target）。

#### (3) Desktop JVM 平台（macOS / Linux / Windows）
| 候选方案 | 实现机制 | 优势 | 劣势 | 结论 |
| :--- | :--- | :--- | :--- | :--- |
| **方案 J1：JNA + C ABI v4 + 分平台运行时包** | 主库通过 JNA 加载 `/META-INF/merman/native/<os>-<arch>/` 下的动态库；按宿主拆分为 5 个 `merman-native-*` Maven 构件 | 兼容 **JDK 17+**（无需下游开启 `--enable-native-access`）；按平台按需引入，避免单胖包膨胀；现有 `MermanNativeAbi.jvm.kt` 已非常完善，升级 ABI v4 改动极小 | 引入 `net.java.dev.jna:jna` 依赖；每次文本测量回调经过 JNA `Callback` 封送 | **推荐采用** |
| **方案 J2：JDK 22+ Panama FFM API** | 使用 `java.lang.foreign.Linker` 直连 C ABI v4 | 零第三方依赖、接近 JNI 原生性能 | 强制要求下游应用升级至 **JDK 22+** 并配置 JVM 启动参数 `--enable-native-access` | 暂不作为主路径（未来可做 Multi-Release JAR 扩展） |

#### (4) Web 平台（Kotlin/JS 与 Kotlin/WasmJS）
| 候选方案 | 实现机制 | 优势 | 劣势 | 结论 |
| :--- | :--- | :--- | :--- | :--- |
| **方案 W1：`webMain` 共享 `@JsModule` 对接上游官方 `@mermanjs/web-render`** | `jsMain` 与 `wasmJsMain` 共享 `webMain` 中的 external 声明，依赖官方 `@mermanjs/web-render@0.12.3`，调用 `initMerman()`、`drawListJson*` 与 `renderSvg*` | **彻底免除本地 WASM 构建与私有 npm 发布**！Kotlin/JS 与 Kotlin/WasmJS 在浏览器中同处 JS Realm，共用一套桥接代码；同时原生暴露 `renderSvg`，与 Native 三端兜底能力完全对齐 | 跨 JS <-> Wasm 边界传递一次 DrawList JSON 字符串与测量回调对象 | **已选定** |
| **方案 W2：Kotlin/WasmJS 直连 `merman-wasi`** | 在浏览器中自行实例化 `wasm32-wasip1` Reactor 并手写线性内存分配读写 | 不依赖 `wasm-bindgen` JS 胶水 | Kotlin/Wasm (`wasm-gc`) 与 Rust 线性内存模块无法静态合并，仍需 JS 桥接内存拷贝，且上游 `sdk-wasi-*` 甚至未默认开启 `draw-list` 和宿主回调 ABI | 不采用 |

---

## 4. Rust 产物构建与分发策略研讨

在确定五端传输机制后，**“Native / WASM 二进制产物从哪里来”** 是决定开发体验与 CI 复杂度的关键问题。我们对比以下三条路线：

### 4.1 三种产物获取路线对比

| 路线 | 具体做法 | 核心优势 | 核心短板 / 阻塞点 |
| :--- | :--- | :--- | :--- |
| **路线 A：纯预编译产物消费**<br>*(Zero-Rust Build)* | Web 用 npm 官方包；Android 从上游 Release 下载 `merman-android-v0.12.3.aar` 提取 `.so`；JVM 下载 `merman-flutter-native-0.12.3-*.gz` | 本地开发与 CI **完全不需要安装 Rust / NDK / Zig**，构建极快 | **存在两个硬伤**：<br>1. **iOS 缺静态库**：上游 Release 的 `flutter-ios` 为动态库，`apple` 为 UniFFI XCFramework，无现成 `libmerman_ffi.a` 供 `cinterop` 静态归档。<br>2. **五端能力不一致**：上游 `v0.12.3` 的 `web-render` 开启了 `layout-shoal`，但 `android-native` 和 `flutter-*-native` 预编译包**尚未开启 `layout-shoal`**，且捆绑了渲染无关的 `analysis`/`ascii`/`fixes` 增大移动端体积。 |
| **路线 B：全量源码构建**<br>*(现状模式)* | 五端全部从 `external/merman` Submodule 本地调用 Cargo + `wasm-pack` 构建，Web 继续注入本地 npm 包 | 100% 掌控所有平台的 Cargo Feature 集合 | Web 端仍需维护 `wasm-pack` / Node 构建链与 npm 包发布顺序约束，完全没享受到上游已发布 npm 包的红利。 |
| **路线 C：Web 官方 npm + Native 无修改上游 Tag 源码构建**<br>*(已选定混合路线)* | **Web 端**：直接依赖 npm 上的 `@mermanjs/web-render@0.12.3`；<br>**Android / iOS / JVM 端**：`external/merman` 指向无修改的上游 `v0.12.3` Tag，由 `prepare-{android,ios,jvm}-rust.sh` 按统一渲染 Feature 集执行 `cargo build` / `cargo-zigbuild` | 1. **零 Fork 维护 + 零自建 npm 发布**：删除 `prepare-web-rust.sh` 与 `RootPackageJsonTask` hack。<br>2. **完美产出 iOS `libmerman_ffi.a`** 内嵌 `.klib`。<br>3. **五端能力 100% 对齐**：Native 三端与 `@mermanjs/web-render` 启用完全一致的 8 项渲染 Feature（含四大布局与 `math`），剔除 `analysis`/`ascii`/`fixes` 缩减 APK/IPA 体积！ | Native 库维护者或发版 CI 仍需 Rust + NDK + Xcode + Zig 环境（普通下游使用者通过 Maven Central 消费预编译好的 KMP 包，完全无感知）。 |

> **实施结论**：采用 **路线 C（混合路线）**。日常本地开发可进一步支持从 GitHub Release / CI Artifact 下载预构建 Native 缓存包，仅在升级上游 Merman 版本或发版 CI 时执行 `prepare-*-rust.sh`。

### 4.2 Native 编译 Cargo Features 闭包选型

上游 `v0.12.3` 对 Feature 闭包做了精细解耦（参见上游 `SCENARIO_TIERS.md`）。对比三档候选后，本项目选定 **档位 1（聚焦图表渲染 + 保留四大布局 + `math`）**：

| 配置档位 | Cargo Features (`--no-default-features`) | Web 对应 npm 包 | 结论与取舍说明 |
| :--- | :--- | :--- | :--- |
| **档位 1：完整渲染档（已选定）** | `all-diagrams`, `draw-list`, `svg`, `math`, `layout-dagre`, `layout-elk`, `layout-cytoscape`, `layout-shoal` | `@mermanjs/web-render` | **与 `@mermanjs/web-render` 8 项 Feature 完全一致**！支持全部 20 类 DrawList 原生渲染 + RaTeX 数学公式 + 四大布局引擎（Dagre / ELK / Cytoscape / Shoal）+ 全部 34 类图表的 `renderSvg` 兜底；剔除编辑器 Linter（`analysis`/`fixes`）、终端 `ascii` 及服务端光栅化（`png`/`jpeg`/`pdf`），显著降低包体积。*（注：分发说明中需按规范保留 `merman-layout-elk` 的 EPL-2.0 第三方许可证声明。）* |
| **档位 2：全量 SDK 档（不采用）** | 在档位 1 基础上增加 `analysis`, `ascii`, `fixes` | `@mermanjs/web` | 引入编辑器语法树与字符画管线，对跨端图形组件属于冗余体积负担。 |
| **档位 3：无 ELK 极简档（不采用）** | 去掉 `layout-elk` 与 `layout-cytoscape` | 需自建或接受与 Web 不一致 | 会导致显式声明 `layout: elk` 的大型架构图及 `mindmap` 的 SVG 兜底在 Native 端不可用，破坏五端一致性。 |

---

## 5. 模块结构、公共 API 与扩展能力设计

### 5.1 模块结构、依赖精简与底层 API 收敛

1. **维持单模块 `:library`，移除 `compose.material3` 依赖**：
   - 保持单一 Maven 发布构件 `io.github.darriousliu:merman`（外加 JVM 分平台 `merman-native-*` 运行时包），降低下游接入心智负担。
   - 从 `library/build.gradle.kts` 中**移除 `compose.material3` 依赖**，仅依赖 `compose.runtime`、`compose.ui`、`compose.foundation`。`MermanDiagram` 默认 `loadingContent` 置为空实现 `{}`，`errorContent` 采用 `androidx.compose.foundation.text.BasicText` 轻量展示错误信息，彻底消除 Material3 Alpha 版本冲突。
2. **底层 `Merman` / `MermanEngine` 公共 API 按渲染档位收敛**：
   - 由于五端二进制统一聚焦渲染（均不包含 `analysis`/`fixes`/`ascii`/`png`/`jpeg`/`pdf`），同步清理旧版遗留的不可用空壳方法（`renderAscii`、`analyzeJson`、`analysisFactsJson`、`analyzeDocument*`、`validateJson`、`renderPng*`、`renderJpeg*`、`renderPdf*`、`asciiCapabilitiesJson`、`lintRuleCatalogJson`）。
   - 五端统一暴露真正可用的核心渲染与元数据方法：
     - 渲染与几何输出：`drawListJson`、`renderSvg`、`layoutJson`、`edgeGeometryJson`、`svgPlanJson`、`parseJson`（及通用 `execute` 入口）；
     - 主题与运行时目录：`supportedDiagramsJson`、`diagramFamilyCapabilitiesJson`、`supportedThemesJson`、`themeCatalogJson`、`presentationCatalogJson`、`runtimeCatalogJson`、`metadataJson`（及 `resolveThemeJson` / `exportThemePresetJson`）。
   - 相较于旧版 `@mermanjs/web-scene` 在 Web 端无法输出 SVG，切换至 `@mermanjs/web-render@0.12.3` 后，**Web 端也完整具备带宿主测量的 `renderSvg` 能力**，五端 API 行为完全对齐。

### 5.2 高层 Compose API 与交互增强设计

利用 `DrawList v1` 原生携带的元数据与布局信息，建议将高层 UI 组件打磨如下：

```kotlin
@Composable
fun MermanDiagram(
    source: String,
    modifier: Modifier = Modifier,
    config: MermanDiagramConfig = MermanDiagramConfig.Default,
    onInteractionClick: ((DrawGroupInteractionEvent) -> Unit)? = null,
    loadingContent: @Composable () -> Unit = {},
    errorContent: @Composable (MermanException) -> Unit = { /* BasicText */ },
    unsupportedFallbackContent: (@Composable (svgFallback: () -> String, error: MermanException) -> Unit)? = null,
)
```

1. **类型安全的 `MermanDiagramConfig`**：
   - 封装常用选项：`theme`（内置预设如 `"prism"` / `"monograph"` / `"default"` 或 Theme v2 JSON）、`layout`（默认 `Auto` 保持 Mermaid 经典 `dagre` 行为，也可显式指定 `Dagre` / `Shoal` / `Elk`）、`background`、`nativeMathFallback`（`Strict` / `SourceText` / `Drop`）、`applyCompactDefaults: Boolean = true`（自动注入经典纯文本准入 `site_config` 与 `expand_markers: true`），同时保留 `rawOptionsJson` 逃生口。
2. **原生点击与 Tooltip 命中测试（Hit-Testing）**：
   - `DrawList v1` 的每个 `DrawGroup` 均带有语义化的 `id`、`role` 与 `interaction(href, target, tooltip)`。
   - 在解码阶段为含有 `interaction`（或所有 `node`/`edge`）的 `DrawGroup` 预计算其在图表坐标系下的包围盒（结合 `effects.transform`），配合视口缩放矩阵即可在 `pointerInput` 中实现零开销的点击跳转与悬停 Tooltip 回调！
3. **未覆盖 14 类图表 / 富文本图表的优雅逃生口（`unsupportedFallbackContent`）**：
   - 由于上游 `merman-ffi` 和 `merman-android-jni` 中 `draw-list` feature 本身就依赖并启用了 `svg` capability（`draw-list = ["svg", ...]`），同一份二进制产物**零额外体积成本即具备全 34 类图表的 `renderSvg` 能力**。
   - 核心库坚持**零 WebView、零第三方 SVG 解析库**的纯净原则；但当遇到尚未支持 DrawList v1 的图表族（如 `mindmap`、`sankey`）导致准入报错时，若宿主传入了 `unsupportedFallbackContent`，可通过懒加载回调 `svgFallback()` 从同一引擎拿到 SVG 字符串交由业务方自行决定如何展示。

### 5.3 宿主文本测量（`MermanComposeTextMeasurer`）核对与优化

经核对上游 `crates/merman-ffi/include/merman_text_measurement_abi.h`：
- **协议完全兼容**：`MERMAN_TEXT_MEASUREMENT_PROTOCOL_VERSION` 仍为 `1`，全部 23 项 `MermanTextMeasurementOperation`（`0..22`）及 4 种 `ResultKind`（`0..3`）没有任何破坏性变更，现有 JNI / `cinterop` / JNA / Web 四套测量回调桥接可**直接复用**！
- **两项体验优化建议**：
  1. **引擎复用与避免频繁重建**：当前 `MermanDiagram` 在每次 `source` 变化时都在 `LaunchedEffect` 内新建并销毁一次 `MermanEngine`。建议改为按 `(config.engineBaselineOptions, textMeasurer)` 维度 `remember` 并复用 `MermanEngine`（在 `DisposableEffect` 中安全关闭），编辑态实时预览性能可提升数倍。
  2. **`reservedBounds` 对齐验证**：`DrawList v1` 在 `DrawText` / `DrawTextRuns` 上新增了布局预留框 `reservedBounds: DrawBox?`，可在测试集中自动断言 Compose 实际排版出的 `TextLayoutResult.size` 与 `reservedBounds` 的偏差，确保多平台字体回退下永不出现文字溢出节点框的问题。

---

## 6. 基于当前代码库的迁移改造清单

若确认采用上述推荐方案，可按以下 4 个阶段平滑推进，充分复用现有代码：

### Phase 1：上游基线切换与构建脚本精简
1. 将 `.gitmodules` 与 `external/merman` 更新至上游官方 `Latias94/merman` 的 `v0.12.3` Tag。
2. 更新 `prepare-android-rust.sh`、`prepare-ios-rust.sh`、`prepare-jvm-rust.sh`：移除对私有 `compose-*-native` Profile 的校验，改为直接通过 `cargo build` / `cargo-zigbuild` 按选定 Feature 集编译 `merman-android-jni` 与 `merman-ffi`。
3. **移除 Web 私有构建链**：删除 `prepare-web-rust.sh`、删除根 `build.gradle.kts` 中的 `InjectLocalNpmResolution`，在 `library/build.gradle.kts` 中移除 `compose.material3` 依赖并在 `webMain` 中改为依赖官方 `@mermanjs/web-render:0.12.3`，同时移除 `.github/workflows/publish.yml` 中关于 `@mermanjs/web-scene` 的前置检查。

### Phase 2：五端 FFI / WASM 桥接层升级（ABI v3 -> v4，Options v2 -> v4）
1. 同步契约定义 `MermanBindingContract.kt`（更新 Options Schema 版本至 `4`，新增 `draw-list-json`、`edge-geometry-json`、`resolve-theme`、`export-theme-preset` 操作定义）。
2. **iOS (`MermanNativeBridge.ios.kt`) & JVM (`MermanNativeAbi.jvm.kt`)**：
   - `NATIVE_ABI_VERSION` 由 `3` 升至 `4`；
   - `NATIVE_MINIMUM_PREFIX_LAYOUT_DIGEST` 更新为 `sha256:625a760f4d5514b346e13e514c3095e202eb718497c410634d7c5bfd3e1fdce2`；
   - 更新操作码映射表（`MERMAN_NATIVE_OPERATION_DRAW_LIST_JSON = 20`），移除旧版 `1..14` 连续区间硬编码断言。
3. **Android (`Merman.android.kt` / `MermanEngine.android.kt`)**：对齐上游 `platforms/android` 最新实现，替换 `renderSceneJson` 为 `drawListJson`，同步 `AtomicLong` + `finalize` 监视器防提前 GC 保护。
4. **Web (`MermanWebBindings.kt`)**：`@JsModule` 切换至 `@mermanjs/web-render`（Web Transport v12），对接 `drawListJson` / `drawListJsonWithTextMeasurer` 与 `renderSvg` / `renderSvgWithTextMeasurer`。

### Phase 3：`DrawList v1` 数据模型与 Compose Canvas 渲染器实现
1. 新增 `io.merman.drawlist` 包（替代旧 `io.merman.scene`），按 `crates/merman-render-core/src/paint_scene/draw_list.rs` 完整建模 `MermanDrawList`、`DrawGroup`、`DrawItem`（8 种变体）、`DrawEdgeLayers`、`DrawMarker` 等并编写严格单元测试。
2. 实现 `SvgArcConverter.kt`（SVG2 F.6.5/F.6.6 椭圆弧转三次贝塞尔段）。
3. 实现 `MermanDrawListCanvas.kt`（支持 8 种图元、`PathOperation.Difference` 镂空窗口、`edgeLayers` 叠层、`saveLayer` 组透明度合成、结构化字体族映射与 `textLength` 缩放）及默认准入配置合成器。
4. 移除不再需要的位图资源解码器 `SceneImageDecoder.*`。

### Phase 4：五端联调验证与 Demo 更新
1. 更新 `:shared` 跨平台 Demo，内置覆盖 20 类已支持图表族、Shoal/ELK/Dagre 布局切换、Theme v2 主题切换（`prism`、`monograph`、`gruvbox` 等）及 RaTeX 数学公式的交互示例。
2. 跑通 Android Host/Device Test、JVM Test、iOS Simulator Test、JS & WasmJS Headless Browser Test。

---

## 7. 已敲定的架构决策汇总

经过研讨确认，本次重构按以下 5 项定稿结论执行：

| 决策项 | 已敲定结论 | 关键工程约束 |
| :--- | :--- | :--- |
| **1. 能力定位与体积裁剪** | **聚焦图表渲染 + 保留四大布局 + `math`** | Web 依赖官方 `@mermanjs/web-render@0.12.3`；Native 三端按 `all-diagrams, draw-list, svg, math, layout-dagre, layout-elk, layout-cytoscape, layout-shoal` 编译，剔除 `analysis`/`fixes`/`ascii`/`png`/`jpeg`/`pdf` 并收敛底层不可用 API。 |
| **2. 默认准入配置策略** | **底层原样透传 + UI 层默认保持 `dagre` 注入安全底座** | `Merman` / `MermanEngine` 原样透传 `optionsJson`；`MermanDiagram` 默认保持 `dagre` 布局，自动在 `site_config` 合入 `look: "classic"`、`htmlLabels: false`、`flowchart: { htmlLabels: false, curve: "linear" }`、`class/state.htmlLabels: false`、`elk.lineHops: false` 及 `draw_list.expand_markers: true`。 |
| **3. 模块结构与 UI 依赖** | **维持单模块 `:library`，移除 `compose.material3` 依赖** | 保持 Maven 坐标 `io.github.darriousliu:merman`，仅依赖 `compose.runtime` / `compose.ui` / `compose.foundation`，默认态用空加载与 `BasicText` 错误提示。 |
| **4. 未覆盖 14 类图表处理** | **默认走 `errorContent` + 可选 `unsupportedFallbackContent` 回调** | 核心库绝不引入平台 WebView 或第三方 SVG 解析器；准入失败时允许宿主通过懒加载回调在全部五端获取同一引擎输出的 `renderSvg` 字符串自行兜底。 |
| **5. iOS 目标架构范围** | **维持 `iosArm64` + `iosSimulatorArm64`** | 通过 `cinterop` 将 `libmerman_ffi.a` 静态归档进 `.klib`，宿主 iOS App 零额外 XCFramework 配置。 |
