import java.util.Properties

plugins {
    alias(libs.plugins.ssrcompose.conventions.kotlin.jvm)
    alias(libs.plugins.ssrcompose.conventions.serialization)
    alias(libs.plugins.ssrcompose.conventions.publishing)
}

kotlin {
    compilerOptions {
        optIn.add("dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi")
    }
}

val layoutlibResourcePath = "dev/tonholo/ssrcompose/producer/text/layoutlib"
val layoutlibHostsFile = layout.projectDirectory
    .dir("src/main/resources/$layoutlibResourcePath")
    .file("layoutlib-hosts.properties")

val hostSystem: Provider<String> =
    providers.systemProperty("os.name").zip(providers.systemProperty("os.arch")) { os, arch -> "$os/$arch" }

val hostLayoutlibRuntimeClassifier: Provider<String> =
    providers.fileContents(layoutlibHostsFile).asText.zip(hostSystem) { table, host ->
        val hosts = Properties().apply { load(table.reader()) }
        hosts.getProperty(host)
            ?: error("layoutlib has no runtime set up for $host, only for ${hosts.stringPropertyNames().sorted()}")
    }

dependencies {
    api(projects.core)
    implementation(libs.layoutlib)
    implementation(libs.layoutlib.api)

    testRuntimeOnly(variantOf(libs.layoutlib.runtime) { classifier(hostLayoutlibRuntimeClassifier.get()) })
    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(libs.roboto.fonts) { isTransitive = false }
    testImplementation(libs.open.sans.fonts) { isTransitive = false }
}

tasks.processResources {
    val runtimeVersion = mapOf("version" to libs.versions.layoutlib.asProvider().get())
    inputs.properties(runtimeVersion)
    filesMatching("$layoutlibResourcePath/layoutlib.properties") {
        expand(runtimeVersion)
    }
}

tasks.test {
    forkEvery = 1
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    systemProperty("ssrcompose.layoutlib.home", layout.buildDirectory.dir("test-layoutlib-cache").get().asFile)
}
