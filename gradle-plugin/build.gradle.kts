import dev.tonholo.ssrcompose.conventions.runsOnlyScaleTests
import dev.tonholo.ssrcompose.conventions.skipsScaleTests

plugins {
    `java-gradle-plugin`
    alias(libs.plugins.ssrcompose.conventions.kotlin.jvm)
    alias(libs.plugins.ssrcompose.conventions.publishing)
}

val functionalTest: SourceSet = sourceSets.create("functionalTest")

val builtByFixtures = configurations.dependencyScope("builtByFixtures")

val builtByFixturesClasspath = configurations.resolvable("builtByFixturesClasspath") {
    extendsFrom(builtByFixtures.get())
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(
            TargetJvmEnvironment.TARGET_JVM_ENVIRONMENT_ATTRIBUTE,
            objects.named(TargetJvmEnvironment.STANDARD_JVM),
        )
    }
}

dependencies {
    implementation(projects.tooling)
    implementation(projects.catalogModel)
    implementation(libs.gradle.idea.ext)
    compileOnly(libs.kotlin.gradle.plugin.api)
    compileOnly(libs.android.gradle.api)
    testImplementation(gradleApi())

    "functionalTestImplementation"(gradleTestKit())
    "functionalTestImplementation"(libs.kotlin.test.junit5)
    "functionalTestImplementation"(testFixtures(projects.catalogModel))

    "functionalTestRuntimeOnly"(projects.compilerPlugin)
    "functionalTestRuntimeOnly"(projects.catalogModel)
    "functionalTestRuntimeOnly"(projects.core)

    builtByFixtures(projects.producer)
}

kotlin {
    target.compilations.named("functionalTest") {
        associateWith(target.compilations.getByName("main"))
    }
}

gradlePlugin {
    plugins {
        register("ssrCompose") {
            id = "dev.tonholo.ssrcompose"
            implementationClass = "dev.tonholo.ssrcompose.gradle.SsrComposePlugin"
        }
    }
}

tasks.processResources {
    val coordinates = mapOf(
        "group" to project.group.toString(),
        "version" to project.version.toString(),
        "compilerPluginArtifact" to projects.compilerPlugin.name,
        "coreArtifact" to projects.core.name,
    )
    inputs.properties(coordinates)
    filesMatching("ssr-compose-plugin.properties") {
        expand(coordinates)
    }
}

val builtByFixturesJars = builtByFixturesClasspath.map { classpath ->
    classpath.incoming.artifactView { componentFilter { it is ProjectComponentIdentifier } }.files
}

val fixtureBuildFiles = fileTree(rootDir) {
    include(
        "settings.gradle.kts",
        "build.gradle.kts",
        "*/build.gradle.kts",
        "gradle.properties",
        "gradle/libs.versions.toml",
        "build-logic/settings.gradle.kts",
        "build-logic/src/main/**",
    )
    exclude("poc/**")
}

fun Test.runsFunctionalTests() {
    testClassesDirs = functionalTest.output.classesDirs
    classpath = functionalTest.runtimeClasspath
    systemProperty("ssrcompose.repoRoot", rootProject.projectDir.absolutePath)
    inputs.files(fixtureBuildFiles)
        .withPropertyName("fixtureBuildFiles")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(builtByFixturesJars)
        .withPropertyName("builtByFixtures")
        .withNormalizer(ClasspathNormalizer::class)
}

val androidShardClasses: List<String> = listOf(
    "AndroidFontVersionTest",
    "KmpAndroidFragmentsTest",
    "FontAppTasksTest",
)

val functionalTestShard: String? = providers.gradleProperty("ssrcompose.functionalTestShard").orNull

val functionalTestTask = tasks.register<Test>("functionalTest") {
    description = "Runs the Gradle TestKit tests."
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    runsFunctionalTests()
    skipsScaleTests()
    shouldRunAfter(tasks.test)
    val shardPatterns = androidShardClasses.map { className ->
        "dev.tonholo.ssrcompose.gradle.$className"
    }
    when (functionalTestShard) {
        null -> Unit
        "android" -> filter { shardPatterns.forEach(::includeTestsMatching) }
        "rest" -> filter { shardPatterns.forEach(::excludeTestsMatching) }
        else -> throw GradleException(
            "Invalid ssrcompose.functionalTestShard='$functionalTestShard'. Allowed values: android, rest.",
        )
    }
}

tasks.register<Test>("functionalScaleTest") {
    description = "Runs the Gradle TestKit probes of the scale experiment. `check` does not run them."
    runsFunctionalTests()
    runsOnlyScaleTests()
}

tasks.check {
    dependsOn(functionalTestTask)
}
