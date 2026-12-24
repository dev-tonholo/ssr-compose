package dev.tonholo.ssrcompose.core.message

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.Decoration
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.NodeRole
import dev.tonholo.ssrcompose.core.document.NodeSemantics
import dev.tonholo.ssrcompose.core.document.Places
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.document.Splice
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.handshake.TestDevices
import dev.tonholo.ssrcompose.core.handshake.Theme

/** One message of every type, with every optional field away from its default. */
internal object EveryMessage {
    private val color = DocumentColor(argb = 0x80123456u)

    val introduce = ConsumerMessage.Introduce(
        introduction = Introduction(
            contractVersion = ContractVersion(value = 1),
            catalogVersion = CatalogVersion(value = "home-2"),
            fontVersion = FontBundleVersion(value = "fonts-3"),
            app = AppIdentity(version = "1.2.3", variant = "release", flavor = "paid"),
            device = TestDevices.portrait.copy(theme = Theme.Dark, language = "pt-BR"),
        ),
    )

    private val everyValue = listOf(
        DataValue.Text(value = "hello"),
        DataValue.WholeNumber(value = 7),
        DataValue.DecimalNumber(value = 1.5),
        DataValue.Flag(value = true),
        DataValue.Choice(entry = "Primary"),
        DataValue.ListValue(items = listOf(DataValue.None)),
        DataValue.Bytes(value = byteArrayOf(0, 1, -1)),
        DataValue.None,
    )

    val consumer: List<ConsumerMessage> = listOf(
        introduce,
        ConsumerMessage.OpenScreen(screen = "home", viewport = Viewport(width = 360f, height = 640f)),
        ConsumerMessage.DeviceChanged(device = TestDevices.portrait.copy(theme = Theme.Light)),
        ConsumerMessage.Trigger(action = ActionId(value = "a1"), arguments = everyValue),
        ConsumerMessage.ViewportChanged(viewport = Viewport(width = 640f, height = 360f)),
        ConsumerMessage.ComponentMeasured(
            revision = 3,
            components = listOf(
                Measurement(
                    id = 2,
                    width = 10f,
                    height = 20f,
                    slots = mapOf("body" to SlotSpace(maxWidth = 9f, maxHeight = null, minWidth = 1f, minHeight = 2f)),
                ),
            ),
        ),
        ConsumerMessage.ScreenApplied(revision = 3, shown = true),
        ConsumerMessage.PatchNotApplied(revision = 4),
        ConsumerMessage.FontVersionChanged(fontVersion = FontBundleVersion(value = "fonts-4")),
        ConsumerMessage.Switched(switcher = 5, variant = 1),
    )

    private val decorated = DocumentNode.Box(
        id = 2,
        x = 1f,
        y = 2f,
        width = 3f,
        height = 4f,
        decoration = Decoration(
            background = color,
            border = Decoration.Border(width = 1f, color = color),
            shape = Decoration.Shape.Rounded(topStart = 1f, topEnd = 2f, bottomEnd = 3f, bottomStart = 4f),
        ),
        click = Click.Remote(action = ActionId(value = "a1"), label = "Add", role = NodeRole.Button),
        semantics = NodeSemantics(description = "Card", heading = true, role = NodeRole.Button),
        children = listOf(
            DocumentNode.Text(
                id = 3,
                x = 1f,
                y = 1f,
                width = 2f,
                height = 2f,
                text = "Hi",
                style = TextStyleSpec(
                    family = "Inter",
                    size = 14f,
                    weight = 500,
                    italic = true,
                    color = color,
                    lineHeight = 18f,
                    align = TextStyleSpec.Align.Center,
                ),
                maxLines = 2,
                overflow = DocumentNode.Text.Overflow.Ellipsis,
                click = Click.Local(switcher = 5, variant = 1),
                semantics = NodeSemantics(description = "Title"),
            ),
        ),
    )

    private val scroll = DocumentNode.Scroll(
        id = 4,
        x = 0f,
        y = 0f,
        width = 5f,
        height = 5f,
        orientation = DocumentNode.Scroll.Orientation.Horizontal,
        contentWidth = 9f,
        contentHeight = 5f,
        children = listOf(DocumentNode.Box(id = 9, x = 0f, y = 0f, width = 1f, height = 1f)),
    )

    private val switcher = DocumentNode.Switcher(
        id = 5,
        x = 0f,
        y = 0f,
        width = 1f,
        height = 1f,
        selected = 1,
        largestWidth = 2f,
        largestHeight = 2f,
        variants = listOf(emptyList(), listOf(DocumentNode.Box(id = 6, x = 0f, y = 0f, width = 1f, height = 1f))),
    )

    private val component = DocumentNode.Component(
        id = 7,
        x = 0f,
        y = 0f,
        width = 4f,
        height = 4f,
        maxWidth = 8f,
        maxHeight = 8f,
        name = "Card",
        values = mapOf("title" to DataValue.Text(value = "Hi")),
        callbacks = mapOf("onClick" to ActionId(value = "a2")),
        slots = mapOf(
            "content" to SlotContent(
                width = 2f,
                height = 2f,
                space = SlotSpace(maxWidth = null, maxHeight = 3f),
                nodes = listOf(DocumentNode.Box(id = 8, x = 0f, y = 0f, width = 1f, height = 1f)),
            ),
        ),
        minWidth = 1f,
        minHeight = 2f,
        measured = false,
    )

    val screen = ProducerMessage.Screen(
        screen = "home",
        revision = 4,
        pending = true,
        fontVersion = FontBundleVersion(value = "fonts-3"),
        content = ScreenDocument(
            root = DocumentNode.Box(
                id = 1,
                x = 0f,
                y = 0f,
                width = 360f,
                height = 640f,
                children = listOf(decorated, scroll, switcher, component),
            ),
        ),
    )

    private val screenPatch = ProducerMessage.ScreenPatch(
        revision = 5,
        base = 4,
        pending = true,
        content = DocumentPatch(
            nodes = listOf(DocumentNode.Box(id = 2, x = 1f, y = 2f, width = 3f, height = 4f)),
            lists = listOf(
                ChildListPatch(
                    parent = 7,
                    slot = "content",
                    splices = listOf(Splice(at = 1, remove = 1, insert = listOf(scroll))),
                    places = listOf(Places(from = 2, x = listOf(1f), y = listOf(2f))),
                ),
                ChildListPatch(parent = 5, variant = 1, splices = listOf(Splice(at = 0, remove = 1))),
            ),
        ),
    )

    val producer: List<ProducerMessage> = listOf(
        ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = ContractVersion(value = 1))),
        ProducerMessage.Answered(answer = Answer.Refused(kind = RefusalKind.IntroductionNotValid, reason = "No")),
        screen,
        screenPatch,
        ProducerMessage.ScreenUnavailable(screen = "home", reason = "Not available"),
    )
}
