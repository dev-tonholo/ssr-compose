package dev.tonholo.ssrcompose.producer

import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.core.font.FontEntry
import dev.tonholo.ssrcompose.producer.internal.font.GivenFontFile

private const val ANY_FONT_EXTENSION = "ttf"

/**
 * Registers the faces of a single font family inside [FontsScope.family].
 */
@ProducerDsl
public class FontFamilyScope internal constructor(private val family: String) {
    private val files = mutableListOf<GivenFontFile>()

    /**
     * Registers the face of [weight] and [italic], whose static TTF or OTF file has the content [bytes].
     * The bytes are copied.
     *
     * @throws IllegalArgumentException if [weight] is outside 1 to 1,000, or the family name is not one a font
     * bundle may use.
     */
    public fun font(bytes: ByteArray, weight: Int, italic: Boolean = false) {
        val copy = bytes.copyOf()
        val entry = FontEntry(
            family = family,
            weight = weight,
            italic = italic,
            file = FontEntry.fileNameOf(
                family = family,
                weight = weight,
                italic = italic,
                extension = ANY_FONT_EXTENSION,
            ),
            fingerprint = Fingerprint.of(bytes = copy),
        )
        files += GivenFontFile(entry = entry, bytes = copy)
    }

    internal fun build(): List<GivenFontFile> = files.toList()
}
