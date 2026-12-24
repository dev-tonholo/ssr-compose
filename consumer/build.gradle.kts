import com.android.build.api.artifact.SingleArtifact
import javax.inject.Inject

plugins {
    alias(libs.plugins.ssrcompose.conventions.kmp.library)
    alias(libs.plugins.ssrcompose.conventions.compose)
    alias(libs.plugins.ssrcompose.conventions.publishing)
}

val bundledFontsAssetFolder = "ssrcompose/fonts"
val bundledRobotoFiles = listOf("Roboto-Regular.ttf", "Roboto-Medium.ttf", "Roboto-Bold.ttf", "Roboto-Italic.ttf")

kotlin {
    jvm()

    compilerOptions {
        optIn.add("dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi")
    }
    android {
        androidResources {
            enable = true
        }

        withDeviceTest {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }

    sourceSets.commonMain.dependencies {
        api(projects.core)
        api(libs.kotlinx.collections.immutable)
        implementation(libs.androidx.annotation)
        implementation(libs.compose.runtime)
        implementation(libs.compose.foundation)
        implementation(libs.compose.ui)
        implementation(libs.compose.ui.util)
        implementation(libs.kotlinx.collections.immutable)
        compileOnly(libs.compose.ui.tooling.preview)
    }

    sourceSets.jvmTest.dependencies {
        runtimeOnly(libs.kotlinx.coroutines.swing)
        runtimeOnly(libs.skiko.runtime.macos.arm64)
        runtimeOnly(libs.skiko.runtime.macos.x64)
        runtimeOnly(libs.skiko.runtime.linux.x64)
    }

    val sharedTestSources = "src/sharedTest/kotlin"
    sourceSets.commonTest {
        kotlin.srcDir(sharedTestSources)
        dependencies {
            implementation(projects.coreTesting)
            implementation(libs.kotlinx.serialization.json)
        }
    }
    sourceSets.getByName("androidDeviceTest").kotlin.srcDir(sharedTestSources)

    sourceSets.getByName("androidDeviceTest").dependencies {
        implementation(libs.androidx.compose.ui.test.junit4)
        implementation(libs.androidx.compose.ui.test.manifest)
        implementation(libs.androidx.test.runner)
        implementation(libs.androidx.test.espresso.core)
        implementation(libs.kotlin.test)
        implementation(libs.kotlinx.coroutines.test)
        implementation(libs.kotlinx.serialization.json)
    }
}

tasks.named<Test>("jvmTest") {
    systemProperty("java.awt.headless", true)
}

val bundledFonts = configurations.create("bundledFonts") {
    isCanBeConsumed = false
    isTransitive = false
}

dependencies {
    androidRuntimeClasspath(libs.compose.ui.tooling)
    bundledFonts(libs.roboto.fonts)
    "jvmMainImplementation"(libs.roboto.fonts) { isTransitive = false }
}

/** Copies [fontFiles] out of the font jars in [fontJars] into [assets], under [assetFolder]. */
@CacheableTask
abstract class CopyBundledFonts @Inject constructor(
    private val archives: ArchiveOperations,
    private val fileSystem: FileSystemOperations,
) : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val fontJars: ConfigurableFileCollection

    @get:Input
    abstract val fontFiles: ListProperty<String>

    @get:Input
    abstract val assetFolder: Property<String>

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    @TaskAction
    fun copy() {
        fileSystem.sync {
            fontJars.forEach { jar -> from(archives.zipTree(jar)) { include(fontFiles.get().map { file -> "**/$file" }) } }
            eachFile { relativePath = RelativePath.parse(true, "${assetFolder.get()}/$name") }
            includeEmptyDirs = false
            into(assets)
        }
    }
}

val copyBundledFonts = tasks.register<CopyBundledFonts>("copyBundledFonts") {
    fontJars.from(bundledFonts)
    fontFiles.set(bundledRobotoFiles)
    assetFolder.set(bundledFontsAssetFolder)
    assets.set(layout.buildDirectory.dir("generated/ssrcompose/bundledFonts"))
}

/** Fails when the assets of the built AAR are not exactly [expectedAssets]. */
abstract class VerifyAarAssets @Inject constructor(private val archives: ArchiveOperations) : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val aar: RegularFileProperty

    @get:Input
    abstract val expectedAssets: SetProperty<String>

    @TaskAction
    fun verify() {
        val actual = mutableSetOf<String>()
        archives.zipTree(aar).matching { include("assets/**") }.visit {
            if (!isDirectory) actual += relativePath.pathString
        }
        if (actual != expectedAssets.get()) {
            throw GradleException("The AAR must hold exactly the assets ${expectedAssets.get()}, but holds $actual")
        }
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copyBundledFonts, CopyBundledFonts::assets)
        val verifyAssets = tasks.register<VerifyAarAssets>("verify${variant.name.replaceFirstChar(Char::uppercase)}Assets") {
            group = LifecycleBasePlugin.VERIFICATION_GROUP
            aar.set(variant.artifacts.get(SingleArtifact.AAR))
            expectedAssets.set(bundledRobotoFiles.map { file -> "assets/$bundledFontsAssetFolder/$file" })
        }
        tasks.named(LifecycleBasePlugin.CHECK_TASK_NAME) { dependsOn(verifyAssets) }
    }
}
