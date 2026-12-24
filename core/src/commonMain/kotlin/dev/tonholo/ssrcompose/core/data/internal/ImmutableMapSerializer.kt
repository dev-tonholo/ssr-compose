package dev.tonholo.ssrcompose.core.data.internal

import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** An [ImmutableMap] in the same form as a [Map], with its keys in the same order. */
internal class ImmutableMapSerializer<K, V>(key: KSerializer<K>, value: KSerializer<V>) :
    KSerializer<ImmutableMap<K, V>> {
    private val delegate = MapSerializer(keySerializer = key, valueSerializer = value)

    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun serialize(encoder: Encoder, value: ImmutableMap<K, V>) {
        delegate.serialize(encoder = encoder, value = value)
    }

    override fun deserialize(decoder: Decoder): ImmutableMap<K, V> =
        delegate.deserialize(decoder = decoder).toImmutableMap()
}
