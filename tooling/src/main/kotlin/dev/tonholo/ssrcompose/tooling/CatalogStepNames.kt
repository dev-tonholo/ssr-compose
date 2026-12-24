package dev.tonholo.ssrcompose.tooling

/** The names of the catalog steps, the same in every build tool. */
public object CatalogStepNames {
    public const val PART: String = "ssrCatalogPart"
    public const val BUNDLE: String = "ssrCatalogBundle"
    public const val CHECK: String = "ssrCatalogCheck"
    public const val DUMP: String = "ssrCatalogDump"

    /** Followed by the catalog version in the name of each task, such as `ssrCatalogIndex3`. */
    public const val INDEX: String = "ssrCatalogIndex"
    public const val SYNC: String = "ssrCatalogSync"
    public const val VERIFY: String = "ssrCatalogVerify"
}
