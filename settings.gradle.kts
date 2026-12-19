import org.gradle.api.initialization.resolve.RepositoriesMode

pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        mavenCentral()
        maven {
            name = "papermc"
            url = uri("https://repo.papermc.io/repository/maven-public/")
        }
        maven {
            name = "spigot"
            url = uri("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
        }
        maven {
            name = "purpur"
            url = uri("https://repo.purpurmc.org/snapshots")
            content {
                includeGroup("org.purpurmc.purpur")
            }
        }
    }
}

rootProject.name = "AuthGuard"

include(":common")
include(":api:paper-api")
project(":api:paper-api").projectDir = file("api/paper")
include(":api:velocity-api")
project(":api:velocity-api").projectDir = file("api/velocity")
include(":paper")
include(":velocity")
