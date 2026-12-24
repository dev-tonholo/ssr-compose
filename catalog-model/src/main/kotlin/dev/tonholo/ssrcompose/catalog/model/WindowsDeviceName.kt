package dev.tonholo.ssrcompose.catalog.model

private const val LAST_DEVICE_PORT = 9
private val RESERVED_DEVICE_NAMES = setOf("con", "prn", "aux", "nul") +
    (1..LAST_DEVICE_PORT).flatMap { port -> listOf("com$port", "lpt$port") }

/** True when [name], written in lowercase, is a name Windows keeps for a device, such as `con` or `com1`. */
public fun isWindowsDeviceName(name: String): Boolean = name in RESERVED_DEVICE_NAMES
