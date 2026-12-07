plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.ssrcompose)
    alias(libs.plugins.detekt)
    application
}

ssrCompose {
    producer { }
}

dependencies {
    implementation("dev.tonholo.ssrcompose:core")
    implementation(libs.ktor.server.websockets)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.websockets)
    testImplementation(libs.kotlin.test.junit)
}

kotlin {
    jvmToolchain(libs.versions.jvm.target.get().toInt())
}

application {
    mainClass = "dev.tonholo.ssrcompose.samples.server.MainKt"
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(file("../../config/detekt/detekt.yml"))
}

apply(from = "../detekt-source.gradle.kts")
