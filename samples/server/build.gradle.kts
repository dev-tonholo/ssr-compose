import java.util.Properties
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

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

val nativeAccessFlag = "--enable-native-access=ALL-UNNAMED"

val repositoryVersion: Provider<String> =
    providers.fileContents(layout.projectDirectory.file("../../gradle.properties")).asText.map { content ->
        checkNotNull(Properties().apply { load(content.reader()) }.getProperty("version")) {
            "no version in the repository's gradle.properties"
        }
    }

dependencies {
    implementation("dev.tonholo.ssrcompose:producer")
    implementation(repositoryVersion.map { "dev.tonholo.ssrcompose:producer-text-layoutlib:$it" })
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.ktor.server.websockets)
    implementation(libs.ktor.server.netty)
    runtimeOnly(libs.skiko.runtime.macos.arm64)
    runtimeOnly(libs.skiko.runtime.macos.x64)
    runtimeOnly(libs.skiko.runtime.linux.x64)
    runtimeOnly(variantOf(libs.layoutlib.runtime) { classifier("linux") })
    runtimeOnly(variantOf(libs.layoutlib.runtime) { classifier("mac-arm") })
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
    compilerOptions {
        jvmTarget = JvmTarget.fromTarget(libs.versions.jvm.target.get())
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = libs.versions.jvm.target.get().toInt()
}

application {
    mainClass = "dev.tonholo.ssrcompose.samples.server.MainKt"
    applicationDefaultJvmArgs = listOf(nativeAccessFlag)
}

val showcaseRecording = layout.projectDirectory.dir("../showcase-recording")
val recordingTestClass = "*RecordShowcaseDelivery"

tasks.withType<Test>().configureEach {
    jvmArgs(nativeAccessFlag)
    systemProperty("ssrcompose.layoutlib.home", layout.buildDirectory.dir("layoutlib-home").get().asFile)
    systemProperty("ssrcompose.showcase.recording", showcaseRecording.asFile)
}

tasks.test {
    inputs.dir(showcaseRecording)
    filter { excludeTestsMatching(recordingTestClass) }
}

tasks.register<Test>("recordShowcaseDelivery") {
    description = "Plays the sample delivery against the sample producer and writes samples/showcase-recording again."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    filter { includeTestsMatching(recordingTestClass) }
    outputs.upToDateWhen { false }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(file("../../config/detekt/detekt.yml"))
}

apply(from = "../detekt-source.gradle.kts")
