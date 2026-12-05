package dev.tonholo.ssrcompose.gradle.testing

/** The `compileSdk { ... }` block of a fixture build script, its lines after the first indented by [indent] spaces. */
internal fun compileSdkBlock(indent: Int): String =
    """
        compileSdk {
            version = release(libs.versions.compile.sdk.get().toInt()) {
                minorApiLevel = libs.versions.compile.minor.api.level.get().toInt()
            }
        }
    """.trimIndent().prependIndent(" ".repeat(indent)).trimStart()
