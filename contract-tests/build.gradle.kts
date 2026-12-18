import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.ssrcompose.conventions.kmp.library)
    alias(libs.plugins.ssrcompose.conventions.compose)
    alias(libs.plugins.ssrcompose.conventions.serialization)
}

private val FONT_JAR_METADATA = listOf(
    "META-INF/buildinfo.xml",
    "META-INF/sbom/bom.xml",
    "META-INF/services/com.helger.font.api.IFontResourceProviderSPI",
    "LICENSE",
    "NOTICE",
)

private val textGateSources = layout.projectDirectory.dir("src/textGate/kotlin")

kotlin {
    jvm()

    compilerOptions {
        optIn.add("dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi")
    }
    android {
        withDeviceTest {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            packaging.resources.excludes.addAll(FONT_JAR_METADATA)
        }
    }

    sourceSets.jvmTest.dependencies {
        implementation(projects.core)
        implementation(projects.coreTesting)
        implementation(projects.consumer)
        implementation(projects.producer)
        implementation(libs.compose.foundation)
        implementation(libs.compose.ui)
        runtimeOnly(libs.kotlinx.coroutines.swing)
        runtimeOnly(libs.skiko.runtime.macos.arm64)
        runtimeOnly(libs.skiko.runtime.macos.x64)
        runtimeOnly(libs.skiko.runtime.linux.x64)
    }

    sourceSets.getByName("androidHostTest").apply {
        kotlin.srcDir(textGateSources)
        dependencies {
            implementation(libs.kotlinx.serialization.json)
            implementation(projects.core)
            implementation(projects.consumer)
            implementation(projects.producer)
            implementation(projects.coreTesting)
            implementation(libs.kotlin.metadata.jvm)
        }
    }

    sourceSets.getByName("androidDeviceTest").apply {
        kotlin.srcDir(textGateSources)
        dependencies {
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.androidx.compose.ui.test.junit4)
            implementation(libs.androidx.compose.ui.test.manifest)
            implementation(libs.androidx.test.runner)
            implementation(libs.kotlin.test)
        }
    }
}

configurations.named("androidHostTestImplementation") {
    exclude(group = "com.android.tools.layoutlib", module = "layoutlib")
    exclude(group = "com.android.tools.layoutlib", module = "layoutlib-resources")
}

val consumerFriend = configurations.create("consumerFriend") {
    isCanBeConsumed = false
    isTransitive = false
    attributes {
        attribute(KotlinPlatformType.attribute, KotlinPlatformType.jvm)
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
    }
}

tasks.named<KotlinCompile>("compileTestKotlinJvm") {
    friendPaths.from(consumerFriend)
}

tasks.named<Test>("jvmTest") {
    systemProperty("java.awt.headless", true)
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    systemProperty("ssrcompose.layoutlib.home", layout.buildDirectory.dir("test-layoutlib-cache").get().asFile)
}

dependencies {
    consumerFriend(projects.consumer)
    "jvmTestRuntimeOnly"(variantOf(libs.layoutlib.runtime) { classifier("mac-arm") })
    "jvmTestRuntimeOnly"(variantOf(libs.layoutlib.runtime) { classifier("linux") })
    "androidDeviceTestImplementation"(libs.roboto.fonts) { isTransitive = false }
    "androidDeviceTestImplementation"(libs.open.sans.fonts) { isTransitive = false }
}
