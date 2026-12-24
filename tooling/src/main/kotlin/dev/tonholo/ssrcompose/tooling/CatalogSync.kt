package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.bundle.SizeCap
import dev.tonholo.ssrcompose.tooling.fetch.LocationFetcher
import dev.tonholo.ssrcompose.tooling.sync.PinnedSync
import java.io.File

/**
 * `ssrCatalogSync`: fetches, checks and pins the catalogs the server holds.
 *
 * @param savedRoot the folder of the saved catalogs, `ssr/catalogs`, which holds one folder per version.
 * @param lockFile `ssr/catalogs.lock`.
 * @param report tells the developer about a saved copy that was kept or repaired.
 * @param sizeCap the most bytes the manifest and each part may have.
 */
public class CatalogSync(
    fetcher: LocationFetcher,
    private val savedRoot: File,
    lockFile: File,
    private val report: (String) -> Unit,
    private val sizeCap: SizeCap = SizeCap.DEFAULT,
) {
    private val pinned = PinnedSync(
        fetcher = fetcher,
        savedRoot = savedRoot,
        lock = catalogLock,
        lockFile = lockFile,
        report = report,
    )

    /**
     * Syncs each of [held]. A catalog is saved whole or not at all. A saved part whose bytes match its fingerprint
     * is not fetched again. A saved copy whose manifest no longer matches the lock is kept unless [update] is set,
     * and a saved copy is kept when its location cannot be reached.
     *
     * @throws StepException when a catalog cannot be reached and has no saved copy, or its manifest or one of its
     * parts is not valid, does not match, or cannot be fetched. Nothing of that catalog is saved then. When the
     * lock file cannot be written, the step fails with an IOException and the saved copy is kept too.
     */
    public fun run(held: List<HeldCatalog>, update: Boolean) {
        held.forEach { catalog ->
            val bundle = PinnedCatalogBundle(
                catalog = catalog,
                savedRoot = savedRoot,
                sizeCap = sizeCap,
                report = report,
            )
            pinned.sync(bundle = bundle, update = update)
        }
    }
}
