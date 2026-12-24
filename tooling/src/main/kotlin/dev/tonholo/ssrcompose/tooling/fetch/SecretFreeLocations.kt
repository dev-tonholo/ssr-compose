package dev.tonholo.ssrcompose.tooling.fetch

private const val AUTHORITY_MARK = "://"
private val USER_INFO = Regex(pattern = "(?<=://)[^/?#]*@")
private val QUERY_OR_FRAGMENT = Regex(pattern = "(?<=[?#]).+")

/** [location] as a message may show it: without the user info, and with `***` for the query or the fragment. */
internal fun withoutSecrets(location: String): String = if (AUTHORITY_MARK in location) {
    location.replace(regex = USER_INFO, replacement = "").replace(regex = QUERY_OR_FRAGMENT, replacement = "***")
} else {
    location
}
