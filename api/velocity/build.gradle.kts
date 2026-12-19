plugins {
    id("authguard.kotlin-common")
}

base {
    archivesName.set("AuthGuard-Velocity-API")
}

val velocityApi = files(rootProject.layout.projectDirectory.file("libs/velocity-api-4.3.2.jar"))

dependencies {
    api(project(":common"))
    // The 4.3.2 API jar is published with Java 25 class files and Gradle's
    // variant metadata refuses it on a Java 21 toolchain. The API jar is vendored
    // so compilation stays reproducible; the produced plugin still targets Java
    // 21 bytecode and the proxy supplies the API classes at runtime.
    compileOnly(velocityApi)
    compileOnly(libs.adventure.minimessage)
}
