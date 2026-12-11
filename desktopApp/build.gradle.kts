import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

fun hostDesktopNativeProjectPath(): String {
    val osName = System.getProperty("os.name").lowercase()
    val normalizedArch = when (val archName = System.getProperty("os.arch").lowercase()) {
        "aarch64", "arm64" -> "aarch64"
        "x86_64", "amd64" -> "x86-64"
        else -> error("Unsupported desktop architecture: $archName")
    }

    return when {
        "mac" in osName && normalizedArch == "aarch64" ->
            ":desktop-native:darwin-aarch64"
        "mac" in osName && normalizedArch == "x86-64" ->
            ":desktop-native:darwin-x86-64"
        "linux" in osName && normalizedArch == "aarch64" ->
            ":desktop-native:linux-aarch64"
        "linux" in osName && normalizedArch == "x86-64" ->
            ":desktop-native:linux-x86-64"
        "windows" in osName && normalizedArch == "x86-64" ->
            ":desktop-native:windows-x86-64"
        else -> error("Unsupported desktop OS: $osName")
    }
}

dependencies {
    implementation(project(":library"))
    implementation(project(":shared"))
    runtimeOnly(project(hostDesktopNativeProjectPath()))

    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
}

compose.desktop {
    application {
        mainClass = "io.merman.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "io.merman"
            packageVersion = "1.0.0"
        }
    }
}

tasks.register<JavaExec>("exportV1Previews") {
    group = "verification"
    description = "Renders all 20 DrawList v1 diagram families via Compose MermanDrawListCanvas to PNG files."
    mainClass.set("io.merman.ExportV1PreviewsKt")
    classpath = sourceSets["main"].runtimeClasspath
    jvmArgs("-Djava.awt.headless=true")
}
