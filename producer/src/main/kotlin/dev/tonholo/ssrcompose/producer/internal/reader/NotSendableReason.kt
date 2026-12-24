package dev.tonholo.ssrcompose.producer.internal.reader

import dev.tonholo.ssrcompose.core.message.MAX_MEASUREMENTS
import dev.tonholo.ssrcompose.core.message.MAX_SLOT_SPACES

/**
 * Why the producer cannot send what a screen shows. [description] completes "The screen holds ...".
 */
internal enum class NotSendableReason(val description: String) {
    Image(description = "an image"),
    Brush(description = "a brush, such as a gradient, as a background or border"),
    LazyList(description = "a lazy list, which composes only its visible items; use verticalScroll"),
    UnknownShape(description = "a shape other than a rectangle or rounded corners"),
    NoFontFamily(description = "a text with no font family or with FontFamily.Default; name the bundled Roboto family"),
    UnknownFontFamily(
        description = "a text in a font family that is neither the bundled Roboto nor in the session's font bundle",
    ),
    SeveralStyles(description = "a text with several styles"),
    TextWithDecoration(description = "a text with its own background or border"),
    ScrollWithDecoration(description = "a scroll container with its own background or border"),
    OutOfBounds(description = "a size, position or number the document cannot hold, such as a negative border width"),
    UnavailableFontFace(description = "a text in a weight or italic that its font family has no file for"),
    SeveralScrolls(description = "a node with more than one scroll modifier"),
    SeveralClicks(description = "a node with more than one click modifier"),
    TextWithScroll(description = "a text that scrolls on its own"),
    DecorationsApart(description = "a background and a border with different boxes or shapes, or two of either"),
    GraphicsLayer(description = "a graphics layer that scales, rotates, moves, fades, clips or adds a shadow"),
    RelativeFontSize(description = "a text with a font size that is not in sp, such as em"),
    RelativeLineHeight(description = "a text with a line height that is not in sp, such as em"),
    UnscaledText(
        description = "a text not rewritten by the compiler plugin, such as Material's Text or text from a module " +
            "built without the plugin, so it cannot follow the device's font scale",
    ),
    TextField(description = "a text field"),
    TextLayoutCallback(description = "a text with an onTextLayout callback"),
    SeveralWindows(description = "a popup or a dialog, which opens a second window"),
    TooManyComponents(
        description = "more than $MAX_MEASUREMENTS app components, or more than $MAX_SLOT_SPACES slots given to them",
    ),
    ComponentIntrinsicSize(
        description = "an app component asked for its intrinsic size, such as inside IntrinsicSize.Min or " +
            "IntrinsicSize.Max; this is a current limitation, see " +
            "https://github.com/dev-tonholo/ssr-compose/issues/280",
    ),
    ComponentInSwitcher(
        description = "an app component inside a LocalSwitcher variant, which the device never measures",
    ),
    SwitcherModifier(
        description = "a LocalSwitcher with its own background, border, scroll, click or semantics; put it in a Box",
    ),
    UnsupportedTextStyle(
        description = "a text with letter spacing, a decoration, a brush, a shadow, a baseline shift, an indent, " +
            "its own background color, a stretch or skew, an outline, no soft wrap, or an overflow other than clip " +
            "or ellipsis, or a non-default text direction, line height style, line break strategy or hyphenation, " +
            "or font features or its own locale",
    ),
}
