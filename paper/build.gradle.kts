import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.attributes.java.TargetJvmVersion

plugins {
    id("authguard.kotlin-common")
    alias(libs.plugins.shadow)
}

val bcprov = files(rootProject.layout.projectDirectory.file("libs/bcprov-jdk18on-1.81.jar"))
val sqlite = files(rootProject.layout.projectDirectory.file("libs/sqlite-jdbc-3.49.1.0.jar"))

dependencies {
    implementation(project(":common"))
    implementation(project(":api:paper-api"))
    implementation(libs.kotlin.stdlib)
    implementation(bcprov)
    implementation(sqlite)

    // Compile the shipped jar against the most restrictive Bukkit floor. Newer
    // Paper/Purpur/Folia APIs are checked by the compatibility source sets below.
    compileOnly(libs.spigot.api)
    compileOnly(libs.jetbrains.annotations)

    testImplementation(libs.mockbukkit)
    testImplementation(libs.junit.jupiter)
    testImplementation(bcprov)
    testImplementation(sqlite)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.processResources {
    filesMatching("plugin.yml") {
        expand(
            "version" to project.version.toString(),
            "apiVersion" to "1.21",
            "foliaSupported" to "true"
        )
    }
}

tasks.named<ShadowJar>("shadowJar") {
    archiveFileName.set("AuthGuard-${project.version}.jar")
    destinationDirectory.set(rootProject.layout.buildDirectory.dir("libs"))
    mergeServiceFiles()
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF")
    manifest {
        attributes(
            "Implementation-Title" to "AuthGuard",
            "Implementation-Version" to project.version.toString()
        )
    }
}

tasks.named("build") {
    dependsOn("shadowJar")
}

// ---------------------------------------------------------------------------
// Compatibility compilation
// ---------------------------------------------------------------------------
// The main source set compiles against Spigot 1.21 (the API floor). These extra
// source sets compile the exact same Paper sources against each supported
// Paper, Spigot, Purpur and Folia artifact so a removed or changed method is
// caught before release.
// ---------------------------------------------------------------------------

data class CompatTarget(val key: String, val platform: String, val coordinate: String)

val compatTargets = listOf(
    CompatTarget("paper12111", "paper", "io.papermc.paper:paper-api:${libs.versions.paper.v12111.get()}"),
    CompatTarget("paper2612", "paper", "io.papermc.paper:paper-api:${libs.versions.paper.v2612.get()}"),
    CompatTarget("paper262", "paper", "io.papermc.paper:paper-api:${libs.versions.paper.v262.get()}"),
    CompatTarget("paper263", "paper", "io.papermc.paper:paper-api:${libs.versions.paper.v263.get()}"),
    CompatTarget("purpur2612", "purpur", "org.purpurmc.purpur:purpur-api:${libs.versions.purpur.v2612.get()}"),
    CompatTarget("purpur262", "purpur", "org.purpurmc.purpur:purpur-api:${libs.versions.purpur.v262.get()}"),
    CompatTarget("purpur263", "purpur", "org.purpurmc.purpur:purpur-api:${libs.versions.purpur.v263.get()}"),
    CompatTarget("folia12111", "folia", "dev.folia:folia-api:${libs.versions.folia.v12111.get()}"),
    CompatTarget("folia2612", "folia", "dev.folia:folia-api:${libs.versions.folia.v2612.get()}"),
    CompatTarget("folia262", "folia", "dev.folia:folia-api:${libs.versions.folia.v262.get()}"),
    CompatTarget("folia263", "folia", "dev.folia:folia-api:${libs.versions.folia.v263.get()}")
)

fun compatTaskName(target: CompatTarget): String =
    "compile" + target.key.replaceFirstChar { it.uppercase() } + "Kotlin"

val compatTasksByPlatform = mutableMapOf<String, MutableList<String>>()

compatTargets.forEach { target ->
    val apiConfig = configurations.create("${target.key}Api") {
        isCanBeConsumed = false
        isCanBeResolved = false
    }
    dependencies.add(apiConfig.name, target.coordinate)

    val sourceSet = sourceSets.create(target.key) {
        kotlin.srcDirs("src/main/kotlin")
    }
    val depsConfigName = sourceSet.implementationConfigurationName
    dependencies.add(depsConfigName, project(":common"))
    dependencies.add(depsConfigName, project(":api:paper-api"))
    dependencies.add(depsConfigName, libs.kotlin.stdlib.get())
    dependencies.add(depsConfigName, libs.jetbrains.annotations.get())
    configurations.named(sourceSet.compileClasspathConfigurationName) {
        extendsFrom(apiConfig)
        // 26.x API artifacts are published as Java 25 libraries. The shipped
        // bytecode still targets 21; only the compatibility compile reads them.
        attributes {
            attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
        }
    }

    tasks.named(compatTaskName(target)) {
        dependsOn(":common:classes", ":api:paper-api:classes")
    }

    compatTasksByPlatform.getOrPut(target.platform) { mutableListOf() }.add(compatTaskName(target))
}

tasks.register("compilePaperApi") {
    group = "verification"
    description = "Compiles the server sources against every supported Paper API."
    dependsOn(compatTasksByPlatform["paper"] ?: emptyList<String>())
}

tasks.register("compileBukkitApi") {
    group = "verification"
    description = "Compiles the server sources against Spigot/Bukkit APIs."
    dependsOn("compileKotlin")
    dependsOn(compatTasksByPlatform["spigot"] ?: emptyList<String>())
}

tasks.register("compilePurpurApi") {
    group = "verification"
    description = "Compiles the server sources against every supported Purpur API."
    dependsOn(compatTasksByPlatform["purpur"] ?: emptyList<String>())
}

tasks.register("compileFoliaApi") {
    group = "verification"
    description = "Compiles the server sources against every supported Folia API."
    dependsOn(compatTasksByPlatform["folia"] ?: emptyList<String>())
}

tasks.named("check") {
    dependsOn("compilePaperApi", "compileBukkitApi", "compilePurpurApi", "compileFoliaApi")
}
