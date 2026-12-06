plugins {
    alias(libs.plugins.ssrcompose.conventions.kotlin.jvm)
    alias(libs.plugins.ssrcompose.conventions.compose)
    alias(libs.plugins.ssrcompose.conventions.publishing)
    alias(libs.plugins.ssrcompose.conventions.scale.test)
}

kotlin {
    compilerOptions {
        optIn.add("dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi")
    }
}

tasks.named<Test>("scaleTest") {
    providers.gradleProperty("memoryScreens").orNull?.let { systemProperty("ssrcompose.memory.screens", it) }
}

val aloneInItsJvmTestClasses = mapOf(
    "robotoFacesLoadedTest" to "*RobotoFacesLoadedFirstScreenTest",
    "skikoRegisteredTest" to "*SkikoRegisteredFirstScreenTest",
)

tasks.test {
    filter { aloneInItsJvmTestClasses.values.forEach(::excludeTestsMatching) }
    inputs.files(layout.projectDirectory.dir("src"), buildFile)
        .withPropertyName("sourcesReadByTests")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

val aloneInItsJvmTests = aloneInItsJvmTestClasses.map { (taskName, testClass) ->
    tasks.register<Test>(taskName) {
        description = "Runs $testClass in a JVM of its own, so no earlier test can hide what it checks."
        group = LifecycleBasePlugin.VERIFICATION_GROUP
        testClassesDirs = sourceSets.test.get().output.classesDirs
        classpath = sourceSets.test.get().runtimeClasspath
        filter { includeTestsMatching(testClass) }
    }
}

tasks.check {
    dependsOn(aloneInItsJvmTests)
}

dependencies {
    api(projects.core)
    api(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.roboto.fonts) { isTransitive = false }

    testImplementation(projects.coreTesting)
    testImplementation(libs.kotlin.metadata.jvm)
    testRuntimeOnly(libs.skiko.runtime.macos.arm64)
    testRuntimeOnly(libs.skiko.runtime.linux.x64)
}
