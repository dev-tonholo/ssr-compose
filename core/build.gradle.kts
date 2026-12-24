plugins {
    alias(libs.plugins.ssrcompose.conventions.kmp.library)
    alias(libs.plugins.ssrcompose.conventions.serialization)
    alias(libs.plugins.ssrcompose.conventions.publishing)
}

kotlin {
    jvm()
    compilerOptions {
        optIn.add("dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi")
    }

    sourceSets.commonMain.dependencies {
        api(libs.compose.runtime.annotation)
        api(libs.kotlinx.collections.immutable)
        api(libs.kotlinx.coroutines.core)
        implementation(libs.kotlinx.serialization.cbor)
        implementation(libs.kotlinx.serialization.json)
    }
}
