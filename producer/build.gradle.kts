plugins {
    alias(libs.plugins.ssrcompose.conventions.kotlin.jvm)
    alias(libs.plugins.ssrcompose.conventions.compose)
    alias(libs.plugins.ssrcompose.conventions.publishing)
    alias(libs.plugins.ssrcompose.conventions.scale.test)
}

val loadTest: SourceSet = sourceSets.create("loadTest")

kotlin {
    compilerOptions {
        optIn.add("dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi")
    }
    target.compilations.named("loadTest") {
        associateWith(target.compilations.getByName("test"))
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

val layoutlibHome = layout.buildDirectory.dir("test-layoutlib-cache").get().asFile

tasks.withType<Test>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    systemProperty("ssrcompose.layoutlib.home", layoutlibHome)
}

tasks.register<JavaExec>("loadTest") {
    description = "Opens sessions in stages and prints the memory they take. `check` does not run it."
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    classpath = loadTest.runtimeClasspath
    mainClass = "dev.tonholo.ssrcompose.producer.load.SessionLoadKt"
    jvmArgs(
        "-XX:+UseG1GC",
        "-XX:+AlwaysPreTouch",
        "-XX:NativeMemoryTracking=summary",
        "-XX:+ExitOnOutOfMemoryError",
        "-Djava.awt.headless=true",
        "--enable-native-access=ALL-UNNAMED",
        "-Dssrcompose.layoutlib.home=${layoutlibHome.absolutePath}",
    )
    val heap = providers.gradleProperty("loadHeap").getOrElse("2g")
    minHeapSize = heap
    maxHeapSize = heap
    args(providers.gradleProperty("loadArgs").getOrElse("").split(" ").filter { it.isNotEmpty() })
}

val loadHarnessTest = tasks.register<Test>("loadHarnessTest") {
    description = "Runs the tests of the load test program. It opens at most a few sessions."
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    testClassesDirs = loadTest.output.classesDirs
    classpath = loadTest.runtimeClasspath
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
    dependsOn(aloneInItsJvmTests, loadHarnessTest)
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
