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

val animationParameters = mapOf(
    "animationCounts" to "ssrcompose.animation.counts",
    "animationRows" to "ssrcompose.animation.rows",
    "animationAckMillis" to "ssrcompose.animation.ackMillis",
    "animationWarmupSeconds" to "ssrcompose.animation.warmupSeconds",
    "animationSeconds" to "ssrcompose.animation.seconds",
    "animationRuns" to "ssrcompose.animation.runs",
)

tasks.named<Test>("scaleTest") {
    providers.gradleProperty("memoryScreens").orNull?.let { systemProperty("ssrcompose.memory.screens", it) }
    animationParameters.forEach { (property, systemName) ->
        providers.gradleProperty(property).orNull?.let { systemProperty(systemName, it) }
    }
}

tasks.withType<Test>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    systemProperty("ssrcompose.layoutlib.home", layout.buildDirectory.dir("test-layoutlib-cache").get().asFile)
}

val aloneInItsJvmTestClasses = mapOf(
    "robotoFacesLoadedTest" to "*RobotoFacesLoadedFirstScreenTest",
    "skikoRegisteredTest" to "*SkikoRegisteredFirstScreenTest",
    "brokenPackagedFontsTest" to "*BrokenPackagedFontsTest",
)

val extraClasspathOfAloneTests = mapOf(
    "brokenPackagedFontsTest" to layout.projectDirectory.dir("src/brokenPackagedFonts/resources"),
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
        classpath = sourceSets.test.get().runtimeClasspath + files(listOfNotNull(extraClasspathOfAloneTests[taskName]))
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
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.roboto.fonts) { isTransitive = false }
    implementation(projects.producerTextLayoutlib)

    testImplementation(projects.coreTesting)
    testImplementation(libs.kotlin.metadata.jvm)
    testImplementation(libs.open.sans.fonts) { isTransitive = false }
    testRuntimeOnly(libs.skiko.runtime.macos.arm64)
    testRuntimeOnly(libs.skiko.runtime.linux.x64)
    testRuntimeOnly(variantOf(libs.layoutlib.runtime) { classifier("mac-arm") })
    testRuntimeOnly(variantOf(libs.layoutlib.runtime) { classifier("linux") })
}
