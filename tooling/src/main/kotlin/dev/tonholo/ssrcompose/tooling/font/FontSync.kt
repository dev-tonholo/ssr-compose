package dev.tonholo.ssrcompose.tooling.font

import dev.tonholo.ssrcompose.tooling.StepException
import dev.tonholo.ssrcompose.tooling.fetch.LocationFetcher
import dev.tonholo.ssrcompose.tooling.sync.PinnedSync
import java.io.File

/**
 * `ssrFontSync`: fetches, checks and pins the font bundles the server holds.
 *
 * @param savedRoot the folder of the saved bundles, `ssr/fonts`, which holds one folder per version.
 * @param lockFile `ssr/fonts.lock`.
 * @param report tells the developer about a saved copy that was kept.
 */
public class FontSync(
    fetcher: LocationFetcher,
    savedRoot: File,
    lockFile: File,
    report: (String) -> Unit,
) {
    private val pinned = PinnedSync(
        fetcher = fetcher,
        savedRoot = savedRoot,
        lock = fontLock,
        lockFile = lockFile,
        report = report,
    )

    /**
     * Syncs each of [held]. A bundle is saved whole or not at all. A saved copy whose `fonts.json` no longer
     * matches the lock is kept unless [update] is set, and a saved copy is kept when its location cannot be reached.
     *
     * @throws StepException when a bundle cannot be reached and has no saved copy, or its `fonts.json` or one of
     * its font files is not valid, does not match, or cannot be fetched. Nothing of that bundle is saved then.
     * When the lock file cannot be written, the step fails with an IOException and the saved copy is kept too.
     */
    public fun run(held: List<HeldFontBundle>, update: Boolean) {
        held.forEach { bundle -> pinned.sync(bundle = PinnedFontBundle(bundle = bundle), update = update) }
    }
}
