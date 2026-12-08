package dev.tonholo.ssrcompose.producer.text.layoutlib

import java.nio.file.Path

internal fun testEngine(): TextEngine {
    val home = checkNotNull(System.getProperty(LAYOUTLIB_HOME_PROPERTY)) { "no $LAYOUTLIB_HOME_PROPERTY" }
    return startLayoutlibTextEngine(home = Path.of(home))
}

internal fun TextEngine.loadFonts(rows: List<DeviceRow>): Map<String, TextFont> =
    rows.map { it.fontFile }.distinct().associateWith { loadFont(classpathBytes(it)) }
