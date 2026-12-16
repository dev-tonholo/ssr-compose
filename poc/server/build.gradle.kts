import org.gradle.api.artifacts.component.ModuleComponentIdentifier

plugins {
    id("dev.tonholo.ssrcompose.conventions.kotlin-jvm")
    id("dev.tonholo.ssrcompose.conventions.serialization")
    id("dev.tonholo.ssrcompose.conventions.compose-runtime")
    application
}

application {
    mainClass.set("dev.tonholo.ssrcompose.server.ApplicationKt")
}

dependencies {
    implementation(projects.protocol)
    implementation(libs.compose.runtime)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.websockets)
    implementation(libs.kotlinx.rpc.krpc.server)
    implementation(libs.kotlinx.rpc.krpc.ktor.server)
    implementation(libs.remote.core)
    implementation(libs.remote.creation.core)
    implementation(libs.remote.creation.jvm)
    implementation(libs.slf4j.simple)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.core)
    testImplementation(libs.ktor.client.websockets)
    testImplementation(libs.kotlinx.rpc.krpc.client)
    testImplementation(libs.kotlinx.rpc.krpc.ktor.client)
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
