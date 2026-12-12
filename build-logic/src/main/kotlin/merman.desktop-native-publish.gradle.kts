import com.vanniktech.maven.publish.MavenPublishBaseExtension
import io.merman.buildlogic.MermanDesktopNativeExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("com.vanniktech.maven.publish")
}

group = findProperty("group").toString()
version = findProperty("version").toString()

extensions.configure<KotlinJvmProjectExtension> {
    jvmToolchain(17)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

val mermanDesktopNative = extensions.create<MermanDesktopNativeExtension>("mermanDesktopNative")
mermanDesktopNative.supportedHostOs.convention(emptySet())

fun currentHostOs(): String {
    val osName = System.getProperty("os.name").lowercase()
    return when {
        "mac" in osName -> "darwin"
        "linux" in osName -> "linux"
        "windows" in osName -> "windows"
        else -> error("Unsupported desktop OS: $osName")
    }
}

fun Project.bashExecutable(): String {
    if (currentHostOs() != "windows") return "bash"

    val candidates = listOf(
        file("C:/Program Files/Git/bin/bash.exe"),
        file("C:/Program Files/Git/usr/bin/bash.exe"),
    )

    return candidates.firstOrNull { it.exists() }?.absolutePath
        ?: error("Git Bash was not found. Expected one of: ${candidates.joinToString { it.absolutePath }}")
}

afterEvaluate {
    val nativeTarget = mermanDesktopNative.nativeTarget.orNull
        ?: error("mermanDesktopNative.nativeTarget must be configured for $path")
    val nativeFileName = mermanDesktopNative.nativeFileName.orNull
        ?: error("mermanDesktopNative.nativeFileName must be configured for $path")
    val artifactId = mermanDesktopNative.artifactId.orNull
        ?: error("mermanDesktopNative.artifactId must be configured for $path")
    val supportedHostOs = mermanDesktopNative.supportedHostOs.get()
    val isSupportedHost = currentHostOs() in supportedHostOs
    val nativeFile = rootProject.file("library/native/$nativeTarget/$nativeFileName")

    val commonPom = Action<MavenPom> {
        val repository = providers.gradleProperty("mermanGithubRepository").get()
        val projectUrl = "https://github.com/$repository"
        name.set("Merman Desktop Native ($nativeTarget)")
        description.set("Compose Multiplatform Mermaid diagram rendering powered by merman ($nativeTarget native library)")
        url.set(projectUrl)
        licenses {
            license {
                name.set("MIT License")
                url.set("https://opensource.org/licenses/MIT")
            }
            license {
                name.set("Apache License 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
            }
        }
        developers {
            developer {
                name.set("Merman-CMP Contributors")
                url.set(projectUrl)
            }
        }
        scm {
            url.set("$projectUrl.git")
            connection.set("scm:git:git://github.com/$repository.git")
            developerConnection.set("scm:git:ssh://git@github.com/$repository.git")
        }
    }

    val prepareNativeArtifact = tasks.register<Exec>("prepareNativeArtifact") {
        group = "build"
        description = "Builds the $nativeTarget desktop native artifact."
        onlyIf { isSupportedHost }
        workingDir(rootProject.rootDir)
        commandLine(bashExecutable(), "./prepare-jvm-rust.sh", nativeTarget)
    }

    val verifyNativeArtifact = tasks.register("verifyNativeArtifact") {
        group = "verification"
        description = "Verifies the $nativeTarget desktop native artifact."
        onlyIf { isSupportedHost }
        dependsOn(prepareNativeArtifact)
        doLast {
            check(nativeFile.exists()) {
                "Missing desktop native library: ${nativeFile.absolutePath}. Run prepare-jvm-rust.sh $nativeTarget before building or publishing."
            }
            check(nativeFile.length() > 0L) {
                "Desktop native library is empty: ${nativeFile.absolutePath}. Rebuild with prepare-jvm-rust.sh $nativeTarget before building or publishing."
            }
        }
    }

    tasks.named<ProcessResources>("processResources") {
        dependsOn(verifyNativeArtifact)
        from(nativeFile) {
            into("META-INF/merman/native/$nativeTarget")
        }
    }

    if (!isSupportedHost) {
        tasks.configureEach {
            if (
                name == "prepareNativeArtifact" ||
                name == "verifyNativeArtifact" ||
                name == "processResources" ||
                name == "classes" ||
                name == "jar" ||
                name == "sourcesJar" ||
                name == "javadoc" ||
                name == "javadocJar" ||
                name.startsWith("generateMetadataFileFor") ||
                name.startsWith("generatePomFileFor") ||
                name.startsWith("sign") ||
                name.startsWith("publish")
            ) {
                enabled = false
            }
        }
    }

    configure<MavenPublishBaseExtension> {
        publishToMavenCentral()
        if (!project.hasProperty("skipSigning")) {
            signAllPublications()
        }
        coordinates(project.group.toString(), artifactId, project.version.toString())
        pom(commonPom)
    }
}
