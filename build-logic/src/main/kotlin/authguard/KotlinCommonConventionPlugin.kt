package authguard

import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.api.tasks.testing.Test
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

/**
 * Shared Kotlin/JVM settings for every AuthGuard module: Java 21 bytecode, the
 * bundled Kotlin compiler and JUnit Platform for tests.
 */
class KotlinCommonConventionPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        with(project) {
            pluginManager.apply("org.jetbrains.kotlin.jvm")
            pluginManager.apply("base")

            extensions.configure(KotlinJvmProjectExtension::class.java) {
                jvmToolchain(21)
            }

            tasks.withType(JavaCompile::class.java).configureEach {
                options.encoding = "UTF-8"
                options.release.set(21)
                options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked"))
            }

            tasks.withType(KotlinCompile::class.java).configureEach {
                compilerOptions {
                    jvmTarget.set(JvmTarget.JVM_21)
                }
            }

            tasks.withType(Test::class.java).configureEach {
                useJUnitPlatform()
            }

            // Keep the toolchain honest even if a module forgets the Kotlin plugin.
            extensions.findByType(JavaPluginExtension::class.java)?.apply {
                sourceCompatibility = JavaVersion.VERSION_21
                targetCompatibility = JavaVersion.VERSION_21
            }
        }
    }
}
