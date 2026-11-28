package dev.tonholo.ssrcompose.consumer.testing

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import kotlinx.serialization.json.Json

const val ROOT_ID = 1
const val ROOT_SIDE_DP = 400f
const val REGULAR_WEIGHT = 400
const val TEXT_SIZE_SP = 14f
val OPAQUE_BLACK = DocumentColor(argb = 0xFF000000u)

private const val COMPONENT_HEIGHT_DP = 200f

/** A document whose root box holds [children], as the producer wraps every screen. */
fun documentOf(vararg children: DocumentNode) = ScreenDocument(
    root = DocumentNode.Box(
        id = ROOT_ID,
        x = 0f,
        y = 0f,
        width = ROOT_SIDE_DP,
        height = ROOT_SIDE_DP,
        children = children.toList(),
    ),
)

fun plainStyle(family: String? = null, weight: Int = REGULAR_WEIGHT) =
    TextStyleSpec(family = family, size = TEXT_SIZE_SP, weight = weight, color = OPAQUE_BLACK)

/** An app component as wide as the root, at its top-left corner. */
fun componentNode(id: Int, name: String, values: Map<String, DataValue> = emptyMap()) = DocumentNode.Component(
    id = id,
    x = 0f,
    y = 0f,
    width = ROOT_SIDE_DP,
    height = COMPONENT_HEIGHT_DP,
    maxWidth = ROOT_SIDE_DP,
    maxHeight = null,
    name = name,
    values = values,
)

// language=json
private const val R20_EXAMPLE_1_CONTENT = """{"root":{"type":"Box","id":1,"x":0.0,"y":0.0,"width":411.4,"height":843.4,"children":[
  {"type":"Box","id":3,"x":16.0,"y":16.0,"width":379.4,"height":96.0,"decoration":{"background":"#FF6200EE","shape":{"type":"Rounded","topStart":12.0,"topEnd":12.0,"bottomEnd":12.0,"bottomStart":12.0}},"click":{"type":"Remote","action":"a1","label":"Add one","role":"Button"},"children":[
    {"type":"Text","id":4,"x":16.0,"y":16.0,"width":200.0,"height":24.0,"text":"Tapped 2 times","style":{"size":16.0,"weight":500,"color":"#FFFFFFFF"}}
  ]},
  {"type":"Text","id":5,"x":16.0,"y":128.0,"width":379.4,"height":40.0,"text":"Served by the producer","style":{"size":14.0,"weight":400,"color":"#DE000000"},"maxLines":2,"overflow":"Ellipsis"}
]}}"""

/** The screen of research.md R20 example 1, which has no app component. */
val exampleOne: ScreenDocument =
    Json.decodeFromString(deserializer = ScreenDocument.serializer(), string = R20_EXAMPLE_1_CONTENT)
