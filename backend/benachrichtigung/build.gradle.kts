plugins {
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":fachschicht"))
    implementation(libs.angus.mail)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
}
