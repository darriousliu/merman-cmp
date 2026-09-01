import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.Action
import org.gradle.api.Task
import org.jetbrains.kotlin.gradle.targets.js.npm.tasks.RootPackageJsonTask
import java.io.Serializable

plugins {
    // this is necessary to avoid the plugins to be loaded multiple times
    // in each subproject's classloader
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.androidLint) apply false
    alias(libs.plugins.mavenPublish) apply false
    alias(libs.plugins.serialization) apply false
}

// Published JS/Wasm metadata keeps the real npm coordinate. Local builds resolve
// that coordinate to the package produced by prepare-web-rust.sh, because a
// checkout may target a Merman release before its npm package is publicly live.
// Both generated roots live at build/{js,wasm}, so this remains portable in yarn.lock.
val localMermanWebResolution = "link:../../library/npm/@mermanjs/web-scene"

class InjectLocalNpmResolution(
    private val dependencyName: String,
    private val resolution: String,
) : Action<Task>, Serializable {
    override fun execute(task: Task) {
        val packageJsonFile = (task as RootPackageJsonTask).rootPackageJsonFile.get().asFile
        val parsed = JsonSlurper().parse(packageJsonFile) as Map<*, *>
        val packageJson = linkedMapOf<String, Any?>().apply {
            parsed.forEach { (key, value) -> put(key.toString(), value) }
        }
        val resolutions = (packageJson["resolutions"] as? Map<*, *>)
            ?.entries
            ?.associate { (key, value) -> key.toString() to value.toString() }
            ?.toMutableMap()
            ?: linkedMapOf()
        resolutions[dependencyName] = resolution
        packageJson["resolutions"] = resolutions
        packageJsonFile.writeText(
            JsonOutput.prettyPrint(JsonOutput.toJson(packageJson)) + "\n",
        )
    }
}

tasks.withType<RootPackageJsonTask>().configureEach {
    inputs.property("localMermanWebResolution", localMermanWebResolution)
    doLast(InjectLocalNpmResolution("@mermanjs/web-scene", localMermanWebResolution))
}

data class DesktopNativeModule(
    val projectPath: String,
    val supportedHostOs: Set<String>,
)

fun currentHostOs(): String {
    val osName = System.getProperty("os.name").lowercase()
    return when {
        "mac" in osName -> "darwin"
        "linux" in osName -> "linux"
        "windows" in osName -> "windows"
        else -> error("Unsupported desktop OS: $osName")
    }
}

val desktopNativeModules = listOf(
    DesktopNativeModule(":desktop-native:darwin-aarch64", setOf("darwin")),
    DesktopNativeModule(":desktop-native:darwin-x86-64", setOf("darwin")),
    DesktopNativeModule(":desktop-native:linux-aarch64", setOf("darwin", "linux")),
    DesktopNativeModule(":desktop-native:linux-x86-64", setOf("darwin", "linux")),
    DesktopNativeModule(":desktop-native:windows-x86-64", setOf("windows")),
)

val supportedDesktopNativeModulePaths = desktopNativeModules
    .filter { currentHostOs() in it.supportedHostOs }
    .map { it.projectPath }

tasks.register("prepareSupportedDesktopNativeArtifacts") {
    group = "publishing"
    description = "Builds all desktop native artifacts supported on the current machine."
    dependsOn(supportedDesktopNativeModulePaths.map { "$it:prepareNativeArtifact" })
}

tasks.register("publishSupportedDesktopNativePublicationsToMavenLocal") {
    group = "publishing"
    description = "Publishes all desktop native libraries supported on the current machine to Maven Local."
    dependsOn(supportedDesktopNativeModulePaths.map { "$it:publishToMavenLocal" })
}

tasks.register("publishSupportedDesktopNativePublicationsToMavenCentralRepository") {
    group = "publishing"
    description = "Publishes all desktop native libraries supported on the current machine to Maven Central."
    dependsOn(supportedDesktopNativeModulePaths.map { "$it:publishAllPublicationsToMavenCentralRepository" })
}

tasks.register("publishSupportedDesktopNativePublicationsToMavenCentral") {
    group = "publishing"
    description = "Alias for publishSupportedDesktopNativePublicationsToMavenCentralRepository."
    dependsOn("publishSupportedDesktopNativePublicationsToMavenCentralRepository")
}
