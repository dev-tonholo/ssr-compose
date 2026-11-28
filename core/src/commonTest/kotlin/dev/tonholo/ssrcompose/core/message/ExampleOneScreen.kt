package dev.tonholo.ssrcompose.core.message

import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.Decoration
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.NodeRole
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.TextStyleSpec

/** research.md R20 example 1, as its frame and as the message that frame holds. */
internal object ExampleOneScreen {
    private const val VIEWPORT_WIDTH = 411.4f
    private const val VIEWPORT_HEIGHT = 843.4f
    private const val CONTENT_WIDTH = 379.4f
    private const val INSET = 16f
    private const val BODY_FONT_SIZE = 14f
    private const val TITLE_FONT_SIZE = 16f
    private const val REGULAR_WEIGHT = 400
    private const val MEDIUM_WEIGHT = 500

    // language=json
    const val FRAME = """{"type":"Screen","screen":"home","revision":1,"pending":false,"content":{"root":{"type":"Box","id":1,"x":0.0,"y":0.0,"width":411.4,"height":843.4,"children":[
  {"type":"Box","id":3,"x":16.0,"y":16.0,"width":379.4,"height":96.0,"decoration":{"background":"#FF6200EE","shape":{"type":"Rounded","topStart":12.0,"topEnd":12.0,"bottomEnd":12.0,"bottomStart":12.0}},"click":{"type":"Remote","action":"a1","label":"Add one","role":"Button"},"children":[
    {"type":"Text","id":4,"x":16.0,"y":16.0,"width":200.0,"height":24.0,"text":"Tapped 2 times","style":{"size":16.0,"weight":500,"color":"#FFFFFFFF"}}
  ]},
  {"type":"Text","id":5,"x":16.0,"y":128.0,"width":379.4,"height":40.0,"text":"Served by the producer","style":{"size":14.0,"weight":400,"color":"#DE000000"},"maxLines":2,"overflow":"Ellipsis"}
]}}}"""

    val message: ProducerMessage.Screen
        get() = ProducerMessage.Screen(
            screen = "home",
            revision = 1,
            pending = false,
            content = ScreenDocument(
                root = DocumentNode.Box(
                    id = 1,
                    x = 0f,
                    y = 0f,
                    width = VIEWPORT_WIDTH,
                    height = VIEWPORT_HEIGHT,
                    children = listOf(card(), footer()),
                ),
            ),
        )

    private fun card() = DocumentNode.Box(
        id = 3,
        x = INSET,
        y = INSET,
        width = CONTENT_WIDTH,
        height = 96f,
        decoration = Decoration(
            background = DocumentColor(argb = 0xFF6200EEu),
            shape = Decoration.Shape.Rounded(topStart = 12f, topEnd = 12f, bottomEnd = 12f, bottomStart = 12f),
        ),
        click = Click.Remote(action = ActionId(value = "a1"), label = "Add one", role = NodeRole.Button),
        children = listOf(
            DocumentNode.Text(
                id = 4,
                x = INSET,
                y = INSET,
                width = 200f,
                height = 24f,
                text = "Tapped 2 times",
                style = TextStyleSpec(
                    size = TITLE_FONT_SIZE,
                    weight = MEDIUM_WEIGHT,
                    color = DocumentColor(argb = 0xFFFFFFFFu),
                ),
            ),
        ),
    )

    private fun footer() = DocumentNode.Text(
        id = 5,
        x = INSET,
        y = 128f,
        width = CONTENT_WIDTH,
        height = 40f,
        text = "Served by the producer",
        style = TextStyleSpec(
            size = BODY_FONT_SIZE,
            weight = REGULAR_WEIGHT,
            color = DocumentColor(argb = 0xDE000000u),
        ),
        maxLines = 2,
        overflow = DocumentNode.Text.Overflow.Ellipsis,
    )
}
