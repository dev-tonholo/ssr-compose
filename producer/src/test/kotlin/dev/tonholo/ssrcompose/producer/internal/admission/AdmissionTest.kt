package dev.tonholo.ssrcompose.producer.internal.admission

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageFrame
import dev.tonholo.ssrcompose.producer.internal.registry.Registration
import dev.tonholo.ssrcompose.producer.internal.registry.ScreenRegistry
import dev.tonholo.ssrcompose.producer.internal.session.CODEC
import dev.tonholo.ssrcompose.producer.testing.testDevice
import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private const val LARGEST_FIRST_FRAME = 8_192
private const val ONE_BYTE_TOO_LARGE = LARGEST_FIRST_FRAME + 1

class AdmissionTest {
    private val contractOne = ContractVersion(value = 1)
    private val contractTwo = ContractVersion(value = 2)
    private val contractThree = ContractVersion(value = 3)
    private val servedCatalog = CatalogVersion(value = "1")
    private val unservedCatalog = CatalogVersion(value = "2")
    private val heldFont = FontBundleVersion(value = "font-1")
    private val unheldFont = FontBundleVersion(value = "font-2")

    @Test
    fun `given contract 1, a served catalog and no font version, when admitted, then it is Admitted with its codec`() {
        // Arrange
        val admission = createAdmission()
        val introduction = createIntroduction()
        val frame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction))

        // Act
        val result = admission.admit(firstFrame = frame)

        // Assert
        val admitted = assertIs<AdmissionResult.Admitted>(value = result)
        assertEquals(expected = introduction, actual = admitted.introduction)
        assertEquals(expected = contractOne, actual = admitted.codec.contractVersion)
    }

    @Test
    fun `given an introduction with an invalid density, when admitted, then returns IntroductionNotValid`() {
        // Arrange
        val admission = createAdmission()
        val introduction = createIntroduction(device = testDevice().copy(density = 0f))
        val frame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction))

        // Act
        val result = admission.admit(firstFrame = frame)

        // Assert
        assertEquals(
            expected = AdmissionResult.Refusal(kind = RefusalKind.IntroductionNotValid, introduction = null),
            actual = result,
        )
    }

    @Test
    fun `given an app version over 64 characters, when admitted, then returns IntroductionNotValid`() {
        // Arrange
        val introduction = createIntroduction(app = AppIdentity(version = "v".repeat(65), variant = "release"))

        // Act
        val result = createAdmission().admit(
            firstFrame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction)),
        )

        // Assert
        assertInvalidIntroduction(result = result)
    }

    @Test
    fun `given an app variant over 64 characters, when admitted, then returns IntroductionNotValid`() {
        // Arrange
        val introduction = createIntroduction(app = AppIdentity(version = "1.0", variant = "v".repeat(65)))

        // Act
        val result = createAdmission().admit(
            firstFrame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction)),
        )

        // Assert
        assertInvalidIntroduction(result = result)
    }

    @Test
    fun `given an app flavor over 64 characters, when admitted, then returns IntroductionNotValid`() {
        // Arrange
        val introduction = createIntroduction(
            app = AppIdentity(version = "1.0", variant = "release", flavor = "v".repeat(65)),
        )

        // Act
        val result = createAdmission().admit(
            firstFrame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction)),
        )

        // Assert
        assertInvalidIntroduction(result = result)
    }

    @Test
    fun `given a screen width above 100000 pixels, when admitted, then returns IntroductionNotValid`() {
        // Arrange
        val introduction = createIntroduction(device = testDevice().copy(screenWidthPx = 100_001))

        // Act
        val result = createAdmission().admit(
            firstFrame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction)),
        )

        // Assert
        assertInvalidIntroduction(result = result)
    }

    @Test
    fun `given a device language over 35 characters, when admitted, then returns IntroductionNotValid`() {
        // Arrange
        val introduction = createIntroduction(device = testDevice().copy(language = "l".repeat(36)))

        // Act
        val result = createAdmission().admit(
            firstFrame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction)),
        )

        // Assert
        assertInvalidIntroduction(result = result)
    }

    @Test
    fun `given app fields at 64 and language at 35 characters, when admitted, then returns Admitted`() {
        // Arrange
        val introduction = createIntroduction(
            app = AppIdentity(version = "v".repeat(64), variant = "v".repeat(64), flavor = "v".repeat(64)),
            device = testDevice().copy(language = "l".repeat(35)),
        )
        val frame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction))

        // Act
        val result = createAdmission().admit(firstFrame = frame)

        // Assert
        assertIs<AdmissionResult.Admitted>(value = result)
    }

    @Test
    fun `given contract 1 with a served catalog and a held font version, when admitted, then returns Admitted`() {
        // Arrange
        val admission = createAdmission(fontVersions = setOf(heldFont))
        val introduction = createIntroduction(fontVersion = heldFont)
        val frame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction))

        // Act
        val result = admission.admit(firstFrame = frame)

        // Assert
        val admitted = assertIs<AdmissionResult.Admitted>(value = result)
        assertEquals(expected = introduction, actual = admitted.introduction)
    }

    @Test
    fun `given supported set 1 and 3 and prefix 2, when admitted, then returns ContractVersionTooOld with null introduction`() {
        // Arrange
        val admission = createAdmission(
            contractVersions = setOf(contractOne, contractThree),
            codecs = mapOf(contractOne to CODEC, contractThree to CODEC),
        )
        val frame = prefixFrame(version = contractTwo, payload = byteArrayOf())

        // Act
        val result = admission.admit(firstFrame = frame)

        // Assert
        assertEquals(
            expected = AdmissionResult.Refusal(kind = RefusalKind.ContractVersionTooOld, introduction = null),
            actual = result,
        )
    }

    @Test
    fun `given supported set 1 and prefix 2, when admitted, then returns ContractVersionTooNew with null introduction`() {
        // Arrange
        val admission = createAdmission(contractVersions = setOf(contractOne))
        val frame = prefixFrame(version = contractTwo, payload = byteArrayOf())

        // Act
        val result = admission.admit(firstFrame = frame)

        // Assert
        assertEquals(
            expected = AdmissionResult.Refusal(kind = RefusalKind.ContractVersionTooNew, introduction = null),
            actual = result,
        )
    }

    @Test
    fun `given a frame under 4 bytes, when admitted, then returns IntroductionNotValid with null introduction`() {
        // Arrange
        val admission = createAdmission()
        val shortFrame = byteArrayOf(0, 0, 1)

        // Act
        val result = admission.admit(firstFrame = shortFrame)

        // Assert
        assertEquals(
            expected = AdmissionResult.Refusal(kind = RefusalKind.IntroductionNotValid, introduction = null),
            actual = result,
        )
    }

    @Test
    fun `given a prefix differing from the version inside, when admitted, then returns IntroductionNotValid`() {
        // Arrange
        val admission = createAdmission()
        val mismatchedIntro = createIntroduction(contractVersion = contractTwo)
        val payload = CODEC.encode(message = ConsumerMessage.Introduce(introduction = mismatchedIntro))
        val frame = prefixFrame(version = contractOne, payload = payload)

        // Act
        val result = admission.admit(firstFrame = frame)

        // Assert
        assertEquals(
            expected = AdmissionResult.Refusal(kind = RefusalKind.IntroductionNotValid, introduction = null),
            actual = result,
        )
    }

    @Test
    fun `given a first frame holding OpenScreen, when admitted, then returns IntroductionNotValid`() {
        // Arrange
        val admission = createAdmission()
        val payload = CODEC.encode(
            message = ConsumerMessage.OpenScreen(
                screen = "home",
                viewport = Viewport(width = 400f, height = 800f),
            ),
        )
        val frame = prefixFrame(version = contractOne, payload = payload)

        // Act
        val result = admission.admit(firstFrame = frame)

        // Assert
        assertEquals(
            expected = AdmissionResult.Refusal(kind = RefusalKind.IntroductionNotValid, introduction = null),
            actual = result,
        )
    }

    @Test
    fun `given an unserved catalog version, when admitted, then returns CatalogVersionNotSupported with introduction`() {
        // Arrange
        val admission = createAdmission()
        val introduction = createIntroduction(catalogVersion = unservedCatalog)
        val frame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction))

        // Act
        val result = admission.admit(firstFrame = frame)

        // Assert
        assertEquals(
            expected = AdmissionResult.Refusal(
                kind = RefusalKind.CatalogVersionNotSupported,
                introduction = introduction,
            ),
            actual = result,
        )
    }

    @Test
    fun `given an unheld font version, when admitted, then returns FontVersionNotSupported with introduction`() {
        // Arrange
        val admission = createAdmission(fontVersions = setOf(heldFont))
        val introduction = createIntroduction(fontVersion = unheldFont)
        val frame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction))

        // Act
        val result = admission.admit(firstFrame = frame)

        // Assert
        assertEquals(
            expected = AdmissionResult.Refusal(
                kind = RefusalKind.FontVersionNotSupported,
                introduction = introduction,
            ),
            actual = result,
        )
    }

    @Test
    fun `given a first frame of 8192 bytes, when admitted, then it is Admitted`() {
        // Arrange
        val admission = createAdmission(codecs = mapOf(contractOne to MessageCodec.json()))
        val frame = introductionFrameOfSize(size = LARGEST_FIRST_FRAME)

        // Act
        val result = admission.admit(firstFrame = frame)

        // Assert
        assertIs<AdmissionResult.Admitted>(value = result)
    }

    @Test
    fun `given a first frame of 8193 bytes, when admitted, then returns IntroductionNotValid`() {
        // Arrange
        val admission = createAdmission(codecs = mapOf(contractOne to MessageCodec.json()))
        val frame = introductionFrameOfSize(size = ONE_BYTE_TOO_LARGE)

        // Act
        val result = admission.admit(firstFrame = frame)

        // Assert
        assertInvalidIntroduction(result = result)
    }

    @Test
    fun `given a first frame of 8193 bytes, when admitted, then it is not decoded`() {
        // Arrange
        val codec = FakeCountingCodec(codec = MessageCodec.json())
        val admission = createAdmission(codecs = mapOf(contractOne to codec))
        val frame = introductionFrameOfSize(size = ONE_BYTE_TOO_LARGE)

        // Act
        admission.admit(firstFrame = frame)

        // Assert
        assertEquals(expected = 0, actual = codec.decodedFirstFrames)
    }

    @Test
    fun `given a first frame of 8193 bytes from a newer contract, when admitted, then returns ContractVersionTooNew`() {
        // Arrange
        val admission = createAdmission(contractVersions = setOf(contractOne))
        val frame = prefixFrame(
            version = contractTwo,
            payload = ByteArray(size = ONE_BYTE_TOO_LARGE - MessageFrame.CONTRACT_VERSION_BYTES),
        )

        // Act
        val result = admission.admit(firstFrame = frame)

        // Assert
        assertEquals(
            expected = AdmissionResult.Refusal(kind = RefusalKind.ContractVersionTooNew, introduction = null),
            actual = result,
        )
    }

    @Test
    fun `given ProducerCodecs, when looking up contract version 1, then returns a matching codec`() {
        // Arrange
        val expectedVersion = ContractVersion(value = 1)

        // Act
        val codec = ProducerCodecs.byContractVersion[expectedVersion]

        // Assert
        assertEquals(expected = expectedVersion, actual = codec?.contractVersion)
    }

    private fun createAdmission(
        contractVersions: Set<ContractVersion> = setOf(contractOne),
        fontVersions: Set<FontBundleVersion> = emptySet(),
        codecs: Map<ContractVersion, MessageCodec> = ProducerCodecs.byContractVersion,
    ): Admission {
        val registry = ScreenRegistry(
            screens = mapOf(servedCatalog to mapOf("home" to {})),
        )
        val registration = Registration(
            screens = registry,
            contractVersions = contractVersions,
            fontVersions = fontVersions,
        )
        return Admission(registration = registration, codecs = codecs)
    }

    private fun createIntroduction(
        contractVersion: ContractVersion = contractOne,
        catalogVersion: CatalogVersion = servedCatalog,
        fontVersion: FontBundleVersion? = null,
        app: AppIdentity = AppIdentity(version = "1.0.0", variant = "release"),
        device: DeviceContext = testDevice(),
    ): Introduction = Introduction(
        contractVersion = contractVersion,
        catalogVersion = catalogVersion,
        fontVersion = fontVersion,
        app = app,
        device = device,
    )

    private fun introductionFrameOfSize(size: Int): ByteArray {
        val introduce = ConsumerMessage.Introduce(introduction = createIntroduction())
        val frame = MessageCodec.json().encodeFirstFrame(introduce = introduce)
        return frame + ByteArray(size = size - frame.size) { ' '.code.toByte() }
    }

    private fun assertInvalidIntroduction(result: AdmissionResult) {
        assertEquals(
            expected = AdmissionResult.Refusal(kind = RefusalKind.IntroductionNotValid, introduction = null),
            actual = result,
        )
    }

    private fun prefixFrame(version: ContractVersion, payload: ByteArray): ByteArray {
        val prefix = ByteBuffer.allocate(MessageFrame.CONTRACT_VERSION_BYTES).putInt(version.value).array()
        return prefix + payload
    }
}

private class FakeCountingCodec(private val codec: MessageCodec) : MessageCodec by codec {
    var decodedFirstFrames = 0
        private set

    override fun decodeFirstFrame(frame: ByteArray): ConsumerMessage.Introduce {
        decodedFirstFrames++
        return codec.decodeFirstFrame(frame = frame)
    }
}
