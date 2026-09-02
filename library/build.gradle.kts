import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.androidLint)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.serialization)
    alias(libs.plugins.mavenPublish)
}

group = findProperty("group").toString()
version = findProperty("version").toString()

val mermanHeaderDir = rootProject.file("external/merman/crates/merman-ffi/include")
val iosNativeDir = rootProject.file("native/ios")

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

@OptIn(ExperimentalWasmDsl::class)
kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "io.merman.compose"
        compileSdk {
            version = release(37)
        }
        minSdk = 23
        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
        withHostTest {}

        androidResources.enable = true
        optimization {
            consumerKeepRules.file(file("consumer-rules.pro"))
            consumerKeepRules.publish = true
        }
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    js {
        useEsModules()
        browser()
    }

    wasmJs {
        browser()
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { target ->
        target.binaries.framework {
            baseName = "Merman"
            isStatic = true
            linkerOpts(
                "-L${iosNativeDir.resolve(target.konanTarget.name).absolutePath}",
                "-lmerman_ffi",
            )
        }
        target.compilations.getByName("main") {
            cinterops.create("merman") {
                defFile(file("src/nativeInterop/cinterop/merman.def"))
                includeDirs(mermanHeaderDir)
            }
        }
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(libs.kotlin.stdlib)
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.material3)
                implementation(libs.compose.components.resources)
                implementation(libs.compose.ui)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
            }
        }

        val skikoMain by creating {
            dependsOn(commonMain)
        }

        val jvmMain by getting {
            dependsOn(skikoMain)
            dependencies {
                implementation(libs.jna)
            }
        }

        val iosMain by getting {
            dependsOn(skikoMain)
        }

        val webMain by getting {
            // Browser targets draw through Skiko as well, so they share the Skia image decoder.
            dependsOn(skikoMain)
            dependencies {
                implementation(npm("@mermanjs/web-scene", project.version.toString()))
            }
        }

        val jvmTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
                runtimeOnly(compose.desktop.currentOs)
                runtimeOnly(project(hostDesktopNativeProjectPath()))
            }
        }

        val commonTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(
                    "org.jetbrains.compose.ui:ui-test:${libs.versions.composeMultiplatform.get()}",
                )
            }
        }

        named("androidDeviceTest") {
            dependencies {
                implementation(libs.androidx.core)
                implementation(libs.androidx.espresso.core)
                implementation(libs.androidx.runner)
                implementation(libs.androidx.testExt.junit)
                implementation(
                    "org.jetbrains.compose.ui:ui-test:${libs.versions.composeMultiplatform.get()}",
                )
            }
        }
    }
}

mapOf(
    "cinteropMermanIosArm64" to iosNativeDir.resolve("ios_arm64/libmerman_ffi.a"),
    "cinteropMermanIosSimulatorArm64" to
        iosNativeDir.resolve("ios_simulator_arm64/libmerman_ffi.a"),
).forEach { (taskName, staticLibrary) ->
    tasks.named(taskName).configure {
        // Kotlin/Native does not automatically snapshot staticLibraries declared by the .def file.
        // Track the Rust archive explicitly so a prepare-ios-rust.sh rebuild cannot leave a stale
        // archive embedded in the cinterop klib.
        inputs.file(staticLibrary)
    }
}

compose.resources {
    packageOfResClass = "io.merman.compose.resources"
}

mavenPublishing {
    publishToMavenCentral()
    if (!project.hasProperty("skipSigning")) {
        signAllPublications()
    }
    coordinates(project.group.toString(), "merman", project.version.toString())
    pom {
        val projectUrl = "https://github.com/Latias94/merman-cmp"
        val projectGitUrl = "$projectUrl.git"
        name.set("Merman Compose Multiplatform")
        description.set("Compose Multiplatform Mermaid diagram rendering powered by merman")
        url.set(projectUrl)
        licenses {
            license {
                name.set("MIT License")
                url.set("https://opensource.org/licenses/MIT")
                distribution.set("repo")
            }
            license {
                name.set("Apache License 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("repo")
            }
        }
        developers {
            developer {
                id.set("frankorz")
                name.set("Mingzhen Zhuang")
                email.set("superfrankie621@gmail.com")
            }
        }
        scm {
            url.set(projectGitUrl)
            connection.set("scm:git:git://github.com/Latias94/merman-cmp.git")
            developerConnection.set("scm:git:ssh://git@github.com/Latias94/merman-cmp.git")
        }
    }
}
