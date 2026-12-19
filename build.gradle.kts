plugins {
    base
    alias(libs.plugins.kotlin.jvm) apply false
}

val pluginVersion = providers.gradleProperty("pluginVersion").get()
val semVer = Regex("^(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)(?:-([0-9A-Za-z.-]+))?(?:\\+([0-9A-Za-z.-]+))?$")
require(semVer.matches(pluginVersion)) {
    "pluginVersion must use MAJOR.MINOR.PATCH, was $pluginVersion"
}

group = "org.Fluxoah"
version = pluginVersion

allprojects {
    group = rootProject.group
    version = rootProject.version
}

val distributionJars = listOf(
    "AuthGuard-$pluginVersion.jar",
    "AuthGuard-Velocity-$pluginVersion.jar"
)

tasks.register("buildAll") {
    group = "build"
    description = "Builds the universal server jar and the Velocity proxy jar."
    dependsOn(":paper:shadowJar", ":velocity:shadowJar")
    doLast {
        distributionJars.forEach { name ->
            val file = layout.buildDirectory.file("libs/$name").get().asFile
            if (!file.isFile) throw GradleException("Expected distribution jar was not produced: $file")
            println("Built ${file.absolutePath} (${file.length()} bytes)")
        }
    }
}

tasks.register("assembleDistribution") {
    group = "build"
    description = "Alias for buildAll."
    dependsOn("buildAll")
}
