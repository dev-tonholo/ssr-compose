plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kotlin.compose)
}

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
    }

    buildFeatures.buildConfig = true


    flavorDimensions += "catalog"
    productFlavors {
        create("current") { dimension = "catalog" }
        create("catalogV1") { dimension = "catalog" }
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
    add(sharedComposeUi.name, libs.compose.ui)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.websockets)
    androidTestImplementation(libs.kotlin.test.junit)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(file("../../config/detekt/detekt.yml"))
}

apply(from = "../detekt-source.gradle.kts")
