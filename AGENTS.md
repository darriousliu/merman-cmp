# AGENTS.md

本文件为在 **Merman-CMP** 仓库中协作的 AI 代理与开发者提供项目上下文、构建测试命令、架构约束与变更规范。

## 项目概览

**Merman-CMP** 是面向 Compose Multiplatform 的 Mermaid 图表渲染库，覆盖 **Android**、**iOS**（`iosArm64` / `iosSimulatorArm64`）、**JVM Desktop**（macOS / Linux / Windows）、**JS** 与 **WasmJS** 五个目标平台。

- 底层复用上游 Rust 引擎 [Latias94/merman](https://github.com/Latias94/merman)（`external/merman` 子模块，Web 端使用官方 npm 包 `@mermanjs/web-render`）。
- 布局阶段回调 Compose `TextMeasurer` 测量文字，直接输出 **DrawList v1** 矢量绘制指令交由 Compose `Canvas` 绘制；未覆盖图表族可通过 `unsupportedFallbackContent` 懒加载 `renderSvg`。
- 详细架构设计见 [docs/drawlist-v1-integration-design.md](docs/drawlist-v1-integration-design.md)。

## 仓库结构

| 路径 | 职责 |
| :--- | :--- |
| `library/` | 核心 KMP 发布模块（`io.github.darriousliu:merman`）：公共 API、DrawList v1 模型与 Canvas 渲染器、五端传输桥接（Android JNI / iOS cinterop / JVM JNA / Web JS & WasmJS） |
| `desktop-native/` | 5 个 JVM 平台原生运行时模块（`darwin-aarch64`、`darwin-x86-64`、`linux-aarch64`、`linux-x86-64`、`windows-x86-64`） |
| `build-logic/` | `desktop-native` 共享 Gradle 约定插件（自动调用 `prepare-jvm-rust.sh` 并配置发布） |
| `shared/` | 跨平台示例共享 UI（`App.kt`、`MermanShowcasePresets.kt`、`ZoomableDiagram.kt`） |
| `androidApp/`、`desktopApp/`、`iosApp/`、`webApp/` | 各平台示例入口；`desktopApp` 同时提供 `ExportV1Previews.kt` 批量 PNG 预览导出 |
| `external/merman/` | 上游 Rust 引擎 Git Submodule（只读，严格锁定上游官方正式 Tag） |
| `prepare-{android,ios,jvm}-rust.sh` | 三端 Rust 原生库构建脚本（产物输出至 gitignored 目录） |
| `.github/workflows/publish.yml` | Maven Central 正式发布流水线（仅在推送 `v*` Tag 或手动 dispatch 时触发） |

## 架构约束与开发红线

1. **禁止修改上游子模块**：严禁在 `external/merman/` 内打私有补丁或提交改动；升级时仅检出上游官方发布 Tag。
2. **五端渲染能力对齐**：三端 Rust 构建脚本统一以渲染档位特征集编译（`all-diagrams,draw-list,layout-cytoscape,layout-dagre,layout-elk,layout-shoal,math,svg`），与 `@mermanjs/web-render` 对齐；公共 API（`Merman` / `MermanEngine`）须在五端保持一致。
3. **核心库零重依赖**：`:library` 保持单模块，**禁止**引入 `compose.material3`、WebView 或第三方 SVG 解码库；`MermanDiagram` 默认加载态为空，默认错误态使用 `BasicText`。
4. **配置分层清晰**：底层 `Merman` / `MermanEngine` 原样透传 `optionsJson`；面向 DrawList 准入的默认 `site_config` 与 `expand_markers` 注入只放在高层 `MermanDiagramConfig` 中。
5. **内部实现隔离**：平台 FFI/JNI/Web 桥接、JSON 工具与绑定契约统一放在 `io.merman.internal.*`，避免污染公开 API。
6. **勿提交本地原生构建产物**：`/native/`、`/library/src/androidMain/jniLibs/`、`/library/native/` 均已加入 `.gitignore`，禁止强制追踪二进制产物。

## 常用构建与测试命令

### 初始化环境与原生产物

```bash
# 1. 初始化上游子模块
git submodule update --init --recursive

# 2. 准备原生库（Android 需先配置 ANDROID_HOME 与上游锁定版本的 NDK）
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
./prepare-jvm-rust.sh
./prepare-android-rust.sh
./prepare-ios-rust.sh
```

> `:library:jvmTest` 与 `:desktopApp:*` 会自动为当前主机调用 `./prepare-jvm-rust.sh`；Android 与 iOS 需先运行对应脚本。

### 测试与验证

```bash
# JVM（核心库 + 示例逻辑）
./gradlew :library:jvmTest :shared:jvmTest

# Android（Host 单测 + Debug APK；连接真机/模拟器时再跑设备测试）
./gradlew :library:testAndroidHostTest :shared:testAndroidHostTest :androidApp:assembleDebug
./gradlew :library:connectedAndroidDeviceTest

# iOS Simulator
./gradlew :library:iosSimulatorArm64Test :shared:iosSimulatorArm64Test

# Web（JS + WasmJS，需要 Chrome）
./gradlew :library:jsBrowserTest :library:wasmJsBrowserTest

# 导出全量预设 PNG 预览（输出到 desktopApp/build/previews/v1/）
./gradlew :desktopApp:exportV1Previews
```

### 本地发布验证与 Lockfile 同步

```bash
# 发布到 Maven Local 验证（跳过 GPG 签名）
./gradlew -PskipSigning :library:publishToMavenLocal :desktop-native:darwin-aarch64:publishToMavenLocal

# 升级 @mermanjs/web-render 版本后同步 Yarn lockfile（按 Gradle 提示执行）
./gradlew :kotlinUpgradeYarnLock :kotlinWasmUpgradeYarnLock
```

## 上游版本升级清单

升级 `external/merman` 至新官方 Tag（例如 `vX.Y.Z`）时，按顺序核对并完成以下事项：

1. **升级前对照基线**：在切换子模块前，针对上游新功能与修复记录旧版本行为或复现用例，便于形成前后对照验证。
2. **工具链与协议契约核对**：
   - Rust / NDK 锁定版本：`external/merman/rust-toolchain.toml`、`external/merman/platforms/android/build-android.py --print-version ndk`
   - 绑定契约与桥接：`MermanBindingContract.kt`、`MermanNativeAbi.jvm.kt`、`MermanNativeBridge.ios.kt`、`MermanRuntimeCatalogValidator.kt`、`MermanWebBindings.kt`
   - 绘制模型与渲染：`library/src/commonMain/kotlin/io/merman/drawlist/`、`library/src/commonMain/kotlin/io/merman/compose/`
3. **版本锚点同步**：
   - `gradle.properties`（`version`）
   - `library/build.gradle.kts`（`mermanWebRenderVersion`）
   - `.github/workflows/publish.yml`（`@mermanjs/web-render` 校验与工具链版本）
   - `library/src/webTest/kotlin/io/merman/MermanWebIntegrationTest.kt`（`packageVersion` / `transportApiVersion`）
   - `shared/src/commonMain/kotlin/io/merman/App.kt`、`README.md`、`README.zh-CN.md`、`kotlin-js-store/`
4. **测试与示例补充**：固化前后对照回归测试，并在 `shared/src/commonMain/kotlin/io/merman/MermanShowcasePresets.kt` 补充对应新版本的代表性可交互示例，最后跑通全平台测试与预览导出。

## Git 与发布规范

- **默认分支**：`main`（`origin/main`）；禁止对 `main` 执行 `--force` 推送。
- **提交信息**：遵循 Conventional Commits（如 `feat(library): ...`、`fix(library): ...`、`test: ...`、`docs: ...`、`chore: ...`）。
- **严禁自动发版**：推送 `v*` Tag 会触发 `.github/workflows/publish.yml` 自动发布到 Maven Central。**未经维护者明确同意，禁止创建/推送任何 `v*` Tag，禁止触发发布工作流或执行 Maven Central 发布任务。**
