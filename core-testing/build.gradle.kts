plugins {
    alias(libs.plugins.ssrcompose.conventions.kmp.library)
    alias(libs.plugins.ssrcompose.conventions.publishing)
}

kotlin {
    jvm()

    compilerOptions {
        optIn.add("dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi")
    }

    sourceSets.commonMain.dependencies {
        api(projects.core)
    }
}
