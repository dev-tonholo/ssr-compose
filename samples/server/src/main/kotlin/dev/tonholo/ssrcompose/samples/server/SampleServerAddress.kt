package dev.tonholo.ssrcompose.samples.server

private const val HOST_VARIABLE = "SSRCOMPOSE_SAMPLE_HOST"
private const val PORT_VARIABLE = "SSRCOMPOSE_SAMPLE_PORT"
private const val DEFAULT_HOST = "127.0.0.1"
private const val DEFAULT_PORT = 8788
private const val MIN_PORT = 1
private const val MAX_PORT = 65535

internal data class SampleServerAddress(val host: String, val port: Int)

internal fun sampleServerAddress(environment: (String) -> String?): SampleServerAddress {
    val host = environment(HOST_VARIABLE)?.trim() ?: DEFAULT_HOST
    require(host.isNotBlank()) { "$HOST_VARIABLE must not be blank" }
    val portValue = environment(PORT_VARIABLE)
        ?: return SampleServerAddress(host = host, port = DEFAULT_PORT)
    val port = portValue.toIntOrNull()
    require(port != null && port in MIN_PORT..MAX_PORT) {
        "$PORT_VARIABLE must be an integer from $MIN_PORT to $MAX_PORT"
    }
    return SampleServerAddress(host = host, port = port)
}
