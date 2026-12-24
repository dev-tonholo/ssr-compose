@file:UseSerializers(ImmutableListSerializer::class, ImmutableMapSerializer::class)

package dev.tonholo.ssrcompose.core.data

import dev.tonholo.ssrcompose.core.data.internal.ImmutableListSerializer
import dev.tonholo.ssrcompose.core.data.internal.ImmutableMapSerializer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.json.Json

@OptIn(ExperimentalSerializationApi::class)
class ImmutableSerializersTest {
    @Test
    fun `given a list and a map, when encoded, then the JSON and CBOR equal those of List and Map`() {
        // Arrange
        val list = persistentListOf("first", "second")
        val map = persistentMapOf("zulu" to 1, "alpha" to 2)
        val listSerializer = ImmutableListSerializer(element = String.serializer())
        val mapSerializer = ImmutableMapSerializer(key = String.serializer(), value = Int.serializer())
        val plainList = ListSerializer(elementSerializer = String.serializer())
        val plainMap = MapSerializer(keySerializer = String.serializer(), valueSerializer = Int.serializer())

        // Act
        val listJson = Json.encodeToString(serializer = listSerializer, value = list)
        val mapJson = Json.encodeToString(serializer = mapSerializer, value = map)
        val listCbor = Cbor.encodeToByteArray(serializer = listSerializer, value = list)
        val mapCbor = Cbor.encodeToByteArray(serializer = mapSerializer, value = map)

        // Assert
        assertEquals(expected = Json.encodeToString(serializer = plainList, value = list), actual = listJson)
        assertEquals(expected = Json.encodeToString(serializer = plainMap, value = map), actual = mapJson)
        assertContentEquals(expected = Cbor.encodeToByteArray(serializer = plainList, value = list), actual = listCbor)
        assertContentEquals(expected = Cbor.encodeToByteArray(serializer = plainMap, value = map), actual = mapCbor)
    }

    @Test
    fun `given a map in a given order, when decoded, then the keys keep that order`() {
        // Arrange
        val json = """{"zulu":1,"alpha":2,"mike":3,"bravo":4,"yankee":5}"""
        val serializer = ImmutableMapSerializer(key = String.serializer(), value = Int.serializer())

        // Act
        val decoded = Json.decodeFromString(deserializer = serializer, string = json)

        // Assert
        assertEquals(expected = listOf("zulu", "alpha", "mike", "bravo", "yankee"), actual = decoded.keys.toList())
    }

    @Test
    fun `given nested immutable collections in a file with UseSerializers, when round tripped, then they are equal`() {
        // Arrange
        val value = Nested(
            rows = persistentListOf(persistentListOf(1, 2), persistentListOf()),
            tags = persistentMapOf("colors" to persistentListOf("red", "blue"), "sizes" to persistentListOf()),
        )

        // Act
        val json = Json.encodeToString(serializer = Nested.serializer(), value = value)
        val bytes = Cbor.encodeToByteArray(serializer = Nested.serializer(), value = value)
        val fromJson = Json.decodeFromString(deserializer = Nested.serializer(), string = json)
        val fromCbor = Cbor.decodeFromByteArray(deserializer = Nested.serializer(), bytes = bytes)

        // Assert
        assertEquals(expected = value, actual = fromJson)
        assertEquals(expected = value, actual = fromCbor)
    }

    @Serializable
    private data class Nested(
        val rows: ImmutableList<ImmutableList<Int>>,
        val tags: ImmutableMap<String, ImmutableList<String>>,
    )
}
