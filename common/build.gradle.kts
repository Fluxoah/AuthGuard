plugins {
    id("authguard.kotlin-common")
}

val bcprov = files(rootProject.layout.projectDirectory.file("libs/bcprov-jdk18on-1.81.jar"))

dependencies {
    implementation(libs.kotlin.stdlib)

    // Platform-neutral code may use Argon2, but the driver/library is supplied by
    // the Paper distribution only.
    compileOnly(bcprov)
    testImplementation(bcprov)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
