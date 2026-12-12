plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:rule"))
    implementation(project(":core:safety"))
    testImplementation(libs.junit4)
}
