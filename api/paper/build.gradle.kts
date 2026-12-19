plugins {
    id("authguard.kotlin-common")
}

base {
    archivesName.set("AuthGuard-Paper-API")
}

dependencies {
    api(project(":common"))
    compileOnly(libs.spigot.api)
    compileOnly(libs.jetbrains.annotations)
}
