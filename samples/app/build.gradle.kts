import com.android.build.api.variant.BuildConfigField
import com.android.build.api.variant.HostTestBuilder
import java.net.URI
import java.net.URISyntaxException

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kotlin.compose)
}

val sampleServerProperty = "ssrComposeSampleServer"
val sampleServerUrl = providers.gradleProperty(sampleServerProperty).orElse("ws://127.0.0.1:8788").get()
val sampleServerUrlError =
    "$sampleServerProperty must be a ws:// or wss:// URL with a host, a port from 1 to 65535 if any, and no user info"
val sampleServerUri = try {
    URI(sampleServerUrl)
} catch (_: URISyntaxException) {
    throw IllegalArgumentException(sampleServerUrlError)
}
val noExplicitPort = -1
val tcpPorts = 1..65535
val hasValidScheme = sampleServerUri.scheme in setOf("ws", "wss")
val hasHost = sampleServerUri.host != null
val hasValidPort = sampleServerUri.port == noExplicitPort || sampleServerUri.port in tcpPorts
val hasNoUserInfo = sampleServerUri.rawUserInfo == null
require(hasValidScheme && hasHost && hasValidPort && hasNoUserInfo) { sampleServerUrlError }

android {
    namespace = "dev.tonholo.ssrcompose.samples.app"
    compileSdk {
        version = release(libs.versions.compile.sdk.get().toInt()) {
            minorApiLevel = libs.versions.compile.minor.api.level.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "dev.tonholo.ssrcompose.samples.app"
        minSdk = libs.versions.sample.min.sdk.get().toInt()
        targetSdk = libs.versions.target.sdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SAMPLE_SCREEN", "\"HOME\"")
    }

    buildFeatures.buildConfig = true

    sourceSets.getByName("androidTest").assets.directories.add("../showcase-recording")

    buildTypes {
        create("bench") {
            initWith(getByName("release"))
            isDebuggable = false
            isMinifyEnabled = false
            applicationIdSuffix = ".bench"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    flavorDimensions += "catalog"
    productFlavors {
        create("current") { dimension = "catalog" }
        create("catalogV1") { dimension = "catalog" }
        create("emptyCatalog") {
            dimension = "catalog"
            applicationIdSuffix = ".emptycatalog"
            buildConfigField("String", "SAMPLE_SCREEN", "\"EMPTY_CATALOG\"")
        }
        create("showcase") {
            dimension = "catalog"
            applicationIdSuffix = ".showcase"
            buildConfigField("String", "SAMPLE_SCREEN", "\"SHOWCASE\"")
        }
    }
}

androidComponents {
    beforeVariants(selector().withBuildType("bench")) { variant ->
        variant.hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.enable = true
    }
    onVariants { variant ->
        if (variant.buildType == "bench") {
            variant.hostTests[HostTestBuilder.UNIT_TEST_TYPE]
                ?.sources?.kotlin?.addStaticSourceDirectory("src/bench/test/kotlin")
        }
        val requiresTls = variant.buildType == "release"
        val scheme = sampleServerUri.scheme
        val url = sampleServerUri.toASCIIString()
        val releaseUrlError = "$sampleServerProperty must be a wss:// URL for non-debug builds"
        val buildConfigFields = checkNotNull(variant.buildConfigFields)
        buildConfigFields.put("SAMPLE_SERVER_URL", providers.provider {
            require(!requiresTls || scheme == "wss") { releaseUrlError }
            BuildConfigField("String", "\"$url\"", null)
        })
    }
}

val sharedComposeUi = configurations.create("sharedComposeUi") {
    isCanBeConsumed = false
    isCanBeResolved = false
}
configurations.named("implementation") { extendsFrom(sharedComposeUi) }
configurations.named("androidTestImplementation") { extendsFrom(sharedComposeUi) }

dependencies {
    implementation("dev.tonholo.ssrcompose:consumer")
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.kotlinx.collections.immutable)
    add(sharedComposeUi.name, libs.compose.ui)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.websockets)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.kotlin.test.junit)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.compose.ui.tooling)
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(file("../../config/detekt/detekt.yml"))
}

apply(from = "../detekt-source.gradle.kts")
