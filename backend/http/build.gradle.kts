plugins {
    alias(libs.plugins.kotlin.serialization)
    application
}

application {
    mainClass.set("ch.waechter.http.MainKt")
}

dependencies {
    implementation(project(":fachschicht"))
    implementation(project(":persistenz"))
    implementation(project(":benachrichtigung"))
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.datetime)
    implementation(libs.logback.classic)
    implementation(libs.password4j)
    implementation(libs.qrcodegen)
    implementation(libs.pdfbox)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.oai.validator)
}

tasks.test {
    systemProperty("openapi.spec", rootProject.file("../api/openapi.yaml").absolutePath)
}
