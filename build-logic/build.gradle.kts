plugins {
    `kotlin-dsl`
}

dependencies {
    implementation("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
}

gradlePlugin {
    plugins {
        register("kotlinCommon") {
            id = "authguard.kotlin-common"
            implementationClass = "authguard.KotlinCommonConventionPlugin"
        }
    }
}
