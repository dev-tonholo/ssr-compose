package dev.tonholo.ssrcompose.producer.internal.admission

import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.MessageFrame
import dev.tonholo.ssrcompose.producer.internal.registry.Registration

private const val MAX_FIRST_FRAME_BYTES = 8_192

/**
 * Validates a consumer's first frame against [registration] using [codecs].
 */
internal class Admission(
    private val registration: Registration,
    codecs: Map<ContractVersion, MessageCodec>,
) {
    private val codecs: Map<ContractVersion, MessageCodec> = codecs.toMap()

    /**
     * Inspects [firstFrame] and returns either [AdmissionResult.Admitted] or [AdmissionResult.Refusal].
     */
    fun admit(firstFrame: ByteArray): AdmissionResult {
        val prefixVersion = readPrefixVersion(firstFrame = firstFrame)
        return when {
            prefixVersion == null -> AdmissionResult.Refusal(kind = RefusalKind.IntroductionNotValid)
            prefixVersion !in registration.contractVersions -> refuseUnsupportedContract(prefixVersion = prefixVersion)
            firstFrame.size > MAX_FIRST_FRAME_BYTES ->
                AdmissionResult.Refusal(kind = RefusalKind.IntroductionNotValid)
            else -> decodeAndValidate(prefixVersion = prefixVersion, firstFrame = firstFrame)
        }
    }

    private fun decodeAndValidate(prefixVersion: ContractVersion, firstFrame: ByteArray): AdmissionResult {
        val codec = checkNotNull(codecs[prefixVersion]) {
            "No codec registered for contract version ${prefixVersion.value}"
        }
        val introduction = decodeIntroduction(codec = codec, firstFrame = firstFrame)
        return if (introduction == null) {
            AdmissionResult.Refusal(kind = RefusalKind.IntroductionNotValid)
        } else {
            checkCatalogAndFont(introduction = introduction, codec = codec)
        }
    }

    private fun readPrefixVersion(firstFrame: ByteArray): ContractVersion? =
        try {
            MessageFrame.readContractVersion(frame = firstFrame)
        } catch (_: MessageDecodingException) {
            null
        }

    private fun refuseUnsupportedContract(prefixVersion: ContractVersion): AdmissionResult.Refusal {
        val highestSupported = registration.contractVersions.max()
        val kind = if (prefixVersion < highestSupported) {
            RefusalKind.ContractVersionTooOld
        } else {
            RefusalKind.ContractVersionTooNew
        }
        return AdmissionResult.Refusal(kind = kind)
    }

    private fun decodeIntroduction(codec: MessageCodec, firstFrame: ByteArray): Introduction? =
        try {
            codec.decodeFirstFrame(frame = firstFrame).introduction
        } catch (_: MessageDecodingException) {
            null
        }

    private fun checkCatalogAndFont(
        introduction: Introduction,
        codec: MessageCodec,
    ): AdmissionResult {
        val fontVersion = introduction.fontVersion
        return when {
            !introduction.app.isWithinBounds() || !introduction.device.isWithinBounds() -> AdmissionResult.Refusal(
                kind = RefusalKind.IntroductionNotValid,
                introduction = null,
            )
            !registration.screens.serves(catalogVersion = introduction.catalogVersion) -> AdmissionResult.Refusal(
                kind = RefusalKind.CatalogVersionNotSupported,
                introduction = introduction,
            )
            fontVersion != null && fontVersion !in registration.fontVersions -> AdmissionResult.Refusal(
                kind = RefusalKind.FontVersionNotSupported,
                introduction = introduction,
            )
            else -> AdmissionResult.Admitted(introduction = introduction, codec = codec)
        }
    }
}
