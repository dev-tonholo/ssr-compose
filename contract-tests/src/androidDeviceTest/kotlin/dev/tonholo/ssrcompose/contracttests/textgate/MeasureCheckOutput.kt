package dev.tonholo.ssrcompose.contracttests.textgate

import android.os.Build

/**
 * Writes what a run found to the test output, which the Gradle run keeps with each test's device log.
 */
object MeasureCheckOutput {
    private const val PREFIX = "TextMeasureCheck:"

    fun line(text: String) {
        println("$PREFIX $text")
    }

    fun device(density: Float) {
        line("device ${Build.MODEL}, API ${Build.VERSION.SDK_INT}, density $density, debug build")
    }
}
