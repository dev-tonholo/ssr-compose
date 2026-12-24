import dev.tonholo.ssrcompose.conventions.runsOnlyScaleTests
import dev.tonholo.ssrcompose.conventions.skipsScaleTests

plugins {
    `java-gradle-plugin`
    alias(libs.plugins.ssrcompose.conventions.kotlin.jvm)
    alias(libs.plugins.ssrcompose.conventions.publishing)
}

val functionalTest: SourceSet = sourceSets.create("functionalTest")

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

fun Test.runsFunctionalTests() {
    testClassesDirs = functionalTest.output.classesDirs
    classpath = functionalTest.runtimeClasspath
    systemProperty("ssrcompose.repoRoot", rootProject.projectDir.absolutePath)
    inputs.files(rootProject.file("gradle.properties"), rootProject.file("gradle/libs.versions.toml"))
        .withPropertyName("fixtureBuildFiles")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

val androidShardClasses: List<String> = listOf(
    "AndroidCatalogVersionTest",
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
