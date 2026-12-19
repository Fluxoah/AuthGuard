import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar

plugins {
    id("authguard.kotlin-common")
    alias(libs.plugins.shadow)
}

dependencies {
    implementation(project(":common"))
    implementation(project(":api:velocity-api"))
    implementation(libs.kotlin.stdlib)

    // Provided by the Velocity runtime. See api/velocity/build.gradle.kts for
    // why the 4.3.2 API jar is vendored instead of resolved from Maven.
    compileOnly(files(rootProject.layout.projectDirectory.file("libs/velocity-api-4.3.2.jar")))
    compileOnly(libs.gson)
    compileOnly(libs.guice)
    compileOnly(libs.adventure.minimessage)
    compileOnly(libs.adventure.plain)
    compileOnly(libs.slf4j.api)

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.gson)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.processResources {
    filesMatching("velocity-plugin.json") {
        expand("version" to project.version.toString())
    }
}

tasks.named<ShadowJar>("shadowJar") {
    archiveFileName.set("AuthGuard-Velocity-${project.version}.jar")
    destinationDirectory.set(rootProject.layout.buildDirectory.dir("libs"))
    mergeServiceFiles()
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF")
    // The proxy only needs the shared plugin-message protocol. Storage,
    // password hashing and the Bukkit-side managers stay in the server jar.
    exclude("org/Fluxoah/gatekeeper/auth/**")
    exclude("org/Fluxoah/gatekeeper/db/**")
    exclude("org/Fluxoah/gatekeeper/config/**")
    exclude("org/Fluxoah/gatekeeper/messages/**")
    exclude("org/Fluxoah/gatekeeper/permissions/**")
    exclude("org/Fluxoah/gatekeeper/restrictions/**")
    exclude("org/Fluxoah/gatekeeper/spawn/**")
    exclude("org/Fluxoah/gatekeeper/integration/**")
    manifest {
        attributes(
            "Implementation-Title" to "AuthGuard Velocity",
            "Implementation-Version" to project.version.toString()
        )
    }
}

tasks.named("build") {
    dependsOn("shadowJar")
}
