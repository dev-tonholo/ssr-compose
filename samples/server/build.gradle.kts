import org.gradle.api.artifacts.component.ModuleComponentIdentifier

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ssrcompose)
    alias(libs.plugins.detekt)
    application
}

ssrCompose {
    producer { }
}

dependencies {
    implementation("dev.tonholo.ssrcompose:producer")
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.ktor.server.websockets)
    implementation(libs.ktor.server.netty)
    runtimeOnly(libs.skiko.runtime.macos.arm64)
    runtimeOnly(libs.skiko.runtime.macos.x64)
    runtimeOnly(libs.skiko.runtime.linux.x64)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.websockets)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation("dev.tonholo.ssrcompose:core-testing")
}

val composeRedirectJars = configurations.runtimeClasspath.get().incoming.artifacts.resolvedArtifacts.map { artifacts ->
    artifacts.filter { artifact ->
        val component = artifact.id.componentIdentifier as? ModuleComponentIdentifier
        component?.group == "org.jetbrains.compose.runtime" &&
            (artifact.file.name.startsWith("runtime-desktop-") ||
                artifact.file.name.startsWith("runtime-saveable-desktop-"))
    }.map { it.file }.toSet()
}

distributions.main {
    contents {
        eachFile {
            if (file in composeRedirectJars.get()) exclude()
        }
    }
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
